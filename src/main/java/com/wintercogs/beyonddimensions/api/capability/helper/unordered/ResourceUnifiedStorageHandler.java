package com.wintercogs.beyonddimensions.api.capability.helper.unordered;

import com.google.common.collect.Iterators;
import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.TransferVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

import java.util.Iterator;
import java.util.List;

/**
 * 将 {@link UnifiedStorage} 中的一类资源暴露为 {@link Storage}，支持事务回滚。
 * 遍历经过开始时已有的各种资源，数量读取的是实时值；遍历中取空的资源读作空，新存入的资源留到下一次遍历
 */
public abstract class ResourceUnifiedStorageHandler<V extends TransferVariant<?>> implements Storage<V>
{
    private final UnifiedStorage storage;
    private final Identifier typeId;
    private final V blank;
    // 内部的一个单位合多少对外的单位：物品为 1，流体的 1 mB 合 81 droplet
    private final long unit;

    protected ResourceUnifiedStorageHandler(UnifiedStorage storage, Identifier typeId, V blank, long unit)
    {
        this.storage = storage;
        this.typeId = typeId;
        this.blank = blank;
        this.unit = unit;
    }

    protected abstract IStackKey<?> toKey(V variant);

    /**
     * stack 对应的资源；不是这一类的堆叠时返回空资源
     */
    protected abstract V toVariant(Object stack);

    @Override
    public long insert(V resource, long maxAmount, @NotNull TransactionContext transaction)
    {
        StoragePreconditions.notBlankNotNegative(resource, maxAmount);
        long amount = maxAmount / unit;
        return amount == 0L ? 0L : storage.insert(toKey(resource), amount, transaction) * unit;
    }

    @Override
    public long extract(V resource, long maxAmount, @NotNull TransactionContext transaction)
    {
        StoragePreconditions.notBlankNotNegative(resource, maxAmount);
        long amount = maxAmount / unit;
        return amount == 0L ? 0L : storage.extract(toKey(resource), amount, transaction) * unit;
    }

    @Override
    public @NotNull Iterator<StorageView<V>> iterator()
    {
        List<IStackKey<?>> keys = storage.getBucket(typeId).map(UnifiedStorage.TypeBucket::copy).orElse(List.of());
        return Iterators.transform(keys.iterator(), View::new);
    }

    private long toExternal(long amount)
    {
        return Math.min(Math.max(0L, amount), Long.MAX_VALUE / unit) * unit;
    }

    private final class View implements StorageView<V>
    {
        private final IStackKey<?> key;

        private View(IStackKey<?> key)
        {
            this.key = key;
        }

        private long stored()
        {
            return Math.max(0L, storage.getStackByKey(key).amount());
        }

        @Override
        public boolean isResourceBlank()
        {
            return stored() == 0L;
        }

        @Override
        public V getResource()
        {
            if (isResourceBlank()) return blank;
            // 优先使用缓存的堆叠，避免每次读取都复制
            Object cached = storage.getOutStackByKey(key);
            return toVariant(cached != null ? cached : key.copyStack());
        }

        @Override
        public long getAmount()
        {
            return toExternal(stored());
        }

        @Override
        public long getCapacity()
        {
            // 网络里一种资源可以远超一组，不按物品的堆叠上限截断，否则管道会认为已经装满
            return toExternal(storage.getSlotCapacity(0));
        }

        @Override
        public long extract(V resource, long maxAmount, @NotNull TransactionContext transaction)
        {
            StoragePreconditions.notBlankNotNegative(resource, maxAmount);
            long amount = maxAmount / unit;
            if (amount == 0L || !key.equals(toKey(resource))) return 0L;
            return storage.extract(key, amount, transaction) * unit;
        }
    }
}
