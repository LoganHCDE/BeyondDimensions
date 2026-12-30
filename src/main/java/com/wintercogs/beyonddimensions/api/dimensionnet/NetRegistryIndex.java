package com.wintercogs.beyonddimensions.api.dimensionnet;

import com.mojang.serialization.Codec;
import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.util.SaveOrigin;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@EventBusSubscriber(modid = BDConstants.MODID)
final class NetRegistryIndex extends SavedData
{
    /**
     * Fixed save name for the network registry.
     */
    static final String DATA_NAME = "bd_net_registry_index";

    private static final String ACTIVE_NET_IDS = "active_net_ids";
    private static final String NEXT_NET_ID = "next_net_id";
    private static final String INITIALIZED = "initialized";
    private static final String ORIGIN = "origin";
    private static final Pattern LEGACY_NET_FILE_PATTERN = Pattern.compile(Pattern.quote(DimensionsNet.NET_DATA_PREFIX) + "(\\d{1,10})\\.dat");
    private static final Codec<NetRegistryIndex> CODEC = CompoundTag.CODEC.xmap(NetRegistryIndex::fromTag, NetRegistryIndex::toTag);
    private static final SavedDataType<NetRegistryIndex> SAVED_DATA_TYPE = new SavedDataType<>(
            BeyondDimensions.makeId(DATA_NAME),
            NetRegistryIndex::new,
            CODEC,
            DataFixTypes.SAVED_DATA_COMMAND_STORAGE
    );

    /**
     * Set of currently valid network IDs.
     */
    private final TreeSet<Integer> activeNetIds = new TreeSet<>();

    /**
     * Current candidate for the next network ID.
     */
    private int nextNetId;

    /**
     * Whether the network registry has completed initialization or old save migration.
     */
    private boolean initialized;

    /**
     * The loaded registry lacks fields and network files must be rescanned; not persisted.
     */
    private boolean incomplete;

    /**
     * The world's relationship to 1.21.1 determines how unversioned data is read.
     */
    private SaveOrigin origin = SaveOrigin.CURRENT;

    /**
     * Get the network registry data, creating it if absent.
     *
     * @param server current server
     * @return network registry data for the current world
     */
    static NetRegistryIndex get(MinecraftServer server)
    {
        return server.getDataStorage().computeIfAbsent(SAVED_DATA_TYPE);
    }

    @Override
    public void setDirty(boolean dirty)
    {
        super.setDirty(dirty);
        if (dirty)
            NetSaves.markChanged();
    }

    /**
     * Read the network registry from disk.
     *
     * @param tag saved NBT
     * @return deserialized network registry
     */
    private static NetRegistryIndex fromTag(CompoundTag tag)
    {
        NetRegistryIndex index = new NetRegistryIndex();
        index.incomplete = !(tag.get(ACTIVE_NET_IDS) instanceof ListTag);
        for (var element : tag.getListOrEmpty(ACTIVE_NET_IDS))
        {
            if (element instanceof IntTag id && id.intValue() >= 0)
                index.observeExistingNet(id.intValue(), true);
            else
                index.incomplete = true;
        }
        index.nextNetId = Math.max(index.nextNetId, tag.getIntOr(NEXT_NET_ID, 0));
        index.origin = SaveOrigin.CODEC.byName(tag.getStringOr(ORIGIN, ""), SaveOrigin.CURRENT);
        // Treat an unknown import state as complete: importing again would restore resources already taken
        index.initialized = tag.getBooleanOr(INITIALIZED, index.origin == SaveOrigin.IMPORTED);
        index.incomplete |= !tag.contains(NEXT_NET_ID) || !tag.contains(INITIALIZED);
        return index;
    }

    /**
     * Write the network registry to disk.
     *
     * @return written NBT
     */
    private CompoundTag toTag()
    {
        CompoundTag tag = new CompoundTag();
        ListTag activeNetIdTags = new ListTag();
        for (int netId : activeNetIds)
        {
            activeNetIdTags.add(IntTag.valueOf(netId));
        }
        tag.put(ACTIVE_NET_IDS, activeNetIdTags);
        tag.putInt(NEXT_NET_ID, nextNetId);
        tag.putBoolean(INITIALIZED, initialized);
        tag.putString(ORIGIN, origin.getSerializedName());
        return tag;
    }

