package com.wintercogs.beyonddimensions.api.dimensionnet;

import com.wintercogs.beyonddimensions.util.LegacyItemData;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.IntConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.wintercogs.beyonddimensions.BeyondDimensions.LOGGER;

/**
 * Import dimensional networks and player primary networks from a 1.21.1 save.
 * <p>
 * 1.21.1 networks reside in BDNet_&lt;id&gt;.dat under data; 26.x changed the location and keys. Blocks, machines and items keep their original ids and fields,
 * so they work if the networks retain their original ids. Old files are read only, not modified or deleted.
 */
final class LegacyNetImport
{
    private static final Pattern NET_FILE = Pattern.compile("BDNet_(\\d{1,9})\\.dat");
    private static final Pattern SAVED_NET_FILE = Pattern.compile("bd_net_(\\d{1,9})\\.dat");
    private static final String PLAYER_INDEX_FILE = "BDPlayerNetIndex.dat";
    private static final String REGISTRY_FILE = "BDNetRegistryIndex.dat";

    private LegacyNetImport()
    {
    }

    private static Path dataPath(MinecraftServer server)
    {
        return server.getWorldPath(LevelResource.ROOT).resolve("data");
    }

    /**
     * Whether the world has 1.21.1 network data
     */
    static boolean hasOldData(MinecraftServer server)
    {
        Path data = dataPath(server);
        if (Files.isRegularFile(data.resolve(REGISTRY_FILE)) || Files.isRegularFile(data.resolve(PLAYER_INDEX_FILE)))
            return true;
        if (!Files.isDirectory(data))
            return false;
        try (var paths = Files.list(data))
        {
            return paths.anyMatch(path -> NET_FILE.matcher(path.getFileName().toString()).matches());
        }
        catch (IOException e)
        {
            throw new IllegalStateException("Failed to list the saved dimensional networks", e);
        }
    }

    /**
     * Next network ID in the old world. Machines and items may remember networks without files, so no lower ID can be assigned to a new network
     */
    static int nextNetId(MinecraftServer server)
    {
        Path data = dataPath(server);
        Path registryFile = data.resolve(REGISTRY_FILE);
        try (var paths = Files.list(data))
        {
            int next = paths.map(path -> NET_FILE.matcher(path.getFileName().toString())).filter(Matcher::matches)
                    .mapToInt(matcher -> Integer.parseInt(matcher.group(1)) + 1).max().orElse(0);
            // Before 0.7.9 the numbered files were the only record of allocated networks.
            if (next > 0 && Files.notExists(registryFile) && Files.notExists(data.resolve(PLAYER_INDEX_FILE)))
            {
                LOGGER.warn("No network or player index in {}. Assuming a save from before Beyond Dimensions 0.7.9 and using {} as the next network number."
                        + " If this is a partial backup, restore the complete world before playing to avoid reusing missing network numbers.", data, next);
                return next;
            }
            // A partial backup can lack both the registry and the highest numbered network.
            CompoundTag registry = parse(bytes(registryFile)).getCompound("data").orElseThrow();
            for (Tag active : registry.getList("ActiveNetIds").orElseThrow())
            {
                int id = active.asInt().orElseThrow();
                next = Math.max(next, Math.addExact(id, 1));
                Path expected = data.resolve("BDNet_" + id + ".dat");
                if (Files.notExists(expected) && Files.notExists(NetRegistryIndex.netFile(server, id)))
                    LOGGER.error("Missing active dimensional network #{} at {}. Its number stays reserved. Restore this file on a backup made before the upgrade and start that copy again.", id, expected);
            }
            return Math.max(next, registry.getInt("NextNetId").orElseThrow());
        }
        catch (IOException | RuntimeException e)
        {
            throw new IllegalStateException("Could not read the network numbers used on Minecraft 1.21.1 from " + registryFile
                    + ". Restore this file from a backup. Without it, a new network could get the number of a lost one", e);
        }
    }

    /**
     * Whether the 26.x network file exists and is readable
     *
     * @throws IllegalStateException the file is readable but belongs to another network; its origin is unknown, so it cannot be overwritten or treated as imported
     */
    private static boolean isSaved(MinecraftServer server, int id)
    {
        Path path = NetRegistryIndex.netFile(server, id);
        if (!Files.isRegularFile(path))
            return false;
        byte[] file = bytes(path);
        CompoundTag net;
        try
        {
            net = parse(file).getCompoundOrEmpty("data");
        }
        catch (IOException | RuntimeException e)
        {
            LOGGER.error("Cannot read dimensional network #{} in {}. Retrying the interrupted import from BDNet_{}.dat. Check the original backup if this fails.", id, path, id, e);
            return false;
        }
        if (!DimensionsNet.isSaveOf(id, net))
            throw new IllegalStateException(path + " does not contain dimensional network #" + id + ". Move this file out of the world folder, then start the world again to import the network from Minecraft 1.21.1");
        return true;
    }

