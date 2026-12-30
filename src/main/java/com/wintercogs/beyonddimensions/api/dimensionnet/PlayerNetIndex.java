package com.wintercogs.beyonddimensions.api.dimensionnet;

import com.mojang.serialization.Codec;
import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.util.SaveOrigin;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.server.ServerStartedEvent;
import org.jetbrains.annotations.Nullable;

import java.util.*;

@Mod.EventBusSubscriber(modid = BDConstants.MODID)
final class PlayerNetIndex extends SavedData
{
    /**
     * Fixed save name for the player primary network index.
     */
    static final String DATA_NAME = "bd_player_net_index";

    /**
     * Special value indicating that a player has no primary network.
     */
    static final int NO_PRIMARY_NET = -1;

    private static final String PRIMARY_NET_ENTRIES = "primary_net_entries";
    private static final String PLAYER_ID = "player_id";
    private static final String PRIMARY_NET_ID = "primary_net_id";
    private static final String ORIGIN = "origin";
    private static final String NEXT_NET_ID = "next_net_id";
    private static final Codec<PlayerNetIndex> CODEC = CompoundTag.CODEC.xmap(PlayerNetIndex::fromTag, PlayerNetIndex::toTag);
    private static final SavedDataType<PlayerNetIndex> SAVED_DATA_TYPE = new SavedDataType<>(
            BeyondDimensions.makeId(DATA_NAME),
            PlayerNetIndex::new,
            CODEC,
            DataFixTypes.SAVED_DATA_COMMAND_STORAGE
    );

    /**
     * Player UUID -> primary network ID.
     * <p>
     * This mapping persists; {@link #NO_PRIMARY_NET} indicates an empty primary network state.
     */
    private final Map<UUID, Integer> primaryNetIds = new HashMap<>();

    /**
     * Player UUID -> saved primary network that a fallback replaces while a network cannot be loaded.
     * <p>
     * The game uses {@link #primaryNetIds}, but these values are saved, so the choice returns with the network.
     */
    private final Map<UUID, Integer> replacedPrimaryNetIds = new HashMap<>();

    /**
     * Player UUID -> set of all member network IDs.
     * <p>
     * This mapping is maintained only at runtime and is not saved.
     */
    private final Map<UUID, LinkedHashSet<Integer>> allNetIds = new HashMap<>();

    /**
     * Copy of the world's origin, in case the network registry is lost.
     */
    private SaveOrigin origin = SaveOrigin.CURRENT;

    /**
     * Copy of the registry's next network ID, in case the registry is lost. 0 if no version has saved it yet.
     */
    private int nextNetId;

    /**
     * Get the player network index, creating it if absent.
     *
     * @param server current server
     * @return player network index for the server
     */
    static PlayerNetIndex get(MinecraftServer server)
    {
        return server.getDataStorage().computeIfAbsent(SAVED_DATA_TYPE);
    }

    /**
     * Get the loaded player network index without creating it.
     *
     * @param server current server
     * @return existing player network index, or {@code null} if not loaded
     */
    static PlayerNetIndex getIfPresent(MinecraftServer server)
    {
        return server.getDataStorage().get(SAVED_DATA_TYPE);
    }

    @Override
    public void setDirty(boolean dirty)
    {
        super.setDirty(dirty);
        if (dirty)
            NetSaves.markChanged();
    }

    /**
     * Read the player primary network mapping from disk.
     * <p>
     * Only persisted primary network information is restored here; runtime memberships are rebuilt after server startup.
     *
     * @param tag saved NBT
     * @return deserialized index data
     */
    private static PlayerNetIndex fromTag(CompoundTag tag)
    {
        PlayerNetIndex index = new PlayerNetIndex();
        ListTag entryList = tag.getListOrEmpty(PRIMARY_NET_ENTRIES);
        entryList.forEach(element -> element.asCompound().ifPresent(entry -> {
            String playerId = entry.getStringOr(PLAYER_ID, "");
            if (playerId.isEmpty() || !entry.contains(PRIMARY_NET_ID))
            {
                return;
            }
            try
            {
                index.primaryNetIds.put(UUID.fromString(playerId), entry.getIntOr(PRIMARY_NET_ID, NO_PRIMARY_NET));
            }
            catch (IllegalArgumentException e)
            {
                // Skip only the corrupt entry
                BeyondDimensions.LOGGER.warn("Skipped a primary network entry with an unparsable player UUID: {}", playerId);
            }
        }));
        index.origin = SaveOrigin.CODEC.byName(tag.getStringOr(ORIGIN, ""), SaveOrigin.CURRENT);
        index.nextNetId = Math.max(0, tag.getIntOr(NEXT_NET_ID, 0));
        return index;
    }

