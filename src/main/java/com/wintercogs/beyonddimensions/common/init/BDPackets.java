package com.wintercogs.beyonddimensions.common.init;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.network.packet.c2s.OpenNetGuiPacket;
import com.wintercogs.beyonddimensions.network.packet.c2s.PickBlockFromNetPacket;
import com.wintercogs.beyonddimensions.network.packet.c2s.PutHandItemToNetPacket;
import com.wintercogs.beyonddimensions.network.packet.c2s.ToggleMagnetPacket;
import com.wintercogs.beyonddimensions.network.packet.c2s.OpenMagnetGuiPacket;
import com.wintercogs.beyonddimensions.network.packet.c2s.OpenPrimaryNetSwitcherPacket;
import com.wintercogs.beyonddimensions.network.packet.c2s.PrimaryNetSwitchActionPacket;
import com.wintercogs.beyonddimensions.network.packet.c2s.RenameNetPacket;
import com.wintercogs.beyonddimensions.network.packet.c2s.ConfigCardPacket;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.Channel;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.payload.PayloadFlow;

import java.util.function.BiConsumer;

/**
 * Packets sent from client to server; screen actions use CompixelUI's own channel.
 */
public final class BDPackets
{
    // Set the current network version.
    private static final int VERSION = 1;

    private static final Channel<CustomPacketPayload> CHANNEL = create();

    private BDPackets()
    {
    }

    private static Channel<CustomPacketPayload> create()
    {
        PayloadFlow<RegistryFriendlyByteBuf, CustomPacketPayload> flow = ChannelBuilder.named(BeyondDimensions.makeId("main"))
                .networkProtocolVersion(VERSION)
                .payloadChannel()
                .play()
                .serverbound();
        add(flow, OpenNetGuiPacket.TYPE, OpenNetGuiPacket.STREAM_CODEC, OpenNetGuiPacket::handle);
        add(flow, PickBlockFromNetPacket.TYPE, PickBlockFromNetPacket.STREAM_CODEC, PickBlockFromNetPacket::handle);
        add(flow, PutHandItemToNetPacket.TYPE, PutHandItemToNetPacket.STREAM_CODEC, PutHandItemToNetPacket::handle);
        add(flow, ToggleMagnetPacket.TYPE, ToggleMagnetPacket.STREAM_CODEC, ToggleMagnetPacket::handle);
        add(flow, OpenMagnetGuiPacket.TYPE, OpenMagnetGuiPacket.STREAM_CODEC, OpenMagnetGuiPacket::handle);
        add(flow, OpenPrimaryNetSwitcherPacket.TYPE, OpenPrimaryNetSwitcherPacket.STREAM_CODEC, OpenPrimaryNetSwitcherPacket::handle);
        add(flow, PrimaryNetSwitchActionPacket.TYPE, PrimaryNetSwitchActionPacket.STREAM_CODEC, PrimaryNetSwitchActionPacket::handle);
        add(flow, RenameNetPacket.TYPE, RenameNetPacket.STREAM_CODEC, RenameNetPacket::handle);
        add(flow, ConfigCardPacket.TYPE, ConfigCardPacket.STREAM_CODEC, ConfigCardPacket::handle);
        return flow.build();
    }

    private static <T extends CustomPacketPayload> void add(PayloadFlow<RegistryFriendlyByteBuf, CustomPacketPayload> flow, CustomPacketPayload.Type<T> type,
                                                           StreamCodec<? super RegistryFriendlyByteBuf, T> codec, BiConsumer<T, CustomPayloadEvent.Context> handler)
    {
        flow.add(type, codec.cast(), (packet, context) -> {
            handler.accept(packet, context);
            context.setPacketHandled(true);
        });
    }

    /**
     * Called during mod construction; the channel must be established before connecting.
     */
    public static void register()
    {
    }

    public static void sendToServer(CustomPacketPayload packet)
    {
        CHANNEL.send(packet, PacketDistributor.SERVER.noArg());
    }
}
