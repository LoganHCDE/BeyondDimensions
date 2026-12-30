package com.wintercogs.beyonddimensions.api.dimensionnet;

import com.google.common.collect.Lists;
import com.wintercogs.beyonddimensions.BeyondDimensions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.FileUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.ApiStatus;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Saves changed networks about as soon as Minecraft saves changed chunks. Waiting for the autosave every five minutes would let a crash
 * set the networks back behind the chests and players around them, which loses or duplicates whatever moved in between.
 * <p>
 * The server thread encodes the data and a background thread writes it. All files of this mod take this way, also during the autosave.
 */
@ApiStatus.Internal
public final class NetSaves
{
    // Minecraft also saves a chunk at once after a quiet time and then at most every ten seconds
    private static final long PAUSE = TimeUnit.SECONDS.toNanos(10);
    // Wait this many times as long as encoding the networks kept the server thread busy, but never longer than the longest pause
    private static final long COST_FACTOR = 200;
    private static final long LONGEST_PAUSE = TimeUnit.SECONDS.toNanos(30);
    // Player files have their own share of the time, so that many players do not delay the networks
    private static final long PLAYER_COST_FACTOR = 100;

    private static volatile boolean changed;
    private static long lastSave = System.nanoTime() - PAUSE;
    private static long lastCost;
    private static final Set<UUID> NET_USERS = new HashSet<>();
    private static final Set<UUID> WAITING_PLAYERS = new LinkedHashSet<>();
    private static long nextPlayerSave = System.nanoTime();
    // Spreads the waiting players over the shortest pause between two saves of the networks
    private static long longestPlayerPause = PAUSE;
    private static long nextMovedPlayerSave = System.nanoTime();
    // Whether networks were saved after the last save of all players
    private static boolean aheadOfPlayers;
    /**
     * Merged, deleted or receiving networks whose last write did not work out. The indexes must not get ahead of them
     */
    private static final Map<SavedData, Path> UNSAVED_MERGES = new ConcurrentHashMap<>();
    // Files with a problem and when the log last named them. A full disk would otherwise fill the log with the same message every ten seconds.
    private static final Map<Path, Long> LOGGED_PROBLEMS = new ConcurrentHashMap<>();
    private static final long LOG_PAUSE = TimeUnit.MINUTES.toNanos(5);

    private NetSaves()
    {
    }

    /**
     * The saved data storage of the server
     */
    public interface Storage
    {
        boolean beyonddimensions$isWriting();

        /**
         * Encode all changed data of this mod and write it in the background after all earlier writes
         *
         * @return whether there was anything to save
         */
        boolean beyonddimensions$saveChanged();

        /**
         * Write this data before returning, even after save-off. Only for data without a file, because an earlier write of the same file
         * could still be running
         */
        <T extends SavedData> void beyonddimensions$writeNew(SavedDataType<T> type, T data);
    }

    static void markChanged()
    {
        if (!changed)
            changed = true;
    }

    static void tick(MinecraftServer server)
    {
        if (changed && System.nanoTime() - lastSave >= Math.max(PAUSE, pauseForCost()))
            save(server);
        if (!server.isRunning() || !server.isAutoSave())
            return;
        long now = System.nanoTime();
        boolean directDue = !WAITING_PLAYERS.isEmpty() && now - nextPlayerSave >= 0L;
        boolean indirectDue = aheadOfPlayers && now - nextMovedPlayerSave >= 0L;
        // A busy server can have a direct transfer waiting every tick. Give chest users a turn once a second.
        if (directDue && indirectDue && server.getTickCount() % 20 == 0)
        {
            if (saveNextMovedPlayer(server))
                return;
            indirectDue = false;
        }
        if (directDue && saveNextPlayer(server))
            return;
        if (indirectDue)
            saveNextMovedPlayer(server);
    }

    private static long pauseForCost()
    {
        return Math.min(LONGEST_PAUSE, lastCost * COST_FACTOR);
    }