    /**
     * Serialize the player primary network mapping to disk.
     * <p>
     * Runtime member network sets are not saved.
     *
     * @return written NBT
     */
    private CompoundTag toTag()
    {
        CompoundTag tag = new CompoundTag();
        ListTag entryList = new ListTag();
        Map<UUID, Integer> saved = copyPrimaryNetIds();
        saved.putAll(replacedPrimaryNetIds);
        for (Map.Entry<UUID, Integer> entry : saved.entrySet())
        {
            CompoundTag data = new CompoundTag();
            data.putString(PLAYER_ID, entry.getKey().toString());
            data.putInt(PRIMARY_NET_ID, entry.getValue());
            entryList.add(data);
        }
        tag.put(PRIMARY_NET_ENTRIES, entryList);
        if (origin != SaveOrigin.CURRENT)
        {
            tag.putString(ORIGIN, origin.getSerializedName());
        }
        if (nextNetId > 0)
        {
            tag.putInt(NEXT_NET_ID, nextNetId);
        }
        return tag;
    }

    SaveOrigin savedOrigin()
    {
        return origin;
    }

    int savedNextNetId()
    {
        return nextNetId;
    }

    /**
     * Copy the registry's next network ID. It never goes down, as machines and items may remember every number below it.
     */
    void saveNextNetId(int netId)
    {
        if (nextNetId < netId)
        {
            nextNetId = netId;
            setDirty();
        }
    }

    /**
     * Clear runtime member network sets.
     * <p>
     * This does not clear the persisted primary network mapping.
     */
    void clearRuntime()
    {
        allNetIds.clear();
    }

    /**
     * Rebuild runtime member network sets by scanning existing dimensional networks.
     * <p>
     * After rebuilding, validate persisted primary networks and fall back to the valid network with the lowest ID if needed.
     *
     * @param server current server
     */
    void rebuildFromServer(MinecraftServer server)
    {
        clearRuntime();
        if (origin != SaveOrigin.ofWorld())
        {
            origin = SaveOrigin.ofWorld();
            setDirty();
        }
        primaryNetIds.putAll(replacedPrimaryNetIds);
        replacedPrimaryNetIds.clear();
        boolean allLoaded = true;
        NetRegistryIndex registry = NetRegistryIndex.get(server);
        registry.addUnlistedNets(server);
        saveNextNetId(registry.reserveNetIds(nextNetId));
        for (int netId : registry.getActiveNetIds(server))
        {
            DimensionsNet.finishMerges(server, netId, this);
        }
        for (int netId : registry.getActiveNetIds(server))
        {
            DimensionsNet net = DimensionsNet.getNetFromId(server, netId);
            if (net == null && DimensionsNet.isDeleted(server, netId))
            {
                // A crash came between writing the network and writing the registry
                registry.unregisterNet(server, netId);
                continue;
            }
            if (net == null)
            {
                BeyondDimensions.LOGGER.warn("Cannot load active dimensional network #{} from {}. Check the file and restore it from a backup before restarting the server.", netId, NetRegistryIndex.netFile(server, netId));
                allLoaded = false;
                continue;
            }
            for (UUID playerId : net.getPlayers())
            {
                addMembership(playerId, net.getId(), false);
            }
        }
        Map<UUID, Integer> saved = copyPrimaryNetIds();
        if (reconcilePrimaryMappings())
        {
            setDirty();
        }
        if (!allLoaded)
        {
            // Members of the network that did not load are unknown, so keep every choice that changed
            saved.forEach((playerId, netId) -> {
                if (!netId.equals(primaryNetIds.get(playerId)))
                {
                    replacedPrimaryNetIds.put(playerId, netId);
                }
            });
        }
    }