    /**
     * Initialize the network registry if needed.
     * <p>
     * For an old save, migrate once by scanning network data files under `world/data`.
     * Subsequent runs do not depend on range scanning.
     *
     * @param server current server
     */
    void ensureInitialized(MinecraftServer server)
    {
        if (initialized && !incomplete)
        {
            return;
        }

        boolean changed = migrateLegacyData(server);
        // Before the import: a network from 1.21.1 that cannot be imported never had a file here
        observeLostNets(server);
        importFrom1211(server);
        changed |= !initialized || incomplete;
        initialized = true;
        incomplete = false;
        if (changed)
        {
            setDirty();
        }
    }

    /**
     * Allocate a new network ID.
     * <p>
     * This only supplies an available candidate ID; it does not advance the next ID
     * or add it to the valid network set. Only successful explicit registration
     * advances the next candidate ID.
     * The caller must explicitly call {@link #registerNet(MinecraftServer, int)} after creating the network.
     *
     * @param server current server
     * @return newly allocated network ID
     */
    int allocateNetId(MinecraftServer server)
    {
        ensureInitialized(server);
        // Even if the registry and disk disagree, do not create a new network over an existing file
        while (Files.exists(netFile(server, nextNetId)))
        {
            nextNetId++;
            setDirty();
        }
        return allocateNetId();
    }

    /**
     * Add networks created just before a crash. Their files are written at once, this registry a moment later.
     * Call this before {@link #reserveNetIds}: the player list may have been saved in between, and its number is already higher then.
     *
     * @param server current server
     */
    void addUnlistedNets(MinecraftServer server)
    {
        ensureInitialized(server);
        int known = knownNetIds(server);
        for (int netId : savedNetIds(server))
        {
            // A deleted one may still have to finish a merge. It leaves the list right after that.
            if (netId >= nextNetId && (netId <= MAX_LOST_NET_ID || mayBeNew(netId, known)) && observeExistingNet(netId, true))
                setDirty();
        }
    }

    /**
     * Register a valid network.
     *
     * @param server current server
     * @param netId network ID
     */
    void registerNet(MinecraftServer server, int netId)
    {
        ensureInitialized(server);
        if (registerNet(netId))
        {
            setDirty();
            PlayerNetIndex.get(server).saveNextNetId(nextNetId);
        }
    }

    /**
     * Keep all network IDs below a number from going to new networks.
     *
     * @return next network ID, which may be higher already
     */
    int reserveNetIds(int netId)
    {
        if (observeExistingNet(netId - 1, false))
        {
            setDirty();
        }
        return nextNetId;
    }

    /**
     * Unregister a valid network.
     *
     * @param server current server
     * @param netId network ID
     */
    void unregisterNet(MinecraftServer server, int netId)
    {
        ensureInitialized(server);
        if (activeNetIds.remove(netId))
        {
            setDirty();
        }
    }

    /**
     * Get all valid network IDs.
     *
     * @param server current server
     * @return valid network IDs sorted in ascending order
     */
    List<Integer> getActiveNetIds(MinecraftServer server)
    {
        ensureInitialized(server);
        return new ArrayList<>(activeNetIds);
    }

    /**
     * Check whether a network is registered as valid.
     *
     * @param server current server
     * @param netId network ID
     * @return {@code true} if the network remains in the valid set
     */
    boolean isKnownNet(MinecraftServer server, int netId)
    {
        ensureInitialized(server);
        return activeNetIds.contains(netId);
    }