    /**
     * Minecraft is about to save this player, so save the networks first unless that would take too much time
     */
    public static void onLogout(ServerPlayer player)
    {
        if (changed && System.nanoTime() - lastSave >= pauseForCost())
            save(player.level().getServer());
        NET_USERS.remove(player.getUUID());
        WAITING_PLAYERS.remove(player.getUUID());
        PlayerMoves.onLogout(player);
    }

    static void onAllPlayersSaved()
    {
        aheadOfPlayers = false;
    }

    /**
     * Save this player with the networks, because something moved between the two. What was taken would otherwise be in neither file until
     * the next autosave, and what was stored in both.
     */
    public static void onNetUsed(Player player)
    {
        if (player instanceof ServerPlayer)
            NET_USERS.add(player.getUUID());
    }

    static void reset()
    {
        changed = false;
        lastSave = System.nanoTime() - PAUSE;
        lastCost = 0L;
        NET_USERS.clear();
        WAITING_PLAYERS.clear();
        nextPlayerSave = System.nanoTime();
        nextMovedPlayerSave = System.nanoTime();
        aheadOfPlayers = false;
        PlayerMoves.clear();
        UNSAVED_MERGES.clear();
        LOGGED_PROBLEMS.clear();
    }

    private static void save(MinecraftServer server)
    {
        Storage storage = (Storage) server.getDataStorage();
        // After save-off someone may be copying the world. A stopping server saves everything itself.
        if (!server.isRunning() || !server.isAutoSave() || storage.beyonddimensions$isWriting())
            return;
        long start = System.nanoTime();
        changed = false;
        if (!storage.beyonddimensions$saveChanged())
            return;
        lastSave = System.nanoTime();
        lastCost = lastSave - start;
        aheadOfPlayers = true;
        if (WAITING_PLAYERS.isEmpty() && lastSave - nextPlayerSave > 0L)
            nextPlayerSave = lastSave;
        for (ServerPlayer player : server.getPlayerList().getPlayers())
        {
            if (NET_USERS.contains(player.getUUID()))
                WAITING_PLAYERS.add(player.getUUID());
        }
        NET_USERS.clear();
        longestPlayerPause = PAUSE / Math.max(1, WAITING_PLAYERS.size());
    }

    // Writing a player file takes milliseconds, so save one per tick at most. At 20 ticks per second 200 players are done after ten seconds.
    // With more players or slower ticks it takes longer.
    private static boolean saveNextPlayer(MinecraftServer server)
    {
        long start = System.nanoTime();
        for (Iterator<UUID> players = WAITING_PLAYERS.iterator(); players.hasNext(); )
        {
            ServerPlayer player = server.getPlayerList().getPlayer(players.next());
            if (player != null && PlayerMoves.hasUnsavedItems(player))
                continue;
            players.remove();
            if (player != null)
                savePlayer(server, player);
            // Counted from when it was due, not from now. Otherwise every player would wait for up to one more tick.
            nextPlayerSave += Math.min(longestPlayerPause, (System.nanoTime() - start) * PLAYER_COST_FACTOR);
            return true;
        }
        nextPlayerSave = start;
        return false;
    }

    // Less urgent than the others. They never take more than their share of the time, even if some of them wait longer.
    private static boolean saveNextMovedPlayer(MinecraftServer server)
    {
        long start = System.nanoTime();
        ServerPlayer player = PlayerMoves.next(server);
        if (player == null)
            return false;
        savePlayer(server, player);
        long end = System.nanoTime();
        nextMovedPlayerSave = end + (end - start) * PLAYER_COST_FACTOR;
        return true;
    }

    private static void savePlayer(MinecraftServer server, ServerPlayer player)
    {
        PlayerMoves.onPlayerSaved(player);
        if (player.connection != null)
            server.getPlayerList().getPlayerIo().save(player);
    }

    /**
     * Whether to log a problem with this file now. Always while the server stops, because no other save follows
     */
    public static boolean shouldLogProblem(Path file)
    {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        long now = System.nanoTime();
        Long last = LOGGED_PROBLEMS.get(file);
        if (last != null && now - last < LOG_PAUSE && server != null && server.isRunning())
            return false;
        LOGGED_PROBLEMS.put(file, now);
        return true;
    }