    /**
     * Add a player membership to the runtime member network set.
     *
     * @param playerId player UUID
     * @param netId network ID
     * @param switchPrimary true to switch the primary network after joining
     */
    void addMembership(UUID playerId, int netId, boolean switchPrimary)
    {
        if (netId < 0)
        {
            return;
        }

        LinkedHashSet<Integer> memberships = allNetIds.computeIfAbsent(playerId, ignored -> new LinkedHashSet<>());
        if (memberships.add(netId))
        {
            if (switchPrimary)
            {
                primaryNetIds.put(playerId, netId);
                // Joining replaces a cleared choice, but the choice of a network that cannot be loaded returns with that network
                replacedPrimaryNetIds.remove(playerId, NO_PRIMARY_NET);
            }
            setDirty();
        }
    }

    /**
     * Restore a player's primary network from an old save, retaining an existing record if present.
     *
     * @param playerId player UUID
     * @param netId network ID
     */
    void importPrimary(UUID playerId, int netId)
    {
        if (primaryNetIds.putIfAbsent(playerId, netId) == null)
        {
            setDirty();
        }
    }

    // Let players of a merged network use the one that has its contents now
    void replacePrimary(int from, int to)
    {
        if (from != to && primaryNetIds.containsValue(from))
        {
            primaryNetIds.replaceAll((playerId, netId) -> netId == from ? to : netId);
            setDirty();
        }
    }

    /**
     * Remove a player membership from the runtime member network set.
     * <p>
     * If the removed network is the primary network, fall back to the remaining network with the lowest ID.
     *
     * @param playerId player UUID
     * @param netId network ID
     */
    void removeMembership(UUID playerId, int netId)
    {
        LinkedHashSet<Integer> memberships = allNetIds.get(playerId);
        if (memberships == null || !memberships.remove(netId))
        {
            return;
        }

        if (memberships.isEmpty())
        {
            allNetIds.remove(playerId);
            primaryNetIds.remove(playerId);
            setDirty();
            return;
        }

        Integer primaryNetId = primaryNetIds.get(playerId);
        if (primaryNetId != null && primaryNetId == netId)
        {
            primaryNetIds.put(playerId, getSmallestNetId(memberships));
        }
        setDirty();
    }

    /**
     * Clear the player's primary network.
     * <p>
     * This does not remove the player's other memberships.
     *
     * @param playerId player UUID
     */
    void clearPrimary(UUID playerId)
    {
        forgetReplaced(playerId);
        LinkedHashSet<Integer> memberships = allNetIds.get(playerId);
        if (memberships == null || memberships.isEmpty())
        {
            if (primaryNetIds.remove(playerId) != null)
            {
                setDirty();
            }
            return;
        }

        Integer previous = primaryNetIds.put(playerId, NO_PRIMARY_NET);
        if (previous == null || previous != NO_PRIMARY_NET)
        {
            setDirty();
        }
    }

    /**
     * Set the player's primary network.
     *
     * @param playerId player UUID
     * @param netId target primary network ID, or {@link #NO_PRIMARY_NET} to clear it
     * @return {@code true} if the primary network state changed
     */
    boolean setPrimary(UUID playerId, int netId)
    {
        boolean changed;
        if (netId == NO_PRIMARY_NET)
        {
            forgetReplaced(playerId);
            LinkedHashSet<Integer> memberships = allNetIds.get(playerId);
            if (memberships == null || memberships.isEmpty())
            {
                changed = primaryNetIds.remove(playerId) != null;
            }
            else
            {
                Integer previous = primaryNetIds.put(playerId, NO_PRIMARY_NET);
                changed = previous == null || previous != NO_PRIMARY_NET;
            }
        }
        else
        {
            LinkedHashSet<Integer> memberships = allNetIds.get(playerId);
            if (memberships == null || !memberships.contains(netId))
            {
                return false;
            }

            forgetReplaced(playerId);
            Integer previous = primaryNetIds.put(playerId, netId);
            changed = previous == null || previous != netId;
        }

        if (changed)
        {
            setDirty();
        }
        return changed;
    }

    /**
     * Saved primary network that a fallback replaces while it cannot be loaded, or {@code null} if there is none.
     */
    @Nullable Integer getReplacedPrimary(UUID playerId)
    {
        return replacedPrimaryNetIds.get(playerId);
    }

