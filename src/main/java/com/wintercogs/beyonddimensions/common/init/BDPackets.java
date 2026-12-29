package com.wintercogs.beyonddimensions.common.init;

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
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.function.BiConsumer;

public final class BDPackets
{
    private BDPackets()
    {
    }

    public static void register()
    {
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
