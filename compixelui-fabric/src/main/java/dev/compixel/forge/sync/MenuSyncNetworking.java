package dev.compixel.forge.sync;

import dev.compixel.sync.session.CodecScope;
import dev.compixel.sync.session.ServerSyncSessions;
import dev.compixel.sync.session.SyncLog;
import dev.compixel.sync.session.SyncMessage;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Registers menu synchronization's payloads and drives the server's sessions from loader events. */
public final class MenuSyncNetworking {
    private static final ServerSyncSessions<ServerPlayer> SESSIONS = new ServerSyncSessions<>(new ServerHost());

    /** Registers the payloads on both sides and the server's receivers; Fabric runs those on the server thread. */
    public static void register() {
        var toServer = PayloadTypeRegistry.serverboundPlay();
        toServer.register(SyncPayloads.Control.TYPE, SyncPayloads.Control.CODEC);
        toServer.register(SyncPayloads.ActionRequest.TYPE, SyncPayloads.ActionRequest.CODEC);
        toServer.register(SyncPayloads.ActionFragment.TYPE, SyncPayloads.ActionFragment.CODEC);
        var toClient = PayloadTypeRegistry.clientboundPlay();
        toClient.register(SyncPayloads.Bootstrap.TYPE, SyncPayloads.Bootstrap.CODEC);
        toClient.register(SyncPayloads.Data.TYPE, SyncPayloads.Data.CODEC);
        toClient.register(SyncPayloads.ActionReply.TYPE, SyncPayloads.ActionReply.CODEC);
        toClient.register(SyncPayloads.ActionProgress.TYPE, SyncPayloads.ActionProgress.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(
                SyncPayloads.Control.TYPE, (payload, context) -> SESSIONS.receive(context.player(), payload.message()));
        ServerPlayNetworking.registerGlobalReceiver(
                SyncPayloads.ActionRequest.TYPE,
                (payload, context) -> SESSIONS.receive(context.player(), payload.message()));
        ServerPlayNetworking.registerGlobalReceiver(
                SyncPayloads.ActionFragment.TYPE,
                (payload, context) -> SESSIONS.receive(context.player(), payload.message()));
    }

    /** Starts the session of a synchronized menu; its state follows right behind the menu's opening. */
    public static void opened(ServerPlayer player, AbstractContainerMenu menu) {
        if (menu instanceof SyncedMenu synced) SESSIONS.opened(player, menu, synced.menuSync());
    }

    public static void tick(MinecraftServer server) {
        SESSIONS.tick(server);
    }

    public static void stopped(MinecraftServer server) {
        SESSIONS.stopped(server);
    }

    private static final class ServerHost implements ServerSyncSessions.Host<ServerPlayer> {
        @Override
        public UUID id(ServerPlayer player) {
            return player.getUUID();
        }

        @Override
        public Object server(ServerPlayer player) {
            return player.level().getServer();
        }

        @Override
        public long tick(ServerPlayer player) {
            return player.level().getServer().getTickCount();
        }

        @Override
        public boolean current(ServerPlayer player) {
            return player.level().getServer().getPlayerList().getPlayer(player.getUUID()) == player;
        }

        @Override
        public boolean channelsAvailable(ServerPlayer player) {
            return ServerPlayNetworking.canSend(player, SyncPayloads.Bootstrap.TYPE)
                    && ServerPlayNetworking.canSend(player, SyncPayloads.Data.TYPE);
        }

        @Override
        public Object openMenu(ServerPlayer player) {
            return player.containerMenu;
        }

        @Override
        public boolean mayAct(ServerPlayer player) {
            return player.isAlive() && !player.isSpectator() && player.containerMenu.stillValid(player);
        }

        @Override
        public CodecScope codecs(ServerPlayer player) {
            return SyncRegistries.scope(player.registryAccess());
        }

        @Override
        public void send(ServerPlayer player, SyncMessage message) {
            ServerPlayNetworking.send(player, SyncPayloads.of(message));
        }

        @Override
        public SyncLog log() {
            return MenuSync.LOG;
        }
    }

    private MenuSyncNetworking() {}
}
