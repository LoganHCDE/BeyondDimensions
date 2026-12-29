package com.wintercogs.beyonddimensions.api.capability.helper.wrapper;

import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

public class ItemHandlerWrapper implements IStackHandlerWrapper<ItemStack>
{
    private final IItemHandler itemHandler;

    public ItemHandlerWrapper(Object itemHandler)
    {
        this.itemHandler = (IItemHandler) itemHandler;
    }

    private boolean inRange(int slot)
    {
        return slot >= 0 && slot < itemHandler.getSlots();
    }

    @Override
    public Identifier getTypeId()
    {
        return ItemStackKey.ID;
    }

    @Override
    public int getSlots()
    {
        return Math.max(0, itemHandler.getSlots());
    }

    @Override
    public ItemStack getStackInSlot(int slot)
    {
        return inRange(slot) ? itemHandler.getStackInSlot(slot) : ItemStack.EMPTY;
    }

    @Override
    public long getCapacity(int slot)
    {
        return inRange(slot) ? Math.max(0L, itemHandler.getSlotLimit(slot)) : 0L;
    }

    @Override
    public boolean isStackValid(int slot, ItemStack stack)
    {
        return stack != null && !stack.isEmpty() && inRange(slot) && itemHandler.isItemValid(slot, stack);
    }

    @Override
    public long insert(int slot, ItemStack stack, boolean sim)
    {
        if (stack == null || stack.isEmpty()) return 0L;
        // The slot may have just disappeared: nothing was inserted, so return everything
        if (!inRange(slot)) return stack.getCount();
        return itemHandler.insertItem(slot, stack, sim).getCount();
    }

    /**
     * Merge into existing items of the same type first, then use empty slots.
     */
    @Override
    public long insert(ItemStack stack, boolean sim)
    {
        if (stack == null || stack.isEmpty()) return 0L;
        return ItemHandlerHelper.insertItemStacked(itemHandler, stack, sim).getCount();
    }

    @Override
    public long extract(int slot, long amount, boolean sim)
    {
        if (!inRange(slot) || amount <= 0L) return 0L;
        return itemHandler.extractItem(slot, (int) Math.min(amount, Integer.MAX_VALUE), sim).getCount();
    }

    @Override
    public long extract(ItemStack stack, boolean sim)
    {
        if (stack == null || stack.isEmpty()) return 0L;
        int left = stack.getCount();
        for (int slot = 0; slot < getSlots() && left > 0; slot++)
        {
            if (ItemStack.isSameItemSameComponents(itemHandler.getStackInSlot(slot), stack))
                left -= itemHandler.extractItem(slot, left, sim).getCount();
        }
        return stack.getCount() - left;
    }
}