    /**
     * Go back to the primary network from before the player joined another one. This is not a new choice.
     *
     * @param netId primary network from before, or {@link #NO_PRIMARY_NET} to stay with the joined network
     * @param replaced result of {@link #getReplacedPrimary} from before
     */
    void restorePrimary(UUID playerId, int netId, @Nullable Integer replaced)
    {
        if (netId != NO_PRIMARY_NET)
        {
            setPrimary(playerId, netId);
        }
        if (replaced != null && replaced != NO_PRIMARY_NET)
        {
            replacedPrimaryNetIds.put(playerId, replaced);
            setDirty();
        }
    }

    // The player chose anew, so the choice from before the network failed to load no longer counts
    private void forgetReplaced(UUID playerId)
    {
        if (replacedPrimaryNetIds.remove(playerId) != null)
        {
            setDirty();
        }
    }

    /**
     * Forget a network that cannot be loaded, so players keep the network they use now.
     */
    void forgetLostNet(int netId)
    {
        if (replacedPrimaryNetIds.values().removeIf(id -> id == netId))
        {
            setDirty();
        }
    }

    /**
     * Get the player's primary network ID.
     *
     * @param playerId player UUID
     * @return primary network ID, or {@link #NO_PRIMARY_NET} if absent
     */
    int getPrimaryNetId(UUID playerId)
    {
        return primaryNetIds.getOrDefault(playerId, NO_PRIMARY_NET);
    }

    /**
     * Check whether the player still belongs to any network.
     *
     * @param playerId player UUID
     * @return {@code true} if the player has at least one membership
     */
    boolean hasAnyMembership(UUID playerId)
    {
        LinkedHashSet<Integer> memberships = allNetIds.get(playerId);
        return memberships != null && !memberships.isEmpty();
    }

    /**
     * Get all network IDs the player currently belongs to.
     *
     * @param playerId player UUID
     * @return all network IDs maintained at runtime
     */
    List<Integer> getAllNetIds(UUID playerId)
    {
        LinkedHashSet<Integer> memberships = allNetIds.get(playerId);
        return memberships == null || memberships.isEmpty() ? List.of() : new ArrayList<>(memberships);
    }

    /**
     * Copy the currently persisted primary network mapping.
     *
     * @return copy of the mapping from player UUID to primary network ID
     */
    Map<UUID, Integer> copyPrimaryNetIds()
    {
        return new HashMap<>(primaryNetIds);
    }

    /**
     * Validate and correct the primary network mapping.
     * <p>
     * If the primary network is missing or the player no longer belongs to it, fall back to the valid network with the lowest ID.
     *
     * @return {@code true} if any corrections changed state
     */
    boolean reconcilePrimaryMappings()
    {
        boolean changed = false;
        Set<UUID> playerIds = new HashSet<>(allNetIds.keySet());
        playerIds.addAll(primaryNetIds.keySet());

        for (UUID playerId : playerIds)
        {
            LinkedHashSet<Integer> memberships = allNetIds.get(playerId);
            if (memberships == null || memberships.isEmpty())
            {
                changed |= primaryNetIds.remove(playerId) != null;
                continue;
            }

            if (!primaryNetIds.containsKey(playerId))
            {
                primaryNetIds.put(playerId, getSmallestNetId(memberships));
                changed = true;
                continue;
            }

            int primaryNetId = primaryNetIds.get(playerId);
            if (primaryNetId == NO_PRIMARY_NET)
            {
                continue;
            }

            if (!memberships.contains(primaryNetId))
            {
                primaryNetIds.put(playerId, getSmallestNetId(memberships));
                changed = true;
            }
        }
        return changed;
    }

    /**
     * Get the lowest network ID in a set as the primary network fallback.
     *
     * @param memberships candidate network ID set
     * @return lowest network ID
     */
    private static int getSmallestNetId(LinkedHashSet<Integer> memberships)
    {
        int smallest = Integer.MAX_VALUE;
        for (int membership : memberships)
        {
            smallest = Math.min(smallest, membership);
        }
        return smallest;
    }

    /**
     * Rebuild the runtime index after server startup.
     * <p>
     * No explicit clearing is needed at shutdown: the contents are used only after startup and rebuilt on every start.
     *
     * @param event server started event
     */
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event)
    {
        PlayerNetIndex.get(event.getServer()).rebuildFromServer(event.getServer());
    }
}