    /**
     * Migrate network registry information from old network save files.
     *
     * @param server current server
     * @return {@code true} if migration changed state
     */
    private boolean migrateLegacyData(MinecraftServer server)
    {
        boolean changed = false;
        int known = knownNetIds(server);
        for (int netId : savedNetIds(server))
        {
            if (netId > MAX_FILE_NET_ID && !mayBeNew(netId, known))
            {
                continue;
            }
            // Keep a network whose file cannot be read, so its members get it back once the file is restored
            changed |= observeExistingNet(netId, !DimensionsNet.isDeleted(server, netId) || DimensionsNet.hasUnfinishedMerges(server, netId));
        }

        return changed;
    }

    private static Set<Integer> savedNetIds(MinecraftServer server)
    {
        Set<Integer> netIds = new TreeSet<>();
        Path dataPath = dataPath(server);
        if (!Files.isDirectory(dataPath))
        {
            return netIds;
        }

        try (var paths = Files.list(dataPath))
        {
            for (Path path : (Iterable<Path>) paths::iterator)
            {
                Matcher matcher = LEGACY_NET_FILE_PATTERN.matcher(path.getFileName().toString());
                if (matcher.matches() && Files.isRegularFile(path))
                {
                    long netId = Long.parseLong(matcher.group(1));
                    if (netId < Integer.MAX_VALUE)
                        netIds.add((int) netId);
                }
            }
        }
        catch (IOException exception)
        {
            throw new IllegalStateException("Failed to list the saved dimensional networks", exception);
        }
        return netIds;
    }

    // Higher numbers in the player list are damage, and a new file with one is not from this mod. Following them would use up the numbers for new networks.
    private static final int MAX_LOST_NET_ID = 1_000_000;
    // A file with a higher number cannot be from this mod unless the numbers have come that far
    private static final int MAX_FILE_NET_ID = 999_999_999;
    // Files of new networks can be missing, so the next one does not have to follow at once
    private static final int MAX_MISSING_NETS = 1000;

    // High numbers are in use if a file with one raised the next number before. New networks then get the ones right after it.
    private boolean mayBeNew(int netId, int known)
    {
        return netId < known || netId - MAX_MISSING_NETS <= nextNetId;
    }

    // All numbers below this one are taken, as far as the player list knows
    private static int knownNetIds(MinecraftServer server)
    {
        PlayerNetIndex players = PlayerNetIndex.getIfPresent(server);
        return players == null ? 0 : players.savedNextNetId();
    }

    // A saved primary network without a file is a lost network: deleting one clears these entries.
    // Keep it registered, so its number is not reused, the log names it, and it works again once the file is restored.
    private void observeLostNets(MinecraftServer server)
    {
        PlayerNetIndex players = PlayerNetIndex.getIfPresent(server);
        if (players == null)
        {
            return;
        }
        observeExistingNet(players.savedNextNetId() - 1, false);
        for (int netId : players.copyPrimaryNetIds().values())
        {
            if ((netId <= MAX_LOST_NET_ID || netId < players.savedNextNetId()) && !Files.exists(netFile(server, netId)))
            {
                observeExistingNet(netId, true);
            }
        }
    }

    private void importFrom1211(MinecraftServer server)
    {
        if (origin != SaveOrigin.IMPORTED || !LegacyNetImport.hasOldData(server))
        {
            return;
        }
        try
        {
            observeExistingNet(LegacyNetImport.nextNetId(server) - 1, false);
        }
        catch (IllegalStateException exception)
        {
            // The player list gets its copy after an import, so it covers the old numbers too, and the old list may be gone by now
            PlayerNetIndex players = initialized ? PlayerNetIndex.getIfPresent(server) : null;
            if (players == null || players.savedNextNetId() == 0)
                throw exception;
            BeyondDimensions.LOGGER.warn("Could not read the network numbers used on Minecraft 1.21.1. Using the next number saved in the player list, {}.", players.savedNextNetId(), exception.getCause());
        }
        // An interrupted import may have saved only some networks; import the rest, but do not repeat a completed import
        if (!initialized)
            LegacyNetImport.run(server, netId -> observeExistingNet(netId, true), netId -> observeExistingNet(netId, false));
    }

