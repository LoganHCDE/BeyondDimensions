package com.wintercogs.beyonddimensions.common.item;

import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.common.component.ItemStackContents;
import com.wintercogs.beyonddimensions.common.init.BDDataComponents;
import com.wintercogs.beyonddimensions.common.menu.DimensionsNetMenu;
import com.wintercogs.beyonddimensions.common.menu.DimensionsNetTerminalMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

public class NetTerminalItem extends NetedItem implements MenuProvider
{
    public NetTerminalItem(Properties properties)
    {
        super(properties.stacksTo(1));
    }

    public static final Map<Player, MenuTriggerContext> contextMap = new WeakHashMap<>();


    @Override
    public @NotNull InteractionResult use(Level level, Player player, InteractionHand usedHand)
    {
        super.use(level, player, usedHand);
        ItemStack itemstack = player.getItemInHand(usedHand);
        if (usedHand != InteractionHand.MAIN_HAND || player.isShiftKeyDown())
        {
            return InteractionResult.FAIL;
        }

        if (!level.isClientSide())
        {
            if (itemstack.getOrDefault(BDDataComponents.NET_ID_DATA, -1) >= 0)
            {
                DimensionsNet net = DimensionsNet.getNetFromId(itemstack.getOrDefault(BDDataComponents.NET_ID_DATA, -1));
                if (net != null)
                {
                    contextMap.put(player, new MenuTriggerContext(usedHand, itemstack));
                    DimensionsNetMenu.open(player, this);
                }
            }
            else
            {
                player.sendSystemMessage(Component.translatable("msg.beyonddimensions.item_need_bound"));
            }

        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public Component getDisplayName()
    {
        return Component.translatable("menu.title.beyonddimensions.dimensionnetmenu");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player)
    {

        // Get the item at trigger time from the context map.
        MenuTriggerContext ctx = contextMap.remove(player);
        if (ctx == null)
        {
            // Fall back to the original method if there is no context record.
            ctx = new MenuTriggerContext(player.getUsedItemHand(), player.getItemInHand(player.getUsedItemHand()));
        }
        // Check whether the item is still a valid NetTerminalItem.
        if (ctx.stack.getItem() != this || !ctx.stack.has(BDDataComponents.NET_ID_DATA))
        {
            return null;
        }
        // Use the item stack from the context.
        DimensionsNet net = DimensionsNet.getNetFromId(ctx.stack.getOrDefault(BDDataComponents.NET_ID_DATA, -1));
        if (net == null) return null;
        // Old terminal items carry crafting grid items; return them to the player first.
        ItemStackContents legacy = ctx.stack.remove(BDDataComponents.CRAFT_SLOTS);
        if (legacy != null)
            DimensionsNetTerminalMenu.returnLegacyCraftItems(player, net.getUnifiedStorage(), legacy.contents());
        return new DimensionsNetTerminalMenu(containerId, inventory, net.getUnifiedStorage(), ctx.stack, null);
    }

    @Override
    public boolean shouldTriggerClientSideContainerClosingOnOpen()
    {
        return MenuProvider.super.shouldTriggerClientSideContainerClosingOnOpen();
    }

    // Create an inner class to store the context at trigger time.
    public static class MenuTriggerContext
    {
        public final InteractionHand hand;
        public final ItemStack stack;

        public MenuTriggerContext(InteractionHand hand, ItemStack stack)
        {
            this.hand = hand;
            this.stack = stack;
        }
    }
}
