package dev.compixel.forge.sync;

import dev.compixel.sync.session.CodecScope;
import dev.compixel.sync.session.ServerSyncSessions;
import dev.compixel.sync.session.SyncLog;
import dev.compixel.sync.session.SyncMessage;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.network.Channel;
import net.minecraftforge.network.ChannelBuilder;

/** Registers menu synchronization's payloads and drives the server's sessions from loader events. */
public final class MenuSyncNetworking {
    private static final ServerSyncSessions<ServerPlayer> SESSIONS = new ServerSyncSessions<>(new ServerHost());

    private static final Channel<CustomPacketPayload> CHANNEL = ChannelBuilder.named("compixel:menu_sync")
            .networkProtocolVersion(6)
            .optional()
            .payloadChannel()
            .play()
            .serverbound()
            .add(SyncPayloads.Control.TYPE, SyncPayloads.Control.CODEC, onServer((player, p) -> SESSIONS.receive(player, p.message())))
            .add(SyncPayloads.ActionRequest.TYPE, SyncPayloads.ActionRequest.CODEC, onServer((player, p) -> SESSIONS.receive(player, p.message())))
            .add(SyncPayloads.ActionFragment.TYPE, SyncPayloads.ActionFragment.CODEC, onServer((player, p) -> SESSIONS.receive(player, p.message())))
            .clientbound()
            .add(SyncPayloads.Bootstrap.TYPE, SyncPayloads.Bootstrap.CODEC, onClient(p -> ClientMenuSync.receive(p.message())))
            .add(SyncPayloads.Data.TYPE, SyncPayloads.Data.CODEC, onClient(p -> ClientMenuSync.receive(p.message())))
            .add(SyncPayloads.ActionReply.TYPE, SyncPayloads.ActionReply.CODEC, onClient(p -> ClientMenuSync.receive(p.message())))
            .add(SyncPayloads.ActionProgress.TYPE, SyncPayloads.ActionProgress.CODEC, onClient(p -> ClientMenuSync.receive(p.message())))
            .build();

    /** Loads this class, which registers the channel; Forge accepts new channels only while mods load. */
    public static void register() {}

    static boolean present(Connection connection) {
        return CHANNEL.isRemotePresent(connection);
    }

    static void sendToServer(SyncMessage message, Connection connection) {
        CHANNEL.send(SyncPayloads.of(message), connection);
    }

    // Forge calls handlers on the network thread; sessions belong to the game threads.
    private static <P extends CustomPacketPayload> BiConsumer<P, CustomPayloadEvent.Context> onServer(
            BiConsumer<ServerPlayer, P> receiver) {
        return (payload, context) -> {
            context.enqueueWork(() -> {
                var player = context.getSender();
                if (player != null) receiver.accept(player, payload);
            });
            context.setPacketHandled(true);
        };
    }

    private static <P extends CustomPacketPayload> BiConsumer<P, CustomPayloadEvent.Context> onClient(Consumer<P> receiver) {
        return (payload, context) -> {
            context.enqueueWork(() -> {
                if (FMLEnvironment.dist == Dist.CLIENT) receiver.accept(payload);
            });
            context.setPacketHandled(true);
        };
    }

    /** Starts the session of a synchronized menu; its state follows right behind the menu's opening. */
    public static void opened(PlayerContainerEvent.Open event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getContainer() instanceof SyncedMenu synced)
            SESSIONS.opened(player, event.getContainer(), synced.menuSync());
    }

    public static void tick(TickEvent.ServerTickEvent.Post event) {
        SESSIONS.tick(event.server());
    }

    public static void stopped(ServerStoppedEvent event) {
        SESSIONS.stopped(event.getServer());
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
            return present(player.connection.getConnection());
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
            CHANNEL.send(SyncPayloads.of(message), player.connection.getConnection());
        }

        @Override
        public SyncLog log() {
            return MenuSync.LOG;
        }
    }

    private MenuSyncNetworking() {}
}
