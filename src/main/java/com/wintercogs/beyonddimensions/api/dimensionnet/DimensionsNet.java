package com.wintercogs.beyonddimensions.api.dimensionnet;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.Encoder;
import com.wintercogs.beyonddimensions.api.dimensionnet.data.NetDataType;
import com.wintercogs.beyonddimensions.api.event.dimensionnet.DimensionsNetEvent;
import com.wintercogs.beyonddimensions.api.menu.workbench.PlayerWorkbenches;
import com.wintercogs.beyonddimensions.api.registry.BDRegistries;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.AbstractUnorderedStackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.ErrorData;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EnergyStackKey;
import com.wintercogs.beyonddimensions.util.LegacyItemData;
import com.wintercogs.beyonddimensions.util.PlayerNameHelper;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.TickEvent.ServerTickEvent;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.UnaryOperator;


/**
 * This class represents the dimensional network and stores and persists its data
 * <p>
 * Use {@link DimensionsNet#createNewNetForPlayer(Player, long, int)} to create a persisted dimensional network
 * <p>
 */
public class DimensionsNet extends SavedData
{
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String ATTACHMENTS_TAG = "attachments";
    private static final String QUARANTINE_TAG = "attachments_quarantine";
    static final String NET_DATA_PREFIX = "bd_net_";
    public static final int NO_PRIMARY_NET_ID = -1;
    public static final int MAX_NETWORK_NAME_LENGTH = 48;
    private static final int DELETED_ID = -99;

    private static final String SAVE_KEY_ID = "id";
    private static final String SAVE_KEY_OWNER = "owner";
    private static final String SAVE_KEY_MANAGERS = "managers";
    private static final String SAVE_KEY_PLAYERS = "players";
    private static final String SAVE_KEY_UNIFIED_STORAGE = "unified_storage";
    private static final String SAVE_KEY_DELETED = "deleted";
    private static final String SAVE_KEY_CUSTOM_NAME = "custom_name";
    private static final String SAVE_KEY_ABSORBED = "absorbed_networks";

    private static final Codec<DimensionsNet> CODEC = Codec.of(new Encoder<DimensionsNet>()
    {
        @Override
        @SuppressWarnings("unchecked")
        public <T> DataResult<T> encode(DimensionsNet net, DynamicOps<T> ops, T prefix)
        {
            CompoundTag tag = net.toTag();
            // The save writer runs asynchronously. Detach cached keys and attachment tags before handing it the tree.
            if (prefix == EndTag.INSTANCE && (ops == NbtOps.INSTANCE
                    || ops instanceof RegistryOps<?> registry && registry.withParent(NbtOps.INSTANCE) == registry))
                return DataResult.success((T) tag.copy());
            return CompoundTag.CODEC.encode(tag, ops, prefix);
        }
    }, CompoundTag.CODEC.flatMap(DimensionsNet::parse));

    /**
     * Unique network identifier; ids start at 0 and negative ids indicate an invalid network
     * <p>
     * Deleted networks use -99 as a special marker
     */
    private int id;

    /**
     * Player-defined network name. An empty string falls back to the localized default name for display.
     */
    private String customName = "";

    /**
     * deleted indicates a deleted network. It can still be obtained through {@link SavedData} methods but should not be used
     * <p>
     * This data persists with SavedData
     */
    public boolean deleted = false;

    /**
     * Network owner
     */
    private UUID owner;

    /**
     * Network administrators, including the owner
     */
    private final Set<UUID> managers = new HashSet<>();

    /**
     * Network members, including all administrators
     */
    private final Set<UUID> players = new HashSet<>();

    /**
     * General storage for any resource type implementing {@link IStackKey}
     */
    private final @NotNull UnifiedStorage unifiedStorage;

    /**
     * Attached data; see {@link NetDataType}
     */
    private final Map<NetDataType<?>, Object> attachments = new LinkedHashMap<>();

    /**
     * Attached data with unregistered types (for example, missing addons), retained and written back unchanged
     */
    private final Map<String, Tag> unknownAttachments = new LinkedHashMap<>();

    /**
     * Attached data with registered types that failed to parse, preserved separately without automatic adoption or overwrite
     */
    private final Map<String, Tag> quarantinedAttachments = new LinkedHashMap<>();

    /**
     * Last successfully encoded content of each attached data type, reused on encoding failure instead of writing an empty value
     */
    private final Map<NetDataType<?>, Tag> lastWrittenAttachments = new HashMap<>();

    /**
     * Ids of networks merged into this one whose files may still have their old contents. Saved together with the contents they brought,
     * so that a start after a crash can tell that those files are out of date
     */
    private final Set<Integer> absorbedNets = new HashSet<>();

    /**
     * The part of {@link #absorbedNets} whose contents are in the file of this network. The thread that writes the files adds to it
     */
    private final Set<Integer> absorbedOnDisk = ConcurrentHashMap.newKeySet();

    /**
     * The network this one was merged into, and the id it had until then
     */
    private volatile @Nullable DimensionsNet absorbedBy;
    private volatile int absorbedAs = DELETED_ID;
    // Its file no longer has the contents. Something may still change it later, and that needs no other file any more.
    private volatile boolean emptiedOnDisk;

    /**
     * Networks loaded by the current server, ticked by {@link #tickLoaded} and cleared when the server stops
     */
    private static final Set<DimensionsNet> LOADED = Collections.newSetFromMap(new IdentityHashMap<>());

    /**
     * Constructor
     *
     * @param temporary true for a temporary network, usually a resource container for client menu synchronization; it does not run tick tasks
     */
    public DimensionsNet(boolean temporary)
    {
        unifiedStorage = new UnifiedStorage(this, AbstractUnorderedStackHandler.UiTimestampPolicy.AUTO);
        if (!temporary)
            LOADED.add(this);
    }

