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
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.jetbrains.annotations.NotNull;

import java.util.Iterator;
import java.util.List;

/**
 * Expose one resource type in {@link UnifiedStorage} as {@link Storage}, with transaction rollback.
 * Iteration visits resource types present at the start and reads live amounts. Types emptied during iteration read as empty; new types wait until the next iteration.
 */
public abstract class ResourceUnifiedStorageHandler<V extends TransferVariant<?>> implements Storage<V>
{
    private final UnifiedStorage storage;
    private final Identifier typeId;
    private final V blank;
    // External units per internal unit: 1 for items, 81 droplets per 1 mB for fluids.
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
     * Resource corresponding to stack; returns an empty resource for a stack of another type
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
        List<IStackKey<?>> keys = storage.getBucket(typeId).map(UnifiedStorage.TypeBucket::snapshot).orElse(List.of());
        return Iterators.transform(keys.iterator(), View::new);
    }

    // Add-ons built for 0.9.1.3 call this signature.
    public Iterable<StorageView<V>> hopperViews(HopperBlockEntity hopper)
    {
        return hopperViews((Hopper) hopper);
    }

    public Iterable<StorageView<V>> hopperViews(Hopper hopper)
    {
        if (!(this instanceof ItemUnifiedStorageHandler)) return nonEmptyViews();
        var candidates = storage.hopperCandidates(hopper);
        if (candidates == null) return nonEmptyViews();
        return () -> Iterators.transform(candidates.iterator(), View::new);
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
            // Prefer the cached stack to avoid copying on every read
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
            // A resource in the network can exceed one stack; do not cap it at the item stack limit or pipes will think it is full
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
