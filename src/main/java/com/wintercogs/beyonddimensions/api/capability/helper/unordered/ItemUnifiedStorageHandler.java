package com.wintercogs.beyonddimensions.api.capability.helper.unordered;

import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.util.BDMath;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;

/**
 * {@link UnifiedStorage} 的物品视图。{@link #getSlots()} 随存储内容实时变化，调用方持有的下标可能在两次调用间失效，
 * 因此越界的下标不抛错：读取返回空，插入时全部退回
 */
public class ItemUnifiedStorageHandler implements IItemHandler
{
    private final UnifiedStorage storage;

    public ItemUnifiedStorageHandler(UnifiedStorage storage)
    {
        this.storage = storage;
    }

    /**
     * 下标处的物品；越界时返回 null
     */
    private ItemStackKey keyAt(int slot)
    {
        if (slot < 0) return null;
        IStackKey<?> key = storage.getBucket(ItemStackKey.ID)
                .map(bucket -> slot < bucket.size() ? bucket.get(slot) : null)
                .orElse(null);
        return key instanceof ItemStackKey item ? item : null;
    }

    @Override
    public int getSlots()
    {
        int kinds = storage.getBucket(ItemStackKey.ID).map(UnifiedStorage.TypeBucket::size).orElse(0);
        return storage.isFullSlotsSize() ? Math.max(kinds, 1) : kinds + 1;
    }

    // 管道会反复遍历全部下标。网络里一种物品只占一个下标，直接改缓存堆叠的数量，不必每次复制
    @Override
    public @NotNull ItemStack getStackInSlot(int slot)
    {
        ItemStackKey key = keyAt(slot);
        if (key == null || !(storage.getOutStackByKey(key) instanceof ItemStack stack) || stack.isEmpty()) return ItemStack.EMPTY;
        int amount = BDMath.clampLongToInt(storage.getStackByKey(key).amount());
        if (amount <= 0) return ItemStack.EMPTY;
        stack.setCount(amount);
        return stack;
    }

    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate)
    {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        if (slot < 0 || slot >= getSlots()) return stack.copy();
        ItemStackKey key = new ItemStackKey(stack);
        // 剩余空间放得下任何 int 数量时，任何下标都收，管道不必找到对应的下标；空间有限时只由它自己的下标收，
        // 否则逐个下标模拟的管道会把同一份剩余空间算上很多次
        if (!ownSlot(slot, key) && storage.insert(key, Integer.MAX_VALUE, true).amount() > 0L)
            return stack.copy();
        long left = storage.insert(key, stack.getCount(), simulate).amount();
        return left <= 0L ? ItemStack.EMPTY : stack.copyWithCount(BDMath.clampLongToInt(left));
    }

    // 已有这种物品时是它所在的下标，没有时是末尾的空位；种类已满时没有空位，由第一个下标收会被规则换成别的资源的物品
    private boolean ownSlot(int slot, ItemStackKey key)
    {
        return storage.hasStack(key) ? key.equals(keyAt(slot)) : keyAt(slot) == null || slot == 0 && storage.isFullSlotsSize();
    }

    @Override
    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate)
    {
        ItemStackKey key = keyAt(slot);
        if (amount <= 0 || key == null) return ItemStack.EMPTY;
        KeyAmount taken = storage.extract(key, Math.min(amount, key.getVanillaMaxStackSize()), simulate, false);
        return taken.isEmpty() ? ItemStack.EMPTY : key.copyStackWithCount(taken.amount());
    }

    // 网络里一种物品可以远超一组，不按物品的堆叠上限截断，否则管道会认为已经装满
    @Override
    public int getSlotLimit(int slot)
    {
        return BDMath.clampLongToInt(storage.getSlotCapacity(0));
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack)
    {
        return !stack.isEmpty();
    }
}