    /**
     * Import old networks without 26.x files; they are written to disk before this returns
     *
     * @param imported receives IDs of successfully imported, undeleted networks
     * @param reserved receives IDs of deleted or unreadable networks
     * @throws IllegalStateException an old file is inaccessible because it is in use or due to a disk error, or an imported network cannot be written. Stop the server:
     *                               items taken by players are saved in their inventories, and the old file would be imported again on the next start
     */
    static void run(MinecraftServer server, IntConsumer imported, IntConsumer reserved)
    {
        Path data = dataPath(server);
        List<Integer> restored = new ArrayList<>();
        try (var paths = Files.list(data))
        {
            for (Path path : (Iterable<Path>) paths.sorted()::iterator)
            {
                Matcher matcher = NET_FILE.matcher(path.getFileName().toString());
                if (!matcher.matches())
                    continue;

                int id = Integer.parseInt(matcher.group(1));
                if (isSaved(server, id))
                    continue;
                byte[] file = bytes(path);
                try
                {
                    CompoundTag net = convertNet(id, parse(file));
                    CompoundTag storage = net.getCompoundOrEmpty("unified_storage");
                    int count = storage.getListOrEmpty(storage.contains("stacks") ? "stacks" : "Stacks").size();
                    LOGGER.info("Importing dimensional network #{} from {} with {} entries", id, path, count);
                    LegacyItemData.updateStorage(storage, done -> LOGGER.info("Importing dimensional network #{} from {}: {} of {} entries converted", id, path, done, count));
                    boolean active = DimensionsNet.restore(server, id, net);
                    (active ? imported : reserved).accept(id);
                    restored.add(id);
                }
                catch (IOException | RuntimeException e)
                {
                    LOGGER.error("Could not import dimensional network #{} from {}, the file is left as it is. To try again, fix it on a backup of the world made before the upgrade", id, path, e);
                    reserved.accept(id);
                }
            }
            importPrimaryNets(server, data.resolve(PLAYER_INDEX_FILE));
        }
        catch (IOException e)
        {
            throw new IllegalStateException("Failed to list the saved dimensional networks", e);
        }

        // Save files are written separately in no fixed order; confirm all networks are written before recording that import is complete
        server.getDataStorage().saveAndJoin();
        List<Integer> missing = restored.stream().filter(id -> !isSaved(server, id)).toList();
        if (!missing.isEmpty())
            throw new IllegalStateException("Could not save the imported dimensional networks " + missing + " to " + NetRegistryIndex.dataPath(server)
                    + ". Check the free space and the permissions of this folder, then start the world again. The old files are left as they are");
        if (!restored.isEmpty())
            LOGGER.info("Finished saving {} imported dimensional networks from Minecraft 1.21.1. The old files are unchanged.", restored.size());
    }

    /**
     * Look for a reason to doubt that the saved networks come from an import of the old ones. An import saves every old network, deleted ones included,
     * under its number and with its owner, and new networks get higher numbers. A network that cannot be compared proves nothing: its number may belong to another player.
     *
     * @return the first reason, or {@code null} if all networks match
     * @throws IllegalStateException a file is inaccessible because it is in use or due to a disk error, so the next start may find it readable
     */
    static @Nullable String findImportDoubt(MinecraftServer server)
    {
        Path data = dataPath(server);
        TreeSet<Integer> ids = netIds(data, NET_FILE);
        int next = ids.isEmpty() ? 0 : ids.last() + 1;
        Path registryFile = data.resolve(REGISTRY_FILE);
        if (Files.exists(registryFile))
        {
            byte[] file = bytes(registryFile);
            try
            {
                CompoundTag registry = parse(file).getCompound("data").orElseThrow();
                for (Tag active : registry.getList("ActiveNetIds").orElseThrow())
                    ids.add(active.asInt().orElseThrow());
                next = Math.max(next, registry.getInt("NextNetId").orElseThrow());
            }
            catch (IOException | RuntimeException e)
            {
                return "cannot read " + registryFile;
            }
        }
        // Before 0.7.9 the numbered files were the only record of allocated networks
        else if (Files.exists(data.resolve(PLAYER_INDEX_FILE)))
        {
            return registryFile + " is missing";
        }
        ids.addAll(netIds(NetRegistryIndex.dataPath(server), SAVED_NET_FILE).headSet(next));

        boolean compared = false;
        for (int id : ids)
        {
            Path path = NetRegistryIndex.netFile(server, id);
            CompoundTag net = readNet(path);
            if (net == null)
                return path + " is missing or unreadable";
            // Nothing can connect to a deleted network
            if (net.getBooleanOr("deleted", false))
                continue;
            Path oldPath = data.resolve("BDNet_" + id + ".dat");
            CompoundTag old = readNet(oldPath);
            if (old == null)
                return oldPath + " is missing or unreadable";
            Optional<UUID> owner = uuid(old, "Owner");
            if (old.getBooleanOr("Deleted", false) || old.getIntOr("Id", -1) != id || net.getIntOr("id", -1) != id
                    || owner.isEmpty() || !owner.get().toString().equals(net.getStringOr("owner", "")))
                return "network #" + id + " differs from the one in " + oldPath;
            compared = true;
        }
        return compared ? null : "no network is left to compare";
    }

