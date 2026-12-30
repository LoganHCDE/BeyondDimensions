package com.wintercogs.beyonddimensions.network.packet.c2s;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.network.CustomPayloadEvent;
import org.jetbrains.annotations.NotNull;

public record RenameNetPacket(int netId, String customName) implements CustomPacketPayload
{
    public static final Type<RenameNetPacket> TYPE = new Type<>(BeyondDimensions.makeId("rename_net_packet"));

    public static final StreamCodec<ByteBuf, RenameNetPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT,
            RenameNetPacket::netId,
            ByteBufCodecs.STRING_UTF8,
            RenameNetPacket::customName,
            RenameNetPacket::new
    );

    private void handleInServer(final CustomPayloadEvent.Context context)
    {
        Player player = context.getSender();
        if (player == null || player.isSpectator())
            return;

        DimensionsNet net = DimensionsNet.getNetFromId(netId);
        if (net == null || !net.isManager(player))
        {
            return;
        }

        net.setCustomName(customName);
    }

    public static void handle(final RenameNetPacket packet, final CustomPayloadEvent.Context context)
    {
        context.enqueueWork(() -> packet.handleInServer(context));
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
