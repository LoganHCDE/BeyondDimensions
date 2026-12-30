package com.wintercogs.beyonddimensions.api.capability.helper.unordered;

import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.util.BDMath;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.jetbrains.annotations.NotNull;

/**
 * Exposes one resource type in {@link UnifiedStorage} as a {@link ResourceHandler}, with transaction rollback.
 * Dynamic slot view: {@link #size()} changes with storage contents, so a caller's index may become invalid between calls.
 * Out-of-range indexes do not throw: reads return empty, and insertion and extraction return 0
 */
public abstract class ResourceUnifiedStorageHandler<R extends Resource> implements ResourceHandler<@NotNull R>
{
    private final UnifiedStorage storage;
    private final Identifier typeId;
    private final R emptyResource;

    protected ResourceUnifiedStorageHandler(UnifiedStorage storage, Identifier typeId, R emptyResource)
    {
        this.storage = storage;
        this.typeId = typeId;
        this.emptyResource = emptyResource;
    }

    protected abstract IStackKey<?> toKey(R resource);

    /**
     * Resource corresponding to stack; returns an empty resource for a stack of another type
     */
    protected abstract R toResource(Object stack);

    /**
     * Resource key at the index; returns null if out of range
     */
    IStackKey<?> keyAt(int index)
    {
        if (index < 0) return null;
        return storage.getBucket(typeId)
                .map(bucket -> index < bucket.size() ? bucket.get(index) : null)
                .orElse(null);
    }

    // Add-ons built for 0.9.1.3 call this signature.
    public ResourceUnifiedStorageHandler<R> forHopper(HopperBlockEntity hopper)
    {
        return forHopper((Hopper) hopper);
    }

    public ResourceUnifiedStorageHandler<R> forHopper(Hopper hopper)
    {
        if (!(this instanceof ItemUnifiedStorageHandler)) return this;
        var candidates = storage.hopperCandidates(hopper);
        if (candidates == null) return this;
        return new ResourceUnifiedStorageHandler<>(storage, typeId, emptyResource)
        {
            @Override
            public int size()
            {
                return candidates.size();
            }

            @Override
            IStackKey<?> keyAt(int slot)
            {
                return slot >= 0 && slot < candidates.size() ? candidates.get(slot) : null;
            }

            @Override
            protected IStackKey<?> toKey(R resource)
            {
                return ResourceUnifiedStorageHandler.this.toKey(resource);
            }

            @Override
            protected R toResource(Object stack)
            {
                return ResourceUnifiedStorageHandler.this.toResource(stack);
            }
        };
    }

    @Override
    public int size()
    {
        int kinds = storage.getBucket(typeId).map(UnifiedStorage.TypeBucket::size).orElse(0);
        // Hoppers skip an inventory without a free slot, but an orb can still unpack into a network that takes no new types
        return storage.isFullSlotsSize() && !(this instanceof ItemUnifiedStorageHandler) ? kinds : kinds + 1;
    }

    @Override
    public R getResource(int index)
    {
        IStackKey<?> key = keyAt(index);
        if (key == null) return emptyResource;

        // Prefer the cached stack to avoid copying on every read
        Object cached = storage.getOutStackByKey(key);
        return toResource(cached != null ? cached : key.copyStack());
    }

    @Override
    public long getAmountAsLong(int index)
    {
        IStackKey<?> key = keyAt(index);
        return key == null ? 0L : Math.max(0L, storage.getStackByKey(key).amount());
    }

    @Override
    public long getCapacityAsLong(int index, R resource)
    {
        // A resource in the network can exceed one stack; do not cap it at the item stack limit or pipes will think it is full
        return Math.max(0L, storage.getSlotCapacity(0));
    }

    @Override
    public boolean isValid(int index, R resource)
    {
        TransferPreconditions.checkNonEmpty(resource);
        return true;
    }

    @Override
    public int insert(int index, R resource, int amount, @NotNull TransactionContext transaction)
    {
        if (index < 0 || index >= size())
        {
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            return 0;
        }
        return insert(resource, amount, transaction);
    }

    /**
     * Network access ignores indexes. The default retries rejected resources at each index tens of thousands of times and bypasses per-operation storage limits
     */
    @Override
    public int insert(R resource, int amount, @NotNull TransactionContext transaction)
    {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        return amount == 0 ? 0 : BDMath.clampLongToInt(storage.insert(toKey(resource), amount, transaction));
    }

    @Override
    public int extract(int index, R resource, int amount, @NotNull TransactionContext transaction)
    {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        IStackKey<?> stored = keyAt(index);
        if (amount == 0 || stored == null) return 0;

        return stored.equals(toKey(resource)) ? BDMath.clampLongToInt(storage.extract(stored, amount, transaction)) : 0;
    }

    @Override
    public int extract(R resource, int amount, @NotNull TransactionContext transaction)
    {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        return amount == 0 ? 0 : BDMath.clampLongToInt(storage.extract(toKey(resource), amount, transaction));
    }
}