    /**
     * Write the files so that a crash between two of them loses nothing: first the networks, then the deleted ones, then the indexes
     */
    public static CompletableFuture<?> writeAll(List<Write> writes)
    {
        return writeTogether(writes, Stage.NETWORK)
                .thenRunAsync(() -> writeDeleted(writes), Util.ioPool())
                .thenCompose(ignored -> writeTogether(writes, Stage.INDEX));
    }

    private static CompletableFuture<?> writeTogether(List<Write> writes, Stage stage)
    {
        List<Write> together = writes.stream().filter(write -> write.stage == stage).toList();
        // An old world can bring hundreds of networks at once
        int filesPerThread = Math.max(1, Mth.positiveCeilDiv(together.size(), Util.maxAllowedExecutorThreads()));
        return CompletableFuture.allOf(Lists.partition(together, filesPerThread).stream()
                .map(files -> CompletableFuture.runAsync(() -> files.forEach(Write::run), Util.ioPool())).toArray(CompletableFuture[]::new));
    }

    // A network can be merged into one that is deleted before the next save, so each file may have to wait for another one
    private static void writeDeleted(List<Write> writes)
    {
        List<Write> waiting = new ArrayList<>(writes.stream().filter(write -> write.stage == Stage.DELETED_NETWORK).toList());
        while (waiting.removeIf(Write::runIfContentSaved))
        {
        }
        // Their old files still have the contents. Keep them until the file of the other network has them.
        waiting.forEach(Write::tryAgain);
    }

    private enum Stage
    {
        NETWORK, DELETED_NETWORK, INDEX
    }

    /**
     * One encoded file. Create it on the server thread right after encoding
     */
    public static final class Write
    {
        private final SavedData data;
        private final CompoundTag tag;
        private final Path file;
        private final Stage stage;
        private final Set<Integer> absorbed;

        public Write(SavedData data, CompoundTag tag, Path file)
        {
            this.data = data;
            this.tag = tag;
            this.file = file;
            this.stage = !(data instanceof DimensionsNet net) ? Stage.INDEX : net.deleted ? Stage.DELETED_NETWORK : Stage.NETWORK;
            this.absorbed = data instanceof DimensionsNet net ? net.absorbedNets() : Set.of();
        }

        private boolean runIfContentSaved()
        {
            if (!((DimensionsNet) data).isContentSaved())
                return false;
            run();
            return true;
        }

        public void run()
        {
            // The merge would otherwise be over in the indexes, and the members would lose a network that still exists
            if (stage == Stage.INDEX && !UNSAVED_MERGES.isEmpty())
            {
                if (shouldLogProblem(file))
                    BeyondDimensions.LOGGER.warn("Not saving {} until merged networks are saved. Waiting for {}", file, UNSAVED_MERGES.values());
                tryAgain();
                return;
            }
            try
            {
                FileUtil.createDirectoriesSafe(file.getParent());
                IOUtilities.writeNbtCompressed(tag, file);
                LOGGED_PROBLEMS.remove(file);
            }
            catch (IOException | RuntimeException exception)
            {
                if (shouldLogProblem(file))
                    BeyondDimensions.LOGGER.error("Could not save data to {}. Trying again with every save", file, exception);
                tryAgain();
                return;
            }
            UNSAVED_MERGES.remove(data);
            if (data instanceof DimensionsNet net)
                net.onSaved(absorbed);
            if (stage == Stage.DELETED_NETWORK)
                onServerThread(((DimensionsNet) data)::onDeletionSaved);
        }

        // The data already counts as saved
        private void tryAgain()
        {
            if (stage == Stage.DELETED_NETWORK || !absorbed.isEmpty())
                UNSAVED_MERGES.put(data, file);
            onServerThread(data::setDirty);
        }

        private static void onServerThread(Runnable task)
        {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server != null && !server.isStopped())
                server.execute(task);
        }
    }
}