    /**
     * Networks that an import saved, but whose 26.x file is gone
     */
    static List<Integer> findLostImports(MinecraftServer server)
    {
        Path data = dataPath(server);
        List<Integer> lost = new ArrayList<>();
        for (int id : netIds(data, NET_FILE))
        {
            if (Files.exists(NetRegistryIndex.netFile(server, id)))
                continue;
            CompoundTag old = readNet(data.resolve("BDNet_" + id + ".dat"));
            if (old != null && !old.getBooleanOr("Deleted", false) && old.getIntOr("Id", -1) == id)
                lost.add(id);
        }
        return lost;
    }

    private static TreeSet<Integer> netIds(Path folder, Pattern name)
    {
        TreeSet<Integer> ids = new TreeSet<>();
        if (!Files.isDirectory(folder))
            return ids;
        try (var paths = Files.list(folder))
        {
            paths.map(path -> name.matcher(path.getFileName().toString())).filter(Matcher::matches).forEach(matcher -> ids.add(Integer.parseInt(matcher.group(1))));
        }
        catch (IOException e)
        {
            throw new IllegalStateException("Failed to list the saved dimensional networks", e);
        }
        return ids;
    }

    /**
     * Data of a network file, or null if the file is missing or damaged
     */
    private static @Nullable CompoundTag readNet(Path path)
    {
        if (!Files.exists(path))
            return null;
        byte[] file = bytes(path);
        try
        {
            return parse(file).getCompound("data").orElse(null);
        }
        catch (IOException | RuntimeException e)
        {
            return null;
        }
    }

    private static void importPrimaryNets(MinecraftServer server, Path path)
    {
        if (!Files.isRegularFile(path))
        {
            LOGGER.warn("Missing primary network list {}. Players will use their lowest numbered network. Restore the file on a backup made before the upgrade to retry.", path);
            return;
        }
        byte[] file = bytes(path);
        try
        {
            PlayerNetIndex index = PlayerNetIndex.get(server);
            for (Tag element : parse(file).getCompound("data").orElseThrow().getList("PrimaryNetEntries").orElseThrow())
            {
                CompoundTag entry = element.asCompound().orElseThrow();
                index.importPrimary(uuid(entry, "PlayerId").orElseThrow(), entry.getInt("PrimaryNetId").orElseThrow());
            }
        }
        catch (IOException | RuntimeException e)
        {
            // If there is no primary network record, return the player to their network with the lowest ID
            LOGGER.error("Could not import the primary networks of players from {}. Players without a saved choice will use their lowest numbered network. Restore this file on a backup made before the upgrade to retry.", path, e);
        }
    }

    // Handle unreadable files separately from corrupt contents: the former is often temporary, and skipping would lose the chance to import
    private static byte[] bytes(Path path)
    {
        try
        {
            return Files.readAllBytes(path);
        }
        catch (IOException e)
        {
            throw new IllegalStateException("Could not read " + path + ". Check that no other program uses it and that the disk works, then start the world again", e);
        }
    }

    private static CompoundTag parse(byte[] file) throws IOException
    {
        return NbtIo.readCompressed(new ByteArrayInputStream(file), NbtAccounter.unlimitedHeap());
    }

    private static CompoundTag convertNet(int id, CompoundTag file)
    {
        CompoundTag net = file.getCompound("data").orElseThrow(() -> new IllegalStateException("The file has no data"));
        // Membership uses the ID inside the network; a mismatch with the filename would send players to a different network
        if (!net.getBooleanOr("Deleted", false) && net.getIntOr("Id", -1) != id)
            throw new IllegalStateException("The file belongs to network #" + net.getIntOr("Id", -1));

        CompoundTag storage = net.getCompoundOrEmpty("UnifiedStorage");
        rename(storage, "slotCapacity", "slot_capacity");
        rename(storage, "slotMaxSize", "slot_max_size");
        LegacyItemData.markVersion(storage, NbtUtils.getDataVersion(file, LegacyItemData.VERSION_1_21_1));

        uuid(net, "Owner").ifPresent(owner -> net.putString("owner", owner.toString()));
        rename(net, "UnifiedStorage", "unified_storage");
        rename(net, "Managers", "managers");
        rename(net, "Players", "players");
        rename(net, "Deleted", "deleted");
        rename(net, "Id", "id");
        return net;
    }

    private static void rename(CompoundTag tag, String from, String to)
    {
        Tag value = tag.get(from);
        if (value == null)
            return;
        tag.remove(from);
        tag.put(to, value);
    }

    private static Optional<UUID> uuid(CompoundTag tag, String key)
    {
        return tag.getIntArray(key).filter(array -> array.length == 4).map(UUIDUtil::uuidFromIntArray);
    }
}