    /**
     * Run tasks registered with {@link NetTickTasks} each tick for all loaded networks, registered on the event bus by BD
     */
    public static void tickLoaded(ServerTickEvent.Pre event)
    {
        // Before this tick changes anything, so that the files match the chunks Minecraft saves in this tick
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null)
            NetSaves.tick(server);
        // Tasks may load other networks, so iterate over a copy; newly loaded networks start on the next tick
        for (DimensionsNet net : List.copyOf(LOADED))
        {
            if (!net.deleted)
                net.onServerTick(event);
        }
    }

    /**
     * Forget the server's networks when it stops, registered on the event bus by BD
     */
    public static void forgetLoaded(ServerStoppedEvent event)
    {
        LOADED.clear();
        NetSaves.reset();
    }

    @Override
    public void setDirty(boolean dirty)
    {
        super.setDirty(dirty);
        if (dirty)
            NetSaves.markChanged();
    }

    // Basic functions

    /**
     * Factory method for constructing SavedData; generally you do not need to call this
     */
    public static DimensionsNet create()
    {
        return new DimensionsNet(false);
    }

    private static SavedDataType<@NotNull DimensionsNet> savedDataType(String netName)
    {
        return new SavedDataType<>(BeyondDimensions.makeId(netName),
                DimensionsNet::create, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
    }

    private static HolderLookup.Provider currentRegistryAccess()
    {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null)
        {
            throw new IllegalStateException("Cannot access registry provider when server is unavailable");
        }
        return server.registryAccess();
    }

    /**
     * Create a dimensional network; call only on the server
     *
     * @param player the player becomes the network owner
     * @param defaultSlotCapability capacity of each slot in the new network
     * @param defaultSlotMaxSize number of slots in the new network
     * @return the new dimensional network, or the player's current network if they have joined one
     */
    public static @Nullable DimensionsNet createNewNetForPlayer(Player player, long defaultSlotCapability, int defaultSlotMaxSize)
    {
        DimensionsNet net = DimensionsNet.getPrimaryNetFromPlayer(player);
        if (net != null) return net;

        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null)
        {
            int allocatedNetId = NetRegistryIndex.get(server).allocateNetId(server);
            String netDataName = DimensionsNet.buildNetDataName(allocatedNetId);
            DimensionsNet newNet = server.getDataStorage().computeIfAbsent(savedDataType(netDataName));
            newNet.setId(allocatedNetId);
            NetRegistryIndex.get(server).registerNet(server, allocatedNetId);
            newNet.setOwner(player.getUUID(), false);
            newNet.setDirty();
            newNet.unifiedStorage.setSlotCapacity(defaultSlotCapability);
            newNet.unifiedStorage.setSlotMaxSize(defaultSlotMaxSize);
            // Players and blocks can carry the number from now on. Its file keeps it from being given out again, even if the server crashes next.
            ((NetSaves.Storage) server.getDataStorage()).beyonddimensions$writeNew(savedDataType(netDataName), newNet);
            DimensionsNetEvent.Created.BUS.post(new DimensionsNetEvent.Created(newNet));

            return newNet;
        }
        return null;
    }

    /**
     * Construct the next available network name; call only on the server.
     * <p>
     * Allocate a new, monotonically increasing network ID through the registry and build a data name from it.
     * This does not register the network as valid.
     *
     * @param dataProvider used to obtain SavedData
     * @return the next available network name as a string: "bd_net_<numeric id>"
     */
    public static String buildNewNetName(@NotNull MinecraftServer dataProvider)
    {
        return buildNetDataName(NetRegistryIndex.get(dataProvider).allocateNetId(dataProvider));
    }

    /**
     * Build the fixed save data name for a network ID.
     *
     * @param netId network ID
     * @return corresponding SavedData name
     */
    public static String buildNetDataName(int netId)
    {
        return NET_DATA_PREFIX + netId;
    }

    /**
     * Try to get a dimensional network by numeric id; call only on the server
     *
     * @param id numeric id
     * @return the network, or null if it does not exist or is invalid (for example, deleted)
     */
    public static @Nullable DimensionsNet getNetFromId(int id)
    {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        return getNetFromId(server, id);
    }

    static @Nullable DimensionsNet getNetFromId(@NotNull MinecraftServer server, int id)
    {
        if (id < 0) return null;

        DimensionsNet net = server.getDataStorage().get(savedDataType(buildNetDataName(id)));
        if (net != null && !net.deleted)
        {
            if (net.id != id)
            {
                if (LOADED.remove(net))
                    LOGGER.error("Ignoring {}.dat because it contains network #{} instead of #{}", buildNetDataName(id), net.id, id);
                return null;
            }
            return net;
        }
        return null;
    }

    /**
     * Whether the save file marks this network as deleted. An unreadable or missing file does not
     */
    static boolean isDeleted(@NotNull MinecraftServer server, int id)
    {
        DimensionsNet net = server.getDataStorage().get(savedDataType(buildNetDataName(id)));
        return net != null && net.deleted;
    }

    /**
     * Try to get a dimensional network from a player; call only on the server
     *
     * @param player player
     * @return the player's dimensional network, or null if none exists
     */
    @Deprecated(forRemoval = true)
    public static @Nullable DimensionsNet getNetFromPlayer(Player player)
    {
        return getPrimaryNetFromPlayer(player);
    }

    /**
     * Try to get the player's primary dimensional network; call only on the server.
     * <p>
     * Only the primary network is checked. If it was explicitly cleared,
     * this returns {@code null} even if the player still belongs to other networks.
     *
     * @param player player
     * @return the player's current primary network, or {@code null} if there is none
     */
    public static @Nullable DimensionsNet getPrimaryNetFromPlayer(Player player)
    {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;

        PlayerNetIndex index = PlayerNetIndex.get(server);
        int primaryNetId = index.getPrimaryNetId(player.getUUID());
        if (primaryNetId == PlayerNetIndex.NO_PRIMARY_NET)
        {
            return null;
        }

        DimensionsNet net = getNetFromId(server, primaryNetId);
        return net != null && net.players.contains(player.getUUID()) ? net : null;
    }

    /**
     * Get all valid networks the player belongs to; call only on the server.
     * <p>
     * Returns all member networks maintained at runtime, filtering deleted or invalid networks.
     * The result does not depend on whether the primary network is empty.
     *
     * @param player player
     * @return all valid networks the player belongs to, or an empty list if there are none
     */
    public static @NotNull List<DimensionsNet> getAllNetFromPlayer(Player player)
    {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null)
        {
            return List.of();
        }

        PlayerNetIndex index = PlayerNetIndex.get(server);
        List<Integer> netIds = index.getAllNetIds(player.getUUID());
        if (netIds.isEmpty())
        {
            return List.of();
        }

        List<DimensionsNet> nets = new ArrayList<>(netIds.size());
        for (int netId : netIds)
        {
            DimensionsNet net = getNetFromId(server, netId);
            if (net != null)
            {
                nets.add(net);
            }
        }
        return nets;
    }

    /**
     * Check whether the player belongs to any dimensional network; call only on the server.
     * <p>
     * Checks all memberships, not the primary network state.
     *
     * @param player player
     * @return {@code true} if the player still belongs to any network
     */
    public static boolean hasAnyNet(Player player)
    {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server != null && PlayerNetIndex.get(server).hasAnyMembership(player.getUUID());
    }

    /**
     * Check whether the player currently has a primary network; call only on the server.
     *
     * @param player player
     * @return {@code true} if the player has a primary network
     */
    public static boolean hasPrimaryNet(Player player)
    {
        return getPrimaryNetFromPlayer(player) != null;
    }

    /**
     * Set the player's primary network; call only on the server.
     * <p>
     * Passing {@code null} clears the primary network without removing existing memberships.
     * If a non-null network is passed, the player must already belong to it.
     *
     * @param player player
     * @param net target primary network, or {@code null} to clear it
     * @return {@code true} if the primary network state changed
     */
    public static boolean setPrimaryNetForPlayer(Player player, @Nullable DimensionsNet net)
    {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null)
        {
            return false;
        }

        PlayerNetIndex index = PlayerNetIndex.get(server);
        return net == null
                ? index.setPrimary(player.getUUID(), PlayerNetIndex.NO_PRIMARY_NET)
                : index.setPrimary(player.getUUID(), net.getId());
    }

    /**
     * Clear the player's primary network; call only on the server.
     * <p>
     * This does not remove existing memberships, so the player may still find other networks
     * through {@link #getAllNetFromPlayer(Player)}.
     *
     * @param player player
     */
    public static void clearPrimaryNetForPlayer(Player player)
    {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null)
        {
            return;
        }

        PlayerNetIndex.get(server).clearPrimary(player.getUUID());
    }

    /**
     * Let the player join a network without replacing their primary network; call only on the server.
     * <p>
     * A player without a primary network gets the joined one. A saved choice whose network cannot be loaded at the moment is kept.
     *
     * @param join adds the player to the network
     * @return the result of {@code join}
     */
    public static boolean keepPrimaryNet(Player player, BooleanSupplier join)
    {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null)
        {
            return join.getAsBoolean();
        }

        PlayerNetIndex index = PlayerNetIndex.get(server);
        DimensionsNet primary = getPrimaryNetFromPlayer(player);
        Integer replaced = index.getReplacedPrimary(player.getUUID());
        boolean result = join.getAsBoolean();
        index.restorePrimary(player.getUUID(), primary == null ? PlayerNetIndex.NO_PRIMARY_NET : primary.getId(), replaced);
        return result;
    }

    /**
     * Take a network that cannot be loaded off the list of networks; call only on the server. Its file, if there is one, stays as it is.
     *
     * @return false if the network is not on the list or can be loaded
     */
    public static boolean forgetLostNet(MinecraftServer server, int netId)
    {
        NetRegistryIndex registry = NetRegistryIndex.get(server);
        if (!registry.isKnownNet(server, netId) || getNetFromId(server, netId) != null)
        {
            return false;
        }

        registry.unregisterNet(server, netId);
        PlayerNetIndex.get(server).forgetLostNet(netId);
        return true;
    }

    // Put converted old save data into the world save as a network; return true if the network is not deleted
    static boolean restore(MinecraftServer server, int id, CompoundTag tag)
    {
        DimensionsNet net = parse(tag).getOrThrow();
        server.getDataStorage().set(savedDataType(buildNetDataName(id)), net);
        return !net.deleted;
    }

    // Whether tag is this network as written by {@link #toTag}; deleted networks do not retain their number
    static boolean isSaveOf(int id, CompoundTag tag)
    {
        return (tag.getBooleanOr(SAVE_KEY_DELETED, false) || tag.getIntOr(SAVE_KEY_ID, DELETED_ID) == id)
                && hasStorage(tag);
    }

    private static boolean hasStorage(CompoundTag tag)
    {
        if (tag.getBooleanOr(SAVE_KEY_DELETED, false) && !tag.contains(SAVE_KEY_UNIFIED_STORAGE))
            return true;
        ListTag entries = tag.getCompoundOrEmpty(SAVE_KEY_UNIFIED_STORAGE).getList("stacks").orElse(null);
        if (entries == null)
            return false;
        for (Tag entry : entries)
        {
            if (!(entry instanceof CompoundTag slot) || !slot.contains("key") || slot.getLongOr("amount", -1L) < 0)
                return false;
        }
        return true;
    }

    // Validate after converting older slot layouts, before a deposit can overwrite a damaged file.
    private static DataResult<DimensionsNet> parse(CompoundTag tag)
    {
        int id = tag.getIntOr(SAVE_KEY_ID, DELETED_ID);
        tag.getCompound(SAVE_KEY_UNIFIED_STORAGE).ifPresent(LegacyItemData::updateStorage);
        if (!hasStorage(tag))
            return DataResult.error(() -> "Damaged storage of dimensional network #" + id + " in " + buildNetDataName(id)
                    + ".dat. The file is unchanged. Restore it from a backup before restarting the server.");
        return DataResult.success(fromTag(tag));
    }

    private static DimensionsNet fromTag(CompoundTag tag)
    {
        DimensionsNet net = new DimensionsNet(false);

        net.id = tag.getIntOr(SAVE_KEY_ID, DELETED_ID);
        net.customName = sanitizeCustomName(tag.getStringOr(SAVE_KEY_CUSTOM_NAME, ""));
        String owner = tag.getStringOr(SAVE_KEY_OWNER, "");
        if (!owner.isEmpty())
        {
            try
            {
                net.owner = UUID.fromString(owner);
            }
            catch (IllegalArgumentException e)
            {
                // Still read network resources if the owner is corrupt
                LOGGER.warn("Dimensional network #{}: skipped an unparsable owner UUID: {}", net.id, owner);
            }
        }

        // Wrap unparseable resources as error data and combine them into one log entry with the network id
        try (ErrorData.Report ignored = ErrorData.report("dimensional network #" + net.id + " in " + buildNetDataName(net.id) + ".dat"))
        {
            net.unifiedStorage.deserializeNBT(currentRegistryAccess(), tag.getCompoundOrEmpty(SAVE_KEY_UNIFIED_STORAGE));
        }

        if (tag.contains("EnergyStorage"))
        {
            CompoundTag energyTag = tag.getCompoundOrEmpty("EnergyStorage");
            if (energyTag.contains("Energy"))
            {
                net.unifiedStorage.restore(EnergyStackKey.INSTANCE, energyTag.getLongOr("Energy", 0L));
            }
        }

        readMembers(tag, SAVE_KEY_MANAGERS, net.managers, net.id);
        readMembers(tag, SAVE_KEY_PLAYERS, net.players, net.id);
        tag.getIntArray(SAVE_KEY_ABSORBED).ifPresent(ids -> {
            for (int absorbed : ids)
                net.absorbedNets.add(absorbed);
        });
        net.readAttachments(tag, currentRegistryAccess());
        net.deleted = tag.getBooleanOr(SAVE_KEY_DELETED, false);
        if (net.deleted) LOADED.remove(net);

        return net;
    }

    private CompoundTag toTag()
    {
        CompoundTag tag = new CompoundTag();

        tag.putInt(SAVE_KEY_ID, this.id);
        if (!this.customName.isEmpty())
        {
            tag.putString(SAVE_KEY_CUSTOM_NAME, this.customName);
        }
        if (this.owner != null)
        {
            tag.putString(SAVE_KEY_OWNER, this.owner.toString());
        }

        ListTag managerListTag = new ListTag();
        for (UUID manager : managers)
        {
            managerListTag.add(StringTag.valueOf(manager.toString()));
        }
        tag.put(SAVE_KEY_MANAGERS, managerListTag);

        ListTag playerListTag = new ListTag();
        for (UUID player : players)
        {
            playerListTag.add(StringTag.valueOf(player.toString()));
        }
        tag.put(SAVE_KEY_PLAYERS, playerListTag);

        HolderLookup.Provider registryAccess = currentRegistryAccess();
        tag.put(SAVE_KEY_UNIFIED_STORAGE, unifiedStorage.serializeNBT(registryAccess));
        tag.putBoolean(SAVE_KEY_DELETED, this.deleted);
        if (!absorbedNets.isEmpty())
            tag.putIntArray(SAVE_KEY_ABSORBED, absorbedNets.stream().mapToInt(Integer::intValue).toArray());

        writeAttachments(tag, registryAccess);

        return tag;
    }

    // Parse member UUIDs individually, skipping only the corrupt entry
    private static void readMembers(CompoundTag tag, String key, Set<UUID> into, int netId)
    {
        for (Tag entry : tag.getListOrEmpty(key))
        {
            String member = entry.asString().orElse(null);
            try
            {
                into.add(UUID.fromString(Objects.requireNonNullElse(member, "")));
            }
            catch (IllegalArgumentException e)
            {
                LOGGER.warn("Dimensional network #{}: skipped an unparsable player UUID in {}: {}", netId, key, entry);
            }
        }
    }

    // ---- Attached data ----

    /**
     * Value of this attached data type; create it with the default value if the network has none
     */
    @SuppressWarnings("unchecked")
    public <T> T getOrCreateData(NetDataType<T> type)
    {
        Object value = attachments.get(type);
        if (value == null)
        {
            value = type.createDefault();
            attachments.put(type, value);
            markChanged(type);
        }
        return (T) value;
    }

    // Changes to memory-only data do not require saving the network
    private void markChanged(NetDataType<?> type)
    {
        if (type.isPersistent())
            setDirty();
    }

    /**
     * Value of this attached data type, or empty if absent; does not create it
     */
    @SuppressWarnings("unchecked")
    public <T> Optional<T> getExistingData(NetDataType<T> type)
    {
        return Optional.ofNullable((T) attachments.get(type));
    }

    public boolean hasData(NetDataType<?> type)
    {
        return attachments.containsKey(type);
    }

    /**
     * Replace this attached data value and mark for saving
     *
     * @return previous value, or null if absent
     */
    @SuppressWarnings("unchecked")
    public <T> @Nullable T setData(NetDataType<T> type, T value)
    {
        Object previous = attachments.put(type, Objects.requireNonNull(value));
        markChanged(type);
        return (T) previous;
    }

    /**
     * Replace this attached data value with the result of update (using the default if absent) and mark for saving
     *
     * @return new value
     */
    public <T> T updateData(NetDataType<T> type, UnaryOperator<T> update)
    {
        T next = Objects.requireNonNull(update.apply(getOrCreateData(type)));
        attachments.put(type, next);
        markChanged(type);
        return next;
    }

    /**
     * Remove this attached data
     *
     * @return removed value, or empty if absent
     */
    @SuppressWarnings("unchecked")
    public <T> Optional<T> removeData(NetDataType<T> type)
    {
        Object previous = attachments.remove(type);
        if (previous != null)
        {
            lastWrittenAttachments.remove(type);
            markChanged(type);
        }
        return Optional.ofNullable((T) previous);
    }

    private void writeAttachments(CompoundTag tag, HolderLookup.Provider registryAccess)
    {
        CompoundTag out = new CompoundTag();
        unknownAttachments.forEach(out::put);
        RegistryOps<Tag> ops = registryAccess.createSerializationContext(NbtOps.INSTANCE);
        for (Map.Entry<NetDataType<?>, Object> entry : attachments.entrySet())
        {
            NetDataType<?> type = entry.getKey();
            if (!type.isPersistent())
                continue;
            Identifier typeId = BDRegistries.NET_DATA_TYPES.get().getKey(type);
            if (typeId == null)
            {
                LOGGER.error("Dimensional network #{}: an attached data type is not registered in {} and cannot be saved", id, BDRegistries.NET_DATA_TYPE_KEY.identifier());
                continue;
            }
            Tag encoded = encodeAttachment(type, entry.getValue(), ops);
            if (encoded != null)
                lastWrittenAttachments.put(type, encoded);
            else
                encoded = lastWrittenAttachments.get(type);
            if (encoded != null)
                out.put(typeId.toString(), encoded);
        }
        if (!out.isEmpty())
            tag.put(ATTACHMENTS_TAG, out);
        if (!quarantinedAttachments.isEmpty())
        {
            CompoundTag quarantine = new CompoundTag();
            quarantinedAttachments.forEach(quarantine::put);
            tag.put(QUARANTINE_TAG, quarantine);
        }
    }

    @SuppressWarnings("unchecked")
    private <T> @Nullable Tag encodeAttachment(NetDataType<T> type, Object value, RegistryOps<Tag> ops)
    {
        try
        {
            DataResult<Tag> result = type.codec().encodeStart(ops, (T) value);
            if (result.result().isPresent())
                return result.result().get();
            LOGGER.error("Dimensional network #{}: failed to encode attached data {}, keeping the last saved content: {}", id,
                    BDRegistries.NET_DATA_TYPES.get().getKey(type), result.error().map(DataResult.Error::message).orElse(""));
        }
        catch (Throwable e)
        {
            LOGGER.error("Dimensional network #{}: error while encoding attached data {}, keeping the last saved content", id, BDRegistries.NET_DATA_TYPES.get().getKey(type), e);
        }
        return null;
    }

    private void readAttachments(CompoundTag tag, HolderLookup.Provider registryAccess)
    {
        // Read data already in quarantine first; newly failed data gets a different key and does not overwrite it
        CompoundTag quarantine = tag.getCompoundOrEmpty(QUARANTINE_TAG);
        for (String key : quarantine.keySet())
            quarantinedAttachments.put(key, quarantine.get(key));
        if (!quarantine.isEmpty())
            LOGGER.warn("Dimensional network #{}: {} attached data entries are quarantined: {}", id, quarantine.size(), quarantine.keySet());

        RegistryOps<Tag> ops = registryAccess.createSerializationContext(NbtOps.INSTANCE);
        CompoundTag in = tag.getCompoundOrEmpty(ATTACHMENTS_TAG);
        for (String key : in.keySet())
        {
            Tag raw = in.get(key);
            Identifier typeId = Identifier.tryParse(key);
            NetDataType<?> type = typeId == null ? null : BDRegistries.NET_DATA_TYPES.get().getValue(typeId);
            if (type == null)
            {
                unknownAttachments.put(key, raw);
                continue;
            }
            // This data is now memory-only, so old saved content is no longer read
            if (!type.isPersistent())
                continue;
            String failure = decodeAttachment(type, raw, ops);
            if (failure != null)
            {
                quarantine(key, raw);
                LOGGER.error("Dimensional network #{}: attached data {} cannot be parsed and is kept in quarantine as is: {}", id, key, failure);
            }
        }
        if (!unknownAttachments.isEmpty())
            LOGGER.warn("Dimensional network #{}: {} attached data entries have unregistered types (is their mod missing?), kept as is: {}", id, unknownAttachments.size(), unknownAttachments.keySet());
    }

    // On successful parsing, add the attached data and return null; otherwise return the reason
    private <T> @Nullable String decodeAttachment(NetDataType<T> type, Tag raw, RegistryOps<Tag> ops)
    {
        try
        {
            DataResult<T> result = type.codec().parse(ops, raw);
            if (result.result().isPresent())
            {
                attachments.put(type, result.result().get());
                lastWrittenAttachments.put(type, raw);
                return null;
            }
            return result.error().map(DataResult.Error::message).orElse("unknown");
        }
        catch (Throwable e)
        {
            return e.toString();
        }
    }

    // Merge the other network's attached data, using the type's declared merge method when both have it
    private void absorbAttachments(DimensionsNet other)
    {
        for (Map.Entry<NetDataType<?>, Object> entry : other.attachments.entrySet())
            absorbAttachment(entry.getKey(), entry.getValue());
        other.unknownAttachments.forEach((key, raw) -> {
            if (unknownAttachments.putIfAbsent(key, raw) != null)
                quarantine(key + "@net" + other.id, raw);
        });
        other.quarantinedAttachments.forEach(this::quarantine);
    }

    // Add to quarantine, appending a number if the key is occupied without overwriting existing data
    private void quarantine(String key, Tag raw)
    {
        String free = key;
        for (int n = 2; quarantinedAttachments.containsKey(free); n++)
            free = key + "#" + n;
        quarantinedAttachments.put(free, raw);
    }

    @SuppressWarnings("unchecked")
    private <T> void absorbAttachment(NetDataType<T> type, Object absorbed)
    {
        T kept = (T) attachments.get(type);
        attachments.put(type, kept == null ? (T) absorbed : type.merge(kept, (T) absorbed));
    }


    // Functions

    /**
     * Get the network id
     */
    public int getId()
    {
        return id;
    }

    /**
     * Get the display name. If the custom name is empty, return the localized default name.
     */
    public Component getNetworkName()
    {
        return getNetworkName(this.id, this.customName);
    }

    /**
     * Reuse the same naming rule where there is no DimensionsNet instance, such as client snapshots.
     */
    public static Component getNetworkName(int netId, @Nullable String customName)
    {
        String sanitizedName = sanitizeCustomName(customName);
        if (!sanitizedName.isEmpty())
        {
            return Component.literal(sanitizedName);
        }

        return Component.translatable("menu.text.beyonddimensions.net.default_name", netId);
    }

    public String getCustomName()
    {
        return customName;
    }

    public boolean hasCustomName()
    {
        return !customName.isEmpty();
    }

    public void setCustomName(@Nullable String customName)
    {
        String sanitizedName = sanitizeCustomName(customName);
        if (Objects.equals(this.customName, sanitizedName))
        {
            return;
        }

        this.customName = sanitizedName;
        setDirty();
    }

    /**
     * Set the network id
     */
    public void setId(int Id)
    {
        this.id = Id;
        setDirty();
    }

    /**
     * Get the network owner's uuid
     */
    public UUID getOwner()
    {
        return owner;
    }

    /**
     * Set a new network owner
     * <p>
     * This does not remove the previous owner, who becomes a network administrator
     */
    public void setOwner(UUID owner)
    {
        setOwner(owner, true);
    }

    private void setOwner(UUID owner, boolean dispatchEvent)
    {
        UUID beforeOwner = this.owner;

        this.owner = owner;
        addManager(owner, false);
        setDirty();

        if (dispatchEvent && beforeOwner != null && !beforeOwner.equals(owner))
        {
            DimensionsNetEvent.OwnerChanged.BUS.post(new DimensionsNetEvent.OwnerChanged(this, beforeOwner, owner));
        }
    }

    /**
     * Get the set of all administrator uuids
     */
    public Set<UUID> getManagers()
    {
        return managers;
    }

    /**
     * Add a network administrator
     *
     * @param managerId uuid of the administrator to add
     */
    public void addManager(UUID managerId)
    {
        addManager(managerId, true);
    }

    private void addManager(UUID managerId, boolean dispatchEvent)
    {
        Objects.requireNonNull(managerId);
        boolean wasMember = players.contains(managerId);
        boolean managerAdded = managers.add(managerId);
        boolean playerAdded = addPlayer(managerId, false);

        if (!managerAdded && !playerAdded)
        {
            return;
        }

        if (managerAdded && !playerAdded)
        {
            setDirty();
        }

        if (dispatchEvent && managerAdded)
        {
            DimensionsNetEvent.MemberChangeState changeState = wasMember
                    ? DimensionsNetEvent.MemberChangeState.PROMOTED_TO_MANAGER
                    : DimensionsNetEvent.MemberChangeState.JOINED_AS_MANAGER;
            DimensionsNetEvent.MemberChanged.BUS.post(new DimensionsNetEvent.MemberChanged(this, managerId, changeState));
        }
    }

    /**
     * Remove a network administrator, who becomes a member
     * <p>
     * The current owner cannot be removed directly
     */
    public void removeManager(UUID managerId)
    {
        Objects.requireNonNull(managerId);
        if (managerId.equals(owner))
        {
            return;
        }
        if (managers.remove(managerId))
        {
            setDirty();
            DimensionsNetEvent.MemberChanged.BUS.post(new DimensionsNetEvent.MemberChanged(
                    this,
                    managerId,
                    DimensionsNetEvent.MemberChangeState.DEMOTED_TO_MEMBER
            ));
        }
    }

    /**
     * Get the set of all players in the current network
     */
    public Set<UUID> getPlayers()
    {
        return players;
    }

    /**
     * Add a network member
     */
    public void addPlayer(UUID playerId)
    {
        addPlayer(playerId, true);
    }

    private boolean addPlayer(UUID playerId, boolean dispatchEvent)
    {
        Objects.requireNonNull(playerId);
        if (players.add(playerId))
        {
            syncPlayerMembership(playerId, true);
            setDirty();

            if (dispatchEvent)
            {
                DimensionsNetEvent.MemberChangeState changeState = managers.contains(playerId)
                        ? DimensionsNetEvent.MemberChangeState.JOINED_AS_MANAGER
                        : DimensionsNetEvent.MemberChangeState.JOINED_AS_MEMBER;
                DimensionsNetEvent.MemberChanged.BUS.post(new DimensionsNetEvent.MemberChanged(this, playerId, changeState));
            }
            return true;
        }
        return false;
    }

    /**
     * Kick a player from the network; the current owner cannot be removed directly
     * <p>
     * Any other member can be removed directly
     */
    public void removePlayer(UUID playerId)
    {
        removePlayer(playerId, true);
    }

    /**
     * Let a player leave the network voluntarily; the current owner cannot leave directly.
     */
    public void leavePlayer(UUID playerId)
    {
        removePlayer(playerId, false);
    }

    private void removePlayer(UUID playerId, boolean kicked)
    {
        Objects.requireNonNull(playerId);
        if (playerId.equals(owner))
        {
            return;
        }
        if (players.remove(playerId))
        {
            boolean wasManager = managers.remove(playerId);
            syncPlayerRemoval(playerId);
            setDirty();

            DimensionsNetEvent.MemberChangeState changeState;
            if (kicked)
            {
                changeState = wasManager
                        ? DimensionsNetEvent.MemberChangeState.KICKED_AS_MANAGER
                        : DimensionsNetEvent.MemberChangeState.KICKED_AS_MEMBER;
            }
            else
            {
                changeState = wasManager
                        ? DimensionsNetEvent.MemberChangeState.LEFT_AS_MANAGER
                        : DimensionsNetEvent.MemberChangeState.LEFT_AS_MEMBER;
            }
            DimensionsNetEvent.MemberChanged.BUS.post(new DimensionsNetEvent.MemberChanged(this, playerId, changeState));
        }
    }

    /**
     * Whether the player is the owner
     *
     * @param player player
     * @return true if the player is the owner
     */
    public boolean isOwner(Player player)
    {
        return player.getUUID().equals(getOwner());
    }

    /**
     * Whether the player uuid belongs to the owner
     *
     * @param playerId player uuid
     * @return true if the player is the owner
     */
    public boolean isOwner(UUID playerId)
    {
        return playerId.equals(getOwner());
    }

    /**
     * Whether the player is an administrator
     */
    public boolean isManager(Player player)
    {
        return managers.contains(player.getUUID());
    }

    /**
     * Whether the player uuid belongs to an administrator
     */
    public boolean isManager(UUID playerId)
    {
        return managers.contains(playerId);
    }

    /**
     * Merge another network's resources and players; its bound blocks unbind automatically when the other network is marked deleted
     * <p>
     * Does nothing if {@link #canMerge} returns false. Server only
     *
     * @param otherNet network to merge
     */
    public void mergeOtherNet(DimensionsNet otherNet)
    {
        if (otherNet == this || deleted || otherNet.deleted)
            return;
        if (!canMerge(otherNet))
        {
            LOGGER.warn("Dimensional network #{}: did not merge network #{}, because one network cannot hold their combined contents or a transfer or merge is running", id, otherNet.id);
            return;
        }
        merging = true;
        otherNet.merging = true;
        try
        {
            merge(otherNet);
        }
        finally
        {
            merging = false;
            otherNet.merging = false;
        }
    }

    // Set during a merge. Listeners hear of new members before it is complete and must not start another merge with either network.
    private boolean merging;

    private void merge(DimensionsNet otherNet)
    {
        // Attachments first: the code of another mod may fail here, and nothing has moved yet
        absorbAttachments(otherNet);
        // Merge unified storage as-is, without capacity or type limits. Listeners hear of it at the end, because they may use either network.
        List<KeyAmount> contents = unifiedStorage.takeAll(otherNet.unifiedStorage);
        setDirty();
        otherNet.setDirty();
        // Merge players and administrators
        PlayerNetIndex index = PlayerNetIndex.get(ServerLifecycleHooks.getCurrentServer());
        for (Map.Entry<UUID, PlayerPermissionInfo> entry : otherNet.getPlayerPermissionInfoMap(ServerLifecycleHooks.getCurrentServer()).entrySet())
        {
            int primary = index.getPrimaryNetId(entry.getKey());
            Integer replaced = index.getReplacedPrimary(entry.getKey());
            if (entry.getValue().level() == NetPermissionlevel.Owner || entry.getValue().level() == NetPermissionlevel.Manager)
                addManager(entry.getKey());
            else if (entry.getValue().level() == NetPermissionlevel.Member)
                addPlayer(entry.getKey());
            // Joining switches the primary network, but a member of both networks does not join again. Keep a third choice; this network replaces the one that disappears.
            if (primary != PlayerNetIndex.NO_PRIMARY_NET)
                index.restorePrimary(entry.getKey(), primary == otherNet.getId() ? id : primary, replaced);
        }

        // Destroy the other network
        absorb(otherNet);
        otherNet.destroySelf(contents);
        unifiedStorage.announce(contents);
    }

    // Remember a merged network until its file no longer has the contents that are now here
    private void absorb(DimensionsNet otherNet)
    {
        otherNet.absorbedBy = this;
        otherNet.absorbedAs = otherNet.id;
        absorbedNets.add(otherNet.id);
        absorbedNets.addAll(otherNet.absorbedNets);
    }

    Set<Integer> absorbedNets()
    {
        return Set.copyOf(absorbedNets);
    }

    // absorbed: what absorbedNets was when the written file was encoded
    void onSaved(Set<Integer> absorbed)
    {
        absorbedOnDisk.addAll(absorbed);
    }

    // Whether the file of this deleted network may be emptied, because its contents are in another file or were thrown away
    boolean isContentSaved()
    {
        DimensionsNet keeper = absorbedBy;
        if (emptiedOnDisk || keeper == null)
            return true;
        for (; keeper != null; keeper = keeper.absorbedBy)
        {
            if (keeper.absorbedOnDisk.contains(absorbedAs))
                return true;
        }
        return false;
    }

    void onDeletionSaved()
    {
        emptiedOnDisk = true;
        for (DimensionsNet keeper = absorbedBy; keeper != null; keeper = keeper.absorbedBy)
            keeper.forgetAbsorbed(absorbedAs);
    }

    private void forgetAbsorbed(int netId)
    {
        absorbedOnDisk.remove(netId);
        if (absorbedNets.remove(netId))
            setDirty();
    }

    /**
     * Finish merges into this network, even if it was deleted afterwards
     */
    static void finishMerges(MinecraftServer server, int id, PlayerNetIndex index)
    {
        DimensionsNet net = server.getDataStorage().get(savedDataType(buildNetDataName(id)));
        if (net != null)
            net.finishMerges(server, index);
    }

    static boolean hasUnfinishedMerges(MinecraftServer server, int id)
    {
        DimensionsNet net = server.getDataStorage().get(savedDataType(buildNetDataName(id)));
        return net != null && !net.absorbedNets.isEmpty();
    }

    /**
     * Delete networks that were merged into this one shortly before a crash, if their files still have the contents that were here
     */
    private void finishMerges(MinecraftServer server, PlayerNetIndex index)
    {
        for (int netId : List.copyOf(absorbedNets))
        {
            // Its players switched to this network, but the crash may have come before that was saved
            if (!deleted)
                index.replacePrimary(netId, id);
            DimensionsNet other = netId == id ? null : getNetFromId(server, netId);
            if (other == null)
            {
                // Keep the note about an unreadable file, which could come back from a backup
                if (netId == id || isDeleted(server, netId) || Files.notExists(NetRegistryIndex.netFile(server, netId)))
                    forgetAbsorbed(netId);
                continue;
            }
            if (deleted)
                LOGGER.warn("Dimensional network #{} was merged into another network, which was deleted just before the server stopped without saving everything. It is deleted now too", netId);
            else
                LOGGER.warn("Dimensional network #{} was merged into #{} just before the server stopped without saving everything. Its contents are in network #{}, so it is deleted now", netId, id, id);
            other.absorbedBy = this;
            other.absorbedAs = netId;
            absorbedOnDisk.add(netId);
            other.setDirty();
            other.destroySelf(List.copyOf(other.unifiedStorage.getStorage()));
        }
    }

    /**
     * Whether the contents of both networks fit into one. The amount of a resource cannot exceed {@link Long#MAX_VALUE}.
     */
    public boolean canMerge(DimensionsNet otherNet)
    {
        if (merging || otherNet.merging || unifiedStorage.hasPendingTransfer() || otherNet.unifiedStorage.hasPendingTransfer())
            return false;
        for (KeyAmount stack : otherNet.unifiedStorage.getStorage())
        {
            if (unifiedStorage.getStackByKey(stack.key()).amount() > Long.MAX_VALUE - stack.amount())
                return false;
        }
        return true;
    }

    /**
     * Destroy the current network unless a transfer or merge is still in progress.
     */
    public void destroySelf()
    {
        if (!merging && !unifiedStorage.hasPendingTransfer())
            destroySelf(List.copyOf(this.unifiedStorage.getStorage()));
    }

    // contents: what the network held, for listeners
    private void destroySelf(List<KeyAmount> contents)
    {
        if (this.deleted)
        {
            return;
        }

        int previousNetId = this.id;
        DimensionsNetEvent.Destroyed destroyedEvent = new DimensionsNetEvent.Destroyed(
                previousNetId,
                this.customName,
                contents,
                this.owner,
                Set.copyOf(this.managers),
                Set.copyOf(this.players),
                Map.copyOf(this.attachments)
        );

        this.deleted = true;
        LOADED.remove(this);
        List<UUID> playerIds = new ArrayList<>(this.players);
        for (UUID playerId : playerIds)
        {
            syncPlayerRemoval(playerId, previousNetId);
        }

        // There is a problem: we cannot actually delete existing SaveData.
        // Instead, remove references to the data associated with this SaveData.
        // Then set all corresponding storage capacities to 0
        this.owner = null;
        this.managers.clear();
        this.players.clear();
        this.id = DELETED_ID; // Use -99 as a special marker for deletion
        this.attachments.clear();
        this.unknownAttachments.clear();
        this.quarantinedAttachments.clear();
        this.lastWrittenAttachments.clear();
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null)
        {
            NetRegistryIndex.get(server).unregisterNet(server, previousNetId);
        }
        // Notify storage listeners once, after lookup and extraction are both unavailable.
        this.unifiedStorage.slotCapacity = 0L;
        this.unifiedStorage.slotMaxSize = 0;
        this.unifiedStorage.clearStorage();
        DimensionsNetEvent.Destroyed.BUS.post(destroyedEvent);
    }


    /**
     * Get a mapping of all current network player UUIDs to their highest permission levels
     */
    public HashMap<UUID, PlayerPermissionInfo> getPlayerPermissionInfoMap(@NotNull MinecraftServer dataProvider)
    {

        HashMap<UUID, PlayerPermissionInfo> infoMap = new HashMap<>();
        for (UUID playerId : players)
        {
            if (isOwner(playerId))
            {
                infoMap.put(playerId, new PlayerPermissionInfo(PlayerNameHelper.getPlayerNameByUUID(playerId, dataProvider), NetPermissionlevel.Owner));
            }
            else if (isManager(playerId))
            {
                infoMap.put(playerId, new PlayerPermissionInfo(PlayerNameHelper.getPlayerNameByUUID(playerId, dataProvider), NetPermissionlevel.Manager));
            }
            else
            {
                infoMap.put(playerId, new PlayerPermissionInfo(PlayerNameHelper.getPlayerNameByUUID(playerId, dataProvider), NetPermissionlevel.Member));
            }
        }
        return infoMap;
    }

    /**
     * Get the current network's unified storage, where network resources are stored
     *
     * @return the current network's unified storage
     */
    public @NotNull UnifiedStorage getUnifiedStorage()
    {
        return this.unifiedStorage;
    }

    /**
     * Run tasks registered with {@link NetTickTasks}, called centrally by {@link #tickLoaded}
     */
    public void onServerTick(ServerTickEvent.Pre event)
    {
        NetTickTasks.run(this);
    }

    private void syncPlayerMembership(UUID playerId, boolean switchPrimary)
    {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || id < 0)
        {
            return;
        }

        PlayerNetIndex.get(server).addMembership(playerId, id, switchPrimary);
        var online = server.getPlayerList().getPlayer(playerId);
        if (online != null)
            PlayerWorkbenches.of(online).setGuest(false);
    }

    private void syncPlayerRemoval(UUID playerId)
    {
        syncPlayerRemoval(playerId, this.id);
    }

    private static void syncPlayerRemoval(UUID playerId, int netId)
    {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || netId < 0)
        {
            return;
        }

        PlayerNetIndex.get(server).removeMembership(playerId, netId);
    }

    private static String sanitizeCustomName(@Nullable String customName)
    {
        if (customName == null)
        {
            return "";
        }

        String trimmedName = customName.trim();
        if (trimmedName.isEmpty())
        {
            return "";
        }

        return limitNetworkName(trimmedName).trim();
    }

    /** Keep spaces while editing and stop only at a complete code point. */
    public static String limitNetworkName(String name)
    {
        StringBuilder builder = new StringBuilder(Math.min(name.length(), MAX_NETWORK_NAME_LENGTH));
        int appendedCodePoints = 0;
        for (int offset = 0; offset < name.length() && appendedCodePoints < MAX_NETWORK_NAME_LENGTH; )
        {
            int codePoint = name.codePointAt(offset);
            offset += Character.charCount(codePoint);
            if (Character.isISOControl(codePoint))
            {
                continue;
            }

            builder.appendCodePoint(codePoint);
            appendedCodePoints++;
        }
        return builder.toString();
    }
}
