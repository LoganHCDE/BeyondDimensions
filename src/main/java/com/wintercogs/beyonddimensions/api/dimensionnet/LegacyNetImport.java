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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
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
        if (Files.isRegularFile(data.resolve(REGISTRY_FILE)))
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
        byte[] file = Files.isRegularFile(registryFile) ? bytes(registryFile) : null;
        try (var paths = Files.list(data))
        {
            int next = paths.map(path -> NET_FILE.matcher(path.getFileName().toString())).filter(Matcher::matches)
                    .mapToInt(matcher -> Integer.parseInt(matcher.group(1)) + 1).max().orElse(0);
            if (file == null)
                return next;
            CompoundTag registry = parse(file).getCompound("data").orElseThrow();
            for (Tag active : registry.getListOrEmpty("ActiveNetIds"))
                next = Math.max(next, active.asInt().orElseThrow() + 1);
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
            LOGGER.error("The saved dimensional network #{} can't be read, it is imported again from Minecraft 1.21.1", id, e);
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
                    boolean active = DimensionsNet.restore(server, id, convertNet(id, parse(file)));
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
            LOGGER.info("Imported {} dimensional networks from Minecraft 1.21.1, the old files are left as they are", restored.size());
    }

    private static void importPrimaryNets(MinecraftServer server, Path path)
    {
        if (!Files.isRegularFile(path))
            return;
        byte[] file = bytes(path);
        try
        {
            PlayerNetIndex index = PlayerNetIndex.get(server);
            for (Tag element : parse(file).getCompoundOrEmpty("data").getListOrEmpty("PrimaryNetEntries"))
            {
                CompoundTag entry = element.asCompound().orElseGet(CompoundTag::new);
                uuid(entry, "PlayerId").ifPresent(player ->
                        index.importPrimary(player, entry.getIntOr("PrimaryNetId", PlayerNetIndex.NO_PRIMARY_NET)));
            }
        }
        catch (IOException | RuntimeException e)
        {
            // If there is no primary network record, return the player to their network with the lowest ID
            LOGGER.error("Could not import the primary networks of players from {}", path, e);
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