    static Path dataPath(MinecraftServer server)
    {
        return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(BDConstants.MODID);
    }

    /**
     * Save file for a network.
     */
    static Path netFile(MinecraftServer server, int netId)
    {
        return dataPath(server).resolve(DimensionsNet.buildNetDataName(netId) + ".dat");
    }

    /**
     * Determine the world's origin before reading chunks and players.
     *
     * @param event server about-to-start event
     */
    @SubscribeEvent
    private static void onServerAboutToStart(ServerAboutToStartEvent event)
    {
        MinecraftServer server = event.getServer();
        Path file = dataPath(server).resolve(DATA_NAME + ".dat");
        if (Files.exists(file) && server.getDataStorage().get(SAVED_DATA_TYPE) == null)
            throw new IllegalStateException("Cannot read the dimensional network registry " + file
                    + ". Restore it from a backup before restarting to avoid reusing a network number.");
        NetRegistryIndex index = NetRegistryIndex.get(server);
        PlayerNetIndex players = index.origin == SaveOrigin.CURRENT && !index.initialized ? PlayerNetIndex.getIfPresent(server) : null;
        SaveOrigin copy = players == null ? SaveOrigin.CURRENT : players.savedOrigin();
        // With a copy of the origin the world has been through this before, even if no network file is left
        if (index.origin == SaveOrigin.CURRENT && !index.initialized && (copy != SaveOrigin.CURRENT || hasNetFiles(server)))
        {
            index.recoverOrigin(server, file, copy);
        }
        else if (index.origin == SaveOrigin.CURRENT && LegacyNetImport.hasOldData(server))
        {
            // Origin is recorded before import. Without it, existing 26.x networks may have IDs that collide with old networks
            index.origin = index.initialized ? SaveOrigin.MIXED : SaveOrigin.IMPORTED;
            index.setDirty();
            if (index.origin == SaveOrigin.IMPORTED)
                index.saveImportStart(server);
        }
        SaveOrigin.setWorld(index.origin);
        // Run the one-time conversion before the dedicated server starts timing ticks.
        if (index.origin == SaveOrigin.IMPORTED && !index.initialized)
            index.ensureInitialized(server);
        if (index.origin == SaveOrigin.MIXED)
        {
            BeyondDimensions.LOGGER.warn("The dimensional networks from Minecraft 1.21.1 are not imported into this world. Either it already had networks from a 26.x version when 26.4 first found the old ones, or its network registry was lost and the origin of its networks could not be verified. Items bound before 26.4 are unbound because their network numbers may have been reused. To keep the old networks, open a backup made on 1.21.1");
        }
    }

    // The world has saved networks but no registry. Find out where they came from, or an imported world would lose its old bindings
    private void recoverOrigin(MinecraftServer server, Path file, SaveOrigin copy)
    {
        boolean oldData = LegacyNetImport.hasOldData(server);
        String doubt = null;
        if (copy != SaveOrigin.CURRENT)
        {
            // Without any network the numbers in use are unknown, and a new network could get the number of an old binding
            origin = oldData || hasNetFiles(server) ? copy : SaveOrigin.MIXED;
        }
        else if (oldData)
        {
            doubt = LegacyNetImport.findImportDoubt(server);
            origin = doubt == null ? SaveOrigin.IMPORTED : SaveOrigin.MIXED;
        }
        if (origin == SaveOrigin.CURRENT)
        {
            return;
        }
        // Do not import again: that would bring back resources players have taken since
        initialized = true;
        incomplete = true;
        // Only ensureInitialized may save this. If it stops the start, the next one must not find a registry that lacks numbers
        setDirty(false);
        BeyondDimensions.LOGGER.warn("The dimensional network registry {} is missing or incomplete. Rebuilding it from the saved networks. This world holds data from Minecraft 1.21.1, and its networks are recognized as {}. If you have a backup of this file, stop the server and restore it before playing.", file, origin.getSerializedName());
        if (doubt != null)
        {
            BeyondDimensions.LOGGER.warn("Could not verify that the dimensional networks of this world were imported from Minecraft 1.21.1: {}. Items and machines bound before 26.4 are unbound, or they could connect to the network of another player.", doubt);
        }
        if (origin == SaveOrigin.IMPORTED)
        {
            for (int netId : LegacyNetImport.findLostImports(server))
            {
                // Keep it in the list, so its number is not reused, the log names it, and it works again once the file is restored
                observeExistingNet(netId, true);
                BeyondDimensions.LOGGER.error("Dimensional network #{} was already imported from Minecraft 1.21.1, but its file {} is missing. It is not imported again, because that would bring back resources players have taken since. Restore the file from a backup.", netId, netFile(server, netId));
            }
            if (!hasNetFiles(server))
            {
                BeyondDimensions.LOGGER.error("No dimensional network of this world is left. To import all of them from Minecraft 1.21.1 again, with their contents at the time of the upgrade, stop the server, delete the folder {} and start the world again.", dataPath(server));
            }
        }
    }

