package com.wintercogs.beyonddimensions.network.packet.c2s;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.dimensionnet.NetSaves;
import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.util.BDMath;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ServerboundPickItemFromBlockPacket;
import net.minecraft.network.protocol.game.ServerboundPickItemFromEntityPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

public record PutHandItemToNetPacket(int slot, Item item, Optional<BlockPos> pickBlock, int pickEntity) implements CustomPacketPayload
{
    public static final Type<PutHandItemToNetPacket> TYPE =
            new Type<>(BeyondDimensions.makeId("put_hand_item_to_net_packet"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PutHandItemToNetPacket> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, PutHandItemToNetPacket::slot,
                    ByteBufCodecs.registry(Registries.ITEM), PutHandItemToNetPacket::item,
                    ByteBufCodecs.optional(BlockPos.STREAM_CODEC), PutHandItemToNetPacket::pickBlock,
                    ByteBufCodecs.VAR_INT, PutHandItemToNetPacket::pickEntity,
                    PutHandItemToNetPacket::new
            );

    public PutHandItemToNetPacket(Player player, @Nullable HitResult pick)
    {
        this(player.getInventory().getSelectedSlot(), player.getMainHandItem().getItem(),
                pick instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK ? Optional.of(block.getBlockPos()) : Optional.empty(),
                pick instanceof EntityHitResult entity ? entity.getEntity().getId() : -1);
    }

    private void handleInClient(final IPayloadContext context)
    {

    }

    private void handleInServer(final IPayloadContext context)
    {
        Player player = context.player();
        var inventory = player.getInventory();
        if (!player.isAlive() || player.isSpectator() || inventory.getSelectedSlot() != slot
                || player.getMainHandItem().isEmpty() || !player.getMainHandItem().is(item)) return;
        DimensionsNet net = DimensionsNet.getPrimaryNetFromPlayer(player);
        if (net == null)
        {
            // Only the server knows whether the shared shortcut has a network to store in.
            if (player instanceof ServerPlayer serverPlayer)
            {
                if (pickBlock.isPresent())
                    serverPlayer.connection.handlePickItemFromBlock(new ServerboundPickItemFromBlockPacket(pickBlock.get(), false));
                else if (pickEntity >= 0)
                    serverPlayer.connection.handlePickItemFromEntity(new ServerboundPickItemFromEntityPacket(pickEntity, false));
            }
            return;
        }
        UnifiedStorage storage = net.getUnifiedStorage();
        ItemStack offered = inventory.removeItemNoUpdate(slot);
        NetSaves.onNetUsed(player);
        KeyAmount remaining = storage.insert(new ItemStackKey(offered), offered.getCount(), false);
        if (!remaining.isEmpty())
        {
            offered.setCount(BDMath.clampLongToInt(remaining.amount()));
            if (inventory.getItem(slot).isEmpty())
                inventory.setItem(slot, offered);
            else
                inventory.placeItemBackInInventory(offered, Prediction.SERVER_ONLY);
        }
    }

    public static void handle(final PutHandItemToNetPacket packet, final IPayloadContext context)
    {
        if (packet != null)
        {
            PacketFlow direction = context.flow();
            if (direction == PacketFlow.CLIENTBOUND)
            {
                context.enqueueWork(() -> packet.handleInClient(context));
            }
            else if (direction == PacketFlow.SERVERBOUND)
            {
                context.enqueueWork(() -> packet.handleInServer(context));
            }
        }
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
