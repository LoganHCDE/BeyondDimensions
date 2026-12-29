package com.wintercogs.beyonddimensions.api.capability.helper.ordered;

import com.wintercogs.beyonddimensions.api.storage.handler.impl.StackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.util.BDMath;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;

/**
 * Item view of {@link StackHandler}. Indices are storage slot numbers; count and order do not change with contents, so callers can extract while traversing.
 * Slots holding other resource types read as empty and reject insertion. Out-of-range indices do not throw: reads return empty and insertions return everything.
 */
public class ItemStackTypedHandler implements IItemHandler
{
    private static final long EMPTY_SLOT_LIMIT = 99L;

    private final StackHandler handlerStorage;

    public ItemStackTypedHandler(StackHandler handlerStorage)
    {
        this.handlerStorage = handlerStorage;
    }

    private boolean inRange(int slot)
    {
        return slot >= 0 && slot < handlerStorage.getSlots();
    }

    @Override
    public int getSlots()
    {
        return handlerStorage.getSlots();
    }

    // The same item can occupy multiple slots with different counts, so return a new stack on each read.
    @Override
    public @NotNull ItemStack getStackInSlot(int slot)
    {
        if (!inRange(slot)) return ItemStack.EMPTY;
        KeyAmount content = handlerStorage.getStackBySlot(slot);
        return !content.isEmpty() && content.key() instanceof ItemStackKey item ? item.copyStackWithCount(content.amount()) : ItemStack.EMPTY;
    }

    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate)
    {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        if (!inRange(slot)) return stack.copy();
        long left = handlerStorage.insert(slot, new ItemStackKey(stack), stack.getCount(), simulate).amount();
        return left <= 0L ? ItemStack.EMPTY : stack.copyWithCount(BDMath.clampLongToInt(left));
    }

    @Override
    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate)
    {
        if (amount <= 0 || !inRange(slot) || !(handlerStorage.getStackBySlot(slot).key() instanceof ItemStackKey item)) return ItemStack.EMPTY;
        // Extract at most one stack at a time, as required by IItemHandler.
        long request = Math.min(amount, item.getVanillaMaxStackSize());
        KeyAmount taken = handlerStorage.extract(slot, request, simulate);
        return taken.isEmpty() ? ItemStack.EMPTY : item.copyStackWithCount(taken.amount());
    }

    @Override
    public int getSlotLimit(int slot)
    {
        if (!inRange(slot)) return 0;
        long byType = handlerStorage.getStackBySlot(slot).key() instanceof ItemStackKey item && !item.isEmpty() ? item.getVanillaMaxStackSize() : EMPTY_SLOT_LIMIT;
        return BDMath.clampLongToInt(Math.min(byType, handlerStorage.getSlotCapacity(slot)));
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack)
    {
        return !stack.isEmpty() && inRange(slot) && handlerStorage.isStackValid(slot, new ItemStackKey(stack));
    }
}
