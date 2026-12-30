package com.wintercogs.beyonddimensions.network.packet.c2s;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.dimensionnet.NetSaves;
import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

public record PickBlockFromNetPacket(ItemStack targetStack) implements CustomPacketPayload
{
    public static final Type<PickBlockFromNetPacket> TYPE =
            new Type<>(BeyondDimensions.makeId("pick_block_from_net_packet"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PickBlockFromNetPacket> STREAM_CODEC =
            StreamCodec.composite(
                    ItemStack.OPTIONAL_STREAM_CODEC,
                    PickBlockFromNetPacket::targetStack,
                    PickBlockFromNetPacket::new
            );

    private void handleInClient(final IPayloadContext context)
    {

    }

    private void handleInServer(final IPayloadContext context)
    {
        Player player = context.player();
        if (!player.isAlive() || player.isSpectator() || !player.getMainHandItem().isEmpty()) return;
        DimensionsNet net = DimensionsNet.getPrimaryNetFromPlayer(player);
        if (net == null) return;
        UnifiedStorage storage = net.getUnifiedStorage();

        IStackKey<?> target = null;
        for (KeyAmount stack : storage.getStorage())
        {
            if (stack.key() instanceof ItemStackKey itemStackKey)
            {
                if (itemStackKey.getSource() == this.targetStack().getItem())
                {
                    target = itemStackKey;
                    break;
                }
            }
        }

        if (target != null && player.getMainHandItem().isEmpty())
        {
            var inventory = player.getInventory();
            int slot = inventory.getSelectedSlot();
            NetSaves.onNetUsed(player);
            ItemStack extract = (ItemStack) storage.extract(target, target.getVanillaMaxStackSize(), false, false).toStack();
            if (inventory.getItem(slot).isEmpty())
                inventory.setItem(slot, extract);
            else if (!extract.isEmpty())
                inventory.placeItemBackInInventory(extract, Prediction.SERVER_ONLY);
        }
    }

    public static void handle(final PickBlockFromNetPacket packet, final IPayloadContext context)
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
