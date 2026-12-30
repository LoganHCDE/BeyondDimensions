package com.wintercogs.beyonddimensions.common.item;

import com.mojang.logging.LogUtils;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.event.dimensionnet.NetedItemEvent;
import com.wintercogs.beyonddimensions.client.init.BDShortKeys;
import com.wintercogs.beyonddimensions.common.init.BDDataComponents;
import com.wintercogs.beyonddimensions.util.NetMessages;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

public class NetedItem extends Item
{
    public NetedItem(Properties properties)
    {
        super(properties.component(BDDataComponents.NET_ID_DATA.get(), -1));
    }

    public static final Logger LOGGER = LogUtils.getLogger();


    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag)
    {
        super.appendHoverText(stack, context, display, tooltip, flag);
        int id = stack.getOrDefault(BDDataComponents.NET_ID_DATA.get(), -1);
        tooltip.accept(id < 0 ? Component.translatable("msg.beyonddimensions.item_need_bound")
                : Component.translatable("tooltip.beyonddimensions.bound_network", id));
        if (this instanceof NetGifter)
            tooltip.accept(Component.translatable("tooltip.beyonddimensions.network_gifter"));
        else if (this instanceof NetDestroyer)
            tooltip.accept(Component.translatable("tooltip.beyonddimensions.network_destroyer"));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand usedHand)
    {
        ItemStack itemstack = player.getItemInHand(usedHand);
        if (usedHand != InteractionHand.MAIN_HAND || !player.isShiftKeyDown())
        {
            return InteractionResult.FAIL;
        }

        if (level.isClientSide())
        {
            BDShortKeys.consumeBindingPress();
            return InteractionResult.SUCCESS;
        }
        return setNet(itemstack, player) ? InteractionResult.SUCCESS : InteractionResult.FAIL;
    }

    @Override
    public void onCraftedBy(@NotNull ItemStack stack, @NotNull Player player)
    {
        super.onCraftedBy(stack, player);

        if (player.level().isClientSide() || stack.getOrDefault(BDDataComponents.NET_ID_DATA.get(), -1) >= 0)
            return;

        DimensionsNet net = DimensionsNet.getPrimaryNetFromPlayer(player);
        if (net != null)
        {
            setNet(stack, player);
        }
    }

    public static @Nullable DimensionsNet getNet(ItemStack stack)
    {
        int netId = stack.getOrDefault(BDDataComponents.NET_ID_DATA.get(), -1);
        if (netId >= 0)
        {
            return DimensionsNet.getNetFromId(netId);
        }
        return null;
    }

    public static Component missingNetworkMessage(ItemStack stack)
    {
        return stack.getOrDefault(BDDataComponents.NET_ID_DATA.get(), -1) >= 0
                ? Component.translatable("msg.beyonddimensions.error_item_net")
                : Component.translatable("msg.beyonddimensions.item_need_bound");
    }

    // The return value indicates whether the modification succeeded.
    public static boolean setNet(ItemStack itemstack, Player player)
    {
        if (itemstack.getItem() instanceof NetedItem item)
        {
            Level level = player.level();
            int netId = itemstack.getOrDefault(BDDataComponents.NET_ID_DATA.get(), -1);
            if (netId >= 0)
            {
                DimensionsNet itemNet = DimensionsNet.getNetFromId(netId);
                if (itemNet != null && !item.validToReWrite(itemNet, player))
                {
                    player.sendSystemMessage(Component.translatable("msg.beyonddimensions.no_right_to_bound_item"));
                    return false;
                }

                itemstack.set(BDDataComponents.NET_ID_DATA.get(), -1);
                itemstack.remove(BDDataComponents.NET_BINDER.get());
                if (player instanceof ServerPlayer serverPlayer)
                {
                    NetedItemEvent.Unbound.BUS.post(new NetedItemEvent.Unbound(netId, serverPlayer, itemstack, item));
                }
                level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.8F, 1.0F);
                player.sendSystemMessage(Component.translatable("msg.beyonddimensions.item_net_unbound", netId));
                return true;
            }

            DimensionsNet playerNet = DimensionsNet.getPrimaryNetFromPlayer(player);
            if (playerNet == null)
            {
                player.sendSystemMessage(NetMessages.noPrimaryNetwork(player));
                return false;
            }
            if (item.validToReWrite(playerNet, player))
            {
                item.bind(itemstack, player, playerNet);
                item.announceBinding(itemstack, player, playerNet);
                return true;
            }

            player.sendSystemMessage(Component.translatable("msg.beyonddimensions.no_right_to_bound_item"));
            return false;
        }
        return false;
    }

    private void bind(ItemStack stack, Player player, DimensionsNet net)
    {
        stack.set(BDDataComponents.NET_ID_DATA.get(), net.getId());
        onBound(stack, player);
    }

    private void announceBinding(ItemStack stack, Player player, DimensionsNet net)
    {
        if (player instanceof ServerPlayer serverPlayer)
        {
            NetedItemEvent.Bound.BUS.post(new NetedItemEvent.Bound(net.getId(), serverPlayer, stack, this));
        }
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.8F, 1.0F);
        player.sendSystemMessage(Component.translatable("msg.beyonddimensions.item_net_bound", net.getId()));
    }

    // Vanilla may call onCraftedBy on both the preview and a discarded copy. Move a bound copy and announce only a successful transfer.
    public ItemStack quickCraft(Slot result, Player player, Supplier<ItemStack> move)
    {
        ItemStack preview = result.getItem();
        if (preview.getOrDefault(BDDataComponents.NET_ID_DATA.get(), -1) >= 0)
            return move.get();
        DimensionsNet net = DimensionsNet.getPrimaryNetFromPlayer(player);
        if (net == null || !validToReWrite(net, player))
            return move.get();

        ItemStack bound = preview.copy();
        bind(bound, player, net);
        // Slot.set would refresh a merchant's offer and discard the binding.
        result.container.setItem(result.getContainerSlot(), bound);
        ItemStack moved;
        try
        {
            moved = move.get();
        }
        finally
        {
            if (result.getItem() == bound)
                result.container.setItem(result.getContainerSlot(), preview.copyWithCount(bound.getCount()));
        }
        if (moved.isEmpty())
            return moved;
        announceBinding(moved, player, net);
        // Vanilla compares the returned stack with the next preview to continue a batch.
        return preview;
    }

    /**
     * Called on the server after the item was bound to the primary network of this player
     */
    protected void onBound(ItemStack stack, Player player)
    {
    }

    /**
     * For items that pass on a right of the player who bound them: remember that player
     */
    protected static void rememberBinder(ItemStack stack, Player player)
    {
        stack.set(BDDataComponents.NET_BINDER.get(), player.getUUID());
    }

    /**
     * Whether the player who bound this item still has the right. Items bound by older versions do not name the player and keep working.
     */
    protected static boolean binderHasRight(ItemStack stack, Predicate<UUID> hasRight)
    {
        UUID binder = stack.get(BDDataComponents.NET_BINDER.get());
        return binder == null || hasRight.test(binder);
    }

    // Override this method for custom network override rules.
    protected boolean validToReWrite(DimensionsNet net, Player player)
    {
        return net.isManager(player);
    }
}
