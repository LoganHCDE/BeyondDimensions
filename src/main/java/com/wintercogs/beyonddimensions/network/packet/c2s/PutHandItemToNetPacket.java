package com.wintercogs.beyonddimensions.network.packet.c2s;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.util.BDMath;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.network.CustomPayloadEvent;
import org.jetbrains.annotations.NotNull;

public record PutHandItemToNetPacket(InteractionHand hand) implements CustomPacketPayload
{
    public static final Type<PutHandItemToNetPacket> TYPE =
            new Type<>(BeyondDimensions.makeId("put_hand_item_to_net_packet"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PutHandItemToNetPacket> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8.map(
                            InteractionHand::valueOf,
                            InteractionHand::name
                    ),
                    PutHandItemToNetPacket::hand,
                    PutHandItemToNetPacket::new
            );

    private void handleInServer(final CustomPayloadEvent.Context context)
    {
        Player player = context.getSender();
        if (!player.isAlive() || player.isSpectator() || player.getMainHandItem().isEmpty()) return;
        DimensionsNet net = DimensionsNet.getPrimaryNetFromPlayer(player);
        if (net == null) return;
        UnifiedStorage storage = net.getUnifiedStorage();
        KeyAmount remaining = storage.insert(new ItemStackKey(player.getMainHandItem()), player.getMainHandItem().getCount(), false);
        player.getMainHandItem().setCount((BDMath.clampLongToInt(remaining.amount())));
    }

    public static void handle(final PutHandItemToNetPacket packet, final CustomPayloadEvent.Context context)
    {
        context.enqueueWork(() -> packet.handleInServer(context));
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
