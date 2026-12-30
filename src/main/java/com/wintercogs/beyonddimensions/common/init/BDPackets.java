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
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;
import net.minecraftforge.network.simple.SimpleFlow;

import java.util.function.BiConsumer;

/**
 * Packets sent from client to server; screen actions use CompixelUI's own channel.
 */
public final class BDPackets
{
    // Forge assigns message IDs in registration order. One channel keeps the login channel list small.
    private static final int VERSION = 2;

    private static final SimpleChannel CHANNEL = create();

    private BDPackets()
    {
    }

    private static SimpleChannel create()
    {
        SimpleFlow<RegistryFriendlyByteBuf, Object> flow = ChannelBuilder.named(BeyondDimensions.makeId("main"))
                .networkProtocolVersion(VERSION)
                .simpleChannel()
                .play()
                .serverbound();
        add(flow, OpenNetGuiPacket.class, OpenNetGuiPacket.STREAM_CODEC, OpenNetGuiPacket::handle);
        add(flow, PickBlockFromNetPacket.class, PickBlockFromNetPacket.STREAM_CODEC, PickBlockFromNetPacket::handle);
        add(flow, PutHandItemToNetPacket.class, PutHandItemToNetPacket.STREAM_CODEC, PutHandItemToNetPacket::handle);
        add(flow, ToggleMagnetPacket.class, ToggleMagnetPacket.STREAM_CODEC, ToggleMagnetPacket::handle);
        add(flow, OpenMagnetGuiPacket.class, OpenMagnetGuiPacket.STREAM_CODEC, OpenMagnetGuiPacket::handle);
        add(flow, OpenPrimaryNetSwitcherPacket.class, OpenPrimaryNetSwitcherPacket.STREAM_CODEC, OpenPrimaryNetSwitcherPacket::handle);
        add(flow, PrimaryNetSwitchActionPacket.class, PrimaryNetSwitchActionPacket.STREAM_CODEC, PrimaryNetSwitchActionPacket::handle);
        add(flow, RenameNetPacket.class, RenameNetPacket.STREAM_CODEC, RenameNetPacket::handle);
        add(flow, ConfigCardPacket.class, ConfigCardPacket.STREAM_CODEC, ConfigCardPacket::handle);
        return flow.build();
    }

    private static <T extends CustomPacketPayload> void add(SimpleFlow<RegistryFriendlyByteBuf, Object> flow, Class<T> type,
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
