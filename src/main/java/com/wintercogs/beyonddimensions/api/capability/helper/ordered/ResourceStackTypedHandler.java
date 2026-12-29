package com.wintercogs.beyonddimensions.api.capability.helper.ordered;

import com.wintercogs.beyonddimensions.api.storage.handler.impl.StackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.TransferVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * 将 {@link StackHandler} 中的一类资源暴露为 {@link SlottedStorage}，支持事务回滚。
 * 下标就是存储的槽位号，数量与顺序不随内容变化，调用方可以在一次遍历中边取边走；
 * 存着其他类型资源的槽位读作空，放不进去；容量只看槽位的固定限制，不看当前内容
 */
public abstract class ResourceStackTypedHandler<V extends TransferVariant<?>> implements SlottedStorage<V>
{
    private final StackHandler handlerStorage;
    private final Identifier typeId;
    private final V blank;
    private final long emptySlotCapacity;
    // 内部的一个单位合多少对外的单位：物品为 1，流体的 1 mB 合 81 droplet
    private final long unit;
    private final List<SingleSlotStorage<V>> slots;

    protected ResourceStackTypedHandler(StackHandler handlerStorage, Identifier typeId, V blank, long emptySlotCapacity, long unit)
    {
        this.handlerStorage = handlerStorage;
        this.typeId = typeId;
        this.blank = blank;
        this.emptySlotCapacity = emptySlotCapacity;
        this.unit = unit;
        List<SingleSlotStorage<V>> views = new ArrayList<>(handlerStorage.getSlots());
        for (int index = 0; index < handlerStorage.getSlots(); index++)
            views.add(new Slot(index));
        this.slots = Collections.unmodifiableList(views);
    }

    protected abstract IStackKey<?> toKey(V variant);

    /**
     * stack 对应的资源；不是这一类的堆叠时返回空资源
     */
    protected abstract V toVariant(Object stack);

    protected abstract long maxStackSize(V variant);

    @Override
    public int getSlotCount()
    {
        return slots.size();
    }

    @Override
    public SingleSlotStorage<V> getSlot(int slot)
    {
        return slots.get(slot);
    }

    @Override
    public List<SingleSlotStorage<V>> getSlots()
    {
        return slots;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Override
    public @NotNull Iterator<StorageView<V>> iterator()
    {
        return (Iterator) slots.iterator();
    }

    /**
     * 先并入已有的同种资源，再使用空槽位
     */
    @Override
    public long insert(V resource, long maxAmount, @NotNull TransactionContext transaction)
    {
        StoragePreconditions.notBlankNotNegative(resource, maxAmount);
        long inserted = 0L;
        for (int pass = 0; pass < 2; pass++)
        {
            for (int index = 0; index < slots.size() && maxAmount - inserted >= unit; index++)
            {
                if (handlerStorage.getStackBySlot(index).isEmpty() == (pass == 1))
                    inserted += slots.get(index).insert(resource, maxAmount - inserted, transaction);
            }
        }
        return inserted;
    }

    @Override
    public long extract(V resource, long maxAmount, @NotNull TransactionContext transaction)
    {
        StoragePreconditions.notBlankNotNegative(resource, maxAmount);
        long extracted = 0L;
        for (int index = 0; index < slots.size() && maxAmount - extracted >= unit; index++)
            extracted += slots.get(index).extract(resource, maxAmount - extracted, transaction);
        return extracted;
    }

    private long toExternal(long amount)
    {
        return Math.min(Math.max(0L, amount), Long.MAX_VALUE / unit) * unit;
    }

    private final class Slot implements SingleSlotStorage<V>
    {
        private final int index;

        private Slot(int index)
        {
            this.index = index;
        }

        /**
         * 槽位里这一类资源的内容；为空或是其他类型时返回 null
         */
        private KeyAmount content()
        {
            KeyAmount content = handlerStorage.getStackBySlot(index);
            return content.isEmpty() || !content.key().getTypeId().equals(typeId) ? null : content;
        }

        /**
         * 优先使用缓存的堆叠，避免每次读取都复制
         */
        private V variantOf(KeyAmount content)
        {
            Object cached = handlerStorage.getOutStackByKey(content.key());
            return toVariant(cached != null ? cached : content.key().copyStack());
        }

        @Override
        public boolean isResourceBlank()
        {
            return content() == null;
        }

        @Override
        public V getResource()
        {
            KeyAmount content = content();
            return content == null ? blank : variantOf(content);
        }

        @Override
        public long getAmount()
        {
            KeyAmount content = content();
            return content == null ? 0L : toExternal(content.amount());
        }

        @Override
        public long getCapacity()
        {
            KeyAmount content = content();
            long byType = content == null ? emptySlotCapacity : maxStackSize(variantOf(content));
            return toExternal(Math.min(byType, handlerStorage.getSlotCapacity(index)));
        }

        @Override
        public long insert(V resource, long maxAmount, @NotNull TransactionContext transaction)
        {
            StoragePreconditions.notBlankNotNegative(resource, maxAmount);
            long amount = maxAmount / unit;
            if (amount == 0L) return 0L;
            IStackKey<?> key = toKey(resource);
            if (handlerStorage.insert(index, key, amount, true).amount() >= amount) return 0L;
            handlerStorage.recordSlot(index, transaction);
            KeyAmount left = handlerStorage.insert(index, key, amount, false);
            return Math.max(0L, amount - left.amount()) * unit;
        }

        @Override
        public long extract(V resource, long maxAmount, @NotNull TransactionContext transaction)
        {
            StoragePreconditions.notBlankNotNegative(resource, maxAmount);
            long amount = maxAmount / unit;
            if (amount == 0L) return 0L;
            KeyAmount content = content();
            if (content == null || !variantOf(content).equals(resource)) return 0L;
            if (handlerStorage.extract(index, amount, true).amount() <= 0L) return 0L;
            handlerStorage.recordSlot(index, transaction);
            return Math.max(0L, handlerStorage.extract(index, amount, false).amount()) * unit;
        }
    }
}
