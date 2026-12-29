package com.wintercogs.beyonddimensions.util;

import com.wintercogs.beyonddimensions.integration.ModPresence;
import com.wintercogs.beyonddimensions.integration.OtherModIds;
import com.wintercogs.beyonddimensions.integration.module.trinkets.TrinketsAccess;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.function.Predicate;

public class InventoryHelper
{
    /**
     * Whether the player has such a stack in the inventory, on the cursor or in an extra equipment slot
     */
    public static boolean carries(Player player, Predicate<ItemStack> matches)
    {
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++)
            if (matches.test(inventory.getItem(i))) return true;
        return matches.test(player.containerMenu.getCarried()) || ModPresence.isLoaded(OtherModIds.TRINKETS) && TrinketsAccess.findFirst(player, matches) != null;
    }

    /**
     * Compare object identity: another stack of the same device must not keep the old menu valid.
     */
    public static boolean containsExactStack(Player player, ItemStack stack)
    {
        if (stack == null || stack.isEmpty()) return false;
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++)
            if (inventory.getItem(i) == stack) return true;
        return ModPresence.isLoaded(OtherModIds.TRINKETS)
                && TrinketsAccess.findFirst(player, candidate -> candidate == stack) != null;
    }

    /**
     * Try to insert the supplied item stack into the player inventory, modifying it.
     * <p>The returned stack is the same reference as the supplied stack.
     *
     * @param player player
     * @param stack  supplied stack, which is modified
     * @return remainder
     */
    public static ItemStack transferToPlayerInventory(Player player, ItemStack stack)
    {
        Inventory inventory = player.getInventory();
        int maxStackSize = stack.getMaxStackSize();

        // First phase: merge existing stacks
        for (int i = 0; i < 36 && !stack.isEmpty(); i++)
        {
            ItemStack slotStack = inventory.getItem(i);
            if (ItemStack.isSameItemSameComponents(slotStack, stack))
            {
                int transferable = Math.min(maxStackSize - slotStack.getCount(), stack.getCount());
                if (transferable > 0)
                {
                    slotStack.grow(transferable);
                    stack.shrink(transferable);
                    inventory.setItem(i, slotStack);
                }
            }
        }

        // Second phase: fill empty slots
        if (!stack.isEmpty())
        {
            for (int i = 0; i < 36 && !stack.isEmpty(); i++)
            {
                if (inventory.getItem(i).isEmpty())
                {
                    ItemStack cloned = stack.copy();
                    cloned.setCount(Math.min(stack.getCount(), maxStackSize));
                    inventory.setItem(i, cloned);
                    stack.shrink(cloned.getCount());
                }
            }
        }

        return stack;
    }

    /**
     * Try to extract the specified amount of an item stack from the player inventory without modifying the supplied stack.
     * <p>The returned stack is a different instance from the supplied stack.</p>
     *
     * @param player player
     * @param stack  target item stack, whose count is the target amount
     */
    public static ItemStack extractFromPlayerInventory(Player player, ItemStack stack)
    {
        int extract = 0;
        int aim = stack.getCount();
        Inventory inventory = player.getInventory();

        // Iterate main inventory slots (0-35)
        for (int i = 0; i < 36 && extract < aim; i++)
        {
            ItemStack invStack = inventory.getItem(i);
            if (ItemStack.isSameItemSameComponents(invStack, stack))
            {
                int tryExtract = Math.min(aim - extract, invStack.getCount());
                invStack.shrink(tryExtract);
                extract += tryExtract;
                inventory.setItem(i, invStack.isEmpty() ? ItemStack.EMPTY : invStack);
            }
        }
        return stack.copyWithCount(extract);
    }

    /**
     * Find and return a stack of the given item in the player's inventory or equipped trinkets.
     */
    @Nullable
    public static ItemStack findItemInPlayerInventory(Player player, Item item)
    {
        ItemStack itemStack = null;
        if (player.getItemInHand(InteractionHand.MAIN_HAND).is(item))
            itemStack = player.getItemInHand(InteractionHand.MAIN_HAND);
        else if (player.getItemInHand(InteractionHand.OFF_HAND).is(item))
            itemStack = player.getItemInHand(InteractionHand.OFF_HAND);
        else
        {
            ItemStack findInInv = player.getInventory().getNonEquipmentItems().stream()
                    .filter(stack -> stack.is(item))
                    .findFirst().orElse(null);
            if (findInInv != null)
                itemStack = findInInv;
        }

        if (itemStack == null && ModPresence.isLoaded(OtherModIds.TRINKETS))
            itemStack = TrinketsAccess.findFirst(player, stack -> stack.is(item));

        return itemStack;
    }
}
