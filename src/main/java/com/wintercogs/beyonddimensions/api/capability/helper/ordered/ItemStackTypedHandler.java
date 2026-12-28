package com.wintercogs.beyonddimensions.api.capability.helper.ordered;

import com.wintercogs.beyonddimensions.api.storage.handler.impl.StackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.util.BDMath;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;

/**
 * {@link StackHandler} 的物品视图。下标就是存储的槽位号，数量与顺序不随内容变化，调用方可以在一次遍历中边取边走；
 * 存着其他类型资源的槽位读作空，放不进去。越界的下标不抛错：读取返回空，插入时全部退回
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

    // 同种物品可以占多个槽位，数量各不相同，所以每次读取都给出新的堆叠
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
        // 一次最多取一组，这是 IItemHandler 的约定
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
