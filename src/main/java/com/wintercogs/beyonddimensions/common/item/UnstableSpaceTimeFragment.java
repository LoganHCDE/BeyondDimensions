package com.wintercogs.beyonddimensions.common.item;

import com.wintercogs.beyonddimensions.common.init.BDDataComponents;
import com.wintercogs.beyonddimensions.common.init.BDItems;
import com.wintercogs.beyonddimensions.config.ServerConfigRuntime;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

public class UnstableSpaceTimeFragment extends Item
{
    public UnstableSpaceTimeFragment(Properties properties)
    {
        super(properties.component(BDDataComponents.TIME_LINE.get(), 0L));
    }


    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay tooltipDisplay, Consumer<Component> tooltipAdder, TooltipFlag flag)
    {
        super.appendHoverText(stack, context, tooltipDisplay, tooltipAdder, flag);

        Long longData = stack.get(BDDataComponents.LONG_DATA.get());
        if (longData != null)
        {
            tooltipAdder.accept(Component.translatable(
                    "tooltip.item.unstable_space_time.long_data",
                    Math.ceilDiv(longData, 10L) // The last cycle may be shorter
            ));
        }
        else
        {
            // Show the default value when uninitialized.
            long def = ServerConfigRuntime.fragmentTransferTime;
            tooltipAdder.accept(Component.translatable(
                    "tooltip.item.unstable_space_time.long_data",
                    Math.ceilDiv(def, 10L)
            ));
        }
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, @Nullable EquipmentSlot slot)
    {
        super.inventoryTick(stack, level, entity, slot);

        if (!(entity instanceof Player player))
        {
            return;
        }

        Long longDataObj = stack.get(BDDataComponents.LONG_DATA.get());
        if (longDataObj == null)
        {
            stack.set(BDDataComponents.LONG_DATA.get(), ServerConfigRuntime.fragmentTransferTime);
            longDataObj = ServerConfigRuntime.fragmentTransferTime;
        }

        final long currentTick = level.getGameTime();
        final long lastProcessed = stack.getOrDefault(BDDataComponents.TIME_LINE.get(), 0L);

        // The timer starts on the first tick in an inventory, not at the start of the world.
        if (lastProcessed <= 0L || lastProcessed > currentTick)
        {
            stack.set(BDDataComponents.TIME_LINE.get(), currentTick);
            return;
        }

        long longData = longDataObj;

        // Process every 200 ticks (10 seconds) to avoid frequent synchronization; the last step may be shorter.
        long step = Math.clamp(longData, 0L, 10L);
        if (currentTick - lastProcessed < step * 20L)
        {
            return;
        }

        if (longData > step)
        {
            stack.set(BDDataComponents.LONG_DATA.get(), longData - step);
            stack.set(BDDataComponents.TIME_LINE.get(), currentTick);
            return;
        }

        // The time is up.
        ItemStack stable = new ItemStack(BDItems.STABLE_SPACE_TIME_FRAGMENT.get(), stack.getCount());
        int overflow = stable.getCount() - stable.getMaxStackSize();
        stable.limitSize(stable.getMaxStackSize());
        if (slot != null)
            player.setItemSlot(slot, stable);
        else if (!replaceInInventoryByReference(player.getInventory(), stack, stable))
        {
            stack.set(BDDataComponents.TIME_LINE.get(), currentTick);
            return;
        }

        if (overflow > 0)
            player.getInventory().placeItemBackInInventory(stable.copyWithCount(overflow), Prediction.SERVER_ONLY);
    }

    private static boolean replaceInInventoryByReference(Inventory inv, ItemStack target, ItemStack replacement)
    {
        for (int i = 0; i < inv.getContainerSize(); i++)
        {
            if (inv.getItem(i) == target)
            {
                inv.setItem(i, replacement);
                return true;
            }
        }
        return false;
    }
}