    private static boolean hasNetFiles(MinecraftServer server)
    {
        Path dataPath = dataPath(server);
        if (!Files.isDirectory(dataPath))
        {
            return false;
        }
        try (var paths = Files.list(dataPath))
        {
            return paths.anyMatch(path -> LEGACY_NET_FILE_PATTERN.matcher(path.getFileName().toString()).matches());
        }
        catch (IOException exception)
        {
            throw new IllegalStateException("Failed to list the saved dimensional networks", exception);
        }
    }

    // Write origin to disk before import so the next start can recognize imported networks after an interruption
    private void saveImportStart(MinecraftServer server)
    {
        server.getDataStorage().saveAndJoin();
        Path file = dataPath(server).resolve(DATA_NAME + ".dat");
        try
        {
            if (fromTag(NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("data")).origin == origin)
            {
                return;
            }
        }
        catch (IOException exception)
        {
            BeyondDimensions.LOGGER.error("Could not read {}", file, exception);
        }
        throw new IllegalStateException("Could not save " + file + " before importing the dimensional networks from Minecraft 1.21.1. Check the free space and the permissions of this folder, then start the world again");
    }

    /**
     * Forget this world's origin on shutdown; a later server in the same process is unrelated.
     *
     * @param event server stopped event
     */
    @SubscribeEvent
    private static void onServerStopped(ServerStoppedEvent event)
    {
        SaveOrigin.setWorld(SaveOrigin.CURRENT);
    }

    /**
     * Initialize the network registry after server startup.
     * <p>
     * Old saves migrate the network registry here once so later logic does not depend on range scanning.
     *
     * @param event server started event
     */
    @SubscribeEvent
    private static void onServerStarted(ServerStartedEvent event)
    {
        NetRegistryIndex.get(event.getServer()).ensureInitialized(event.getServer());
    }

    /**
     * Record an existing network ID.
     * <p>
     * Advance the candidate ID if needed to avoid collisions with historical network IDs.
     *
     * @param netId existing network ID
     * @param activeNetwork true to treat the network as currently valid
     * @return {@code true} if registry state changed
     */
    private boolean observeExistingNet(int netId, boolean activeNetwork)
    {
        if (netId < 0)
        {
            return false;
        }

        boolean changed = false;
        if (activeNetwork)
        {
            changed = activeNetIds.add(netId);
        }
        if (nextNetId <= netId)
        {
            nextNetId = netId + 1;
            changed = true;
        }
        return changed;
    }

    /**
     * Mark a network as currently valid.
     * <p>
     * If the registered network equals the current candidate ID, advance the candidate to the next value.
     *
     * @param netId network ID
     * @return {@code true} if registry state changed
     */
    private boolean registerNet(int netId)
    {
        if (netId < 0)
        {
            return false;
        }

        boolean changed = activeNetIds.add(netId);
        if (netId == nextNetId)
        {
            nextNetId++;
            changed = true;
        }
        return changed;
    }

    private int allocateNetId()
    {
        return nextNetId;
    }
}
