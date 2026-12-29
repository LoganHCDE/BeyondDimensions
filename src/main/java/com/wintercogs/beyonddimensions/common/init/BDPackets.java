package com.wintercogs.beyonddimensions.common.init;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.network.packet.c2s.ConfigCardPacket;
import com.wintercogs.beyonddimensions.network.packet.c2s.OpenMagnetGuiPacket;
import com.wintercogs.beyonddimensions.network.packet.c2s.OpenNetGuiPacket;
import com.wintercogs.beyonddimensions.network.packet.c2s.OpenPrimaryNetSwitcherPacket;
import com.wintercogs.beyonddimensions.network.packet.c2s.PickBlockFromNetPacket;
import com.wintercogs.beyonddimensions.network.packet.c2s.PrimaryNetSwitchActionPacket;
import com.wintercogs.beyonddimensions.network.packet.c2s.PutHandItemToNetPacket;
import com.wintercogs.beyonddimensions.network.packet.c2s.RenameNetPacket;
import com.wintercogs.beyonddimensions.network.packet.c2s.ToggleMagnetPacket;
import com.wintercogs.beyonddimensions.platform.PayloadContext;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.function.BiConsumer;

public final class BDPackets
{
    public record Protocol() implements CustomPacketPayload
    {
        public static final Type<Protocol> TYPE = new Type<>(BeyondDimensions.makeId("protocol_v2"));

        @Override
        public Type<Protocol> type()
        {
            return TYPE;
        }
    }

    public static String version()
    {
        return FabricLoader.getInstance().getModContainer(BDConstants.MODID).orElseThrow().getMetadata().getVersion().getFriendlyString();
    }

    private BDPackets()
    {
    }

    public static void register()
    {
        // Proxies can answer login queries themselves. Check the client's channels during configuration.
        PayloadTypeRegistry.clientboundConfiguration().register(Protocol.TYPE, StreamCodec.unit(new Protocol()));
        ServerConfigurationConnectionEvents.CONFIGURE.register((handler, server) -> {
            if (!ServerConfigurationNetworking.canSend(handler, Protocol.TYPE))
                handler.disconnect(Component.translatableWithFallback("msg.beyonddimensions.update_client",
                        "This server requires Beyond Dimensions %s. Install the same version on your client.", version()));
        });

        toServer(OpenNetGuiPacket.TYPE, OpenNetGuiPacket.STREAM_CODEC, OpenNetGuiPacket::handle);
        toServer(PickBlockFromNetPacket.TYPE, PickBlockFromNetPacket.STREAM_CODEC, PickBlockFromNetPacket::handle);
        toServer(PutHandItemToNetPacket.TYPE, PutHandItemToNetPacket.STREAM_CODEC, PutHandItemToNetPacket::handle);
        toServer(ToggleMagnetPacket.TYPE, ToggleMagnetPacket.STREAM_CODEC, ToggleMagnetPacket::handle);
        toServer(OpenMagnetGuiPacket.TYPE, OpenMagnetGuiPacket.STREAM_CODEC, OpenMagnetGuiPacket::handle);
        toServer(OpenPrimaryNetSwitcherPacket.TYPE, OpenPrimaryNetSwitcherPacket.STREAM_CODEC, OpenPrimaryNetSwitcherPacket::handle);
        toServer(PrimaryNetSwitchActionPacket.TYPE, PrimaryNetSwitchActionPacket.STREAM_CODEC, PrimaryNetSwitchActionPacket::handle);
        toServer(RenameNetPacket.TYPE, RenameNetPacket.STREAM_CODEC, RenameNetPacket::handle);
        toServer(ConfigCardPacket.TYPE, ConfigCardPacket.STREAM_CODEC, ConfigCardPacket::handle);
    }

    private static <T extends CustomPacketPayload> void toServer(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
                                                                 BiConsumer<T, PayloadContext> handler)
    {
        PayloadTypeRegistry.serverboundPlay().register(type, codec);
        ServerPlayNetworking.registerGlobalReceiver(type, (packet, context) -> handler.accept(packet, new PayloadContext(context.player())));
    }
}
