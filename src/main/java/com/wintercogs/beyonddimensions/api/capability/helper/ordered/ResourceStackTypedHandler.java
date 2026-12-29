package com.wintercogs.beyonddimensions.api.capability.helper.ordered;

import com.wintercogs.beyonddimensions.api.storage.handler.impl.StackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.util.BDMath;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jetbrains.annotations.NotNull;

/**
 * Exposes one resource type in a {@link StackHandler} as a {@link ResourceHandler}, with transaction rollback.
 * Indexes are storage slot numbers. Their count and order do not change with contents, so callers can extract while iterating or cache {@link #size()};
 * slots holding other resource types read as empty and reject insertion. Capacity and {@link #isValid} depend only on fixed slot limits.
 * Out-of-range indexes do not throw: reads return empty, and insertion and extraction return 0
 */
public abstract class ResourceStackTypedHandler<R extends Resource> implements ResourceHandler<@NotNull R>
{
    private final StackHandler handlerStorage;
    private final Identifier typeId;
    private final R emptyResource;
    private final long emptySlotCapacity;

    protected ResourceStackTypedHandler(StackHandler handlerStorage, Identifier typeId, R emptyResource, long emptySlotCapacity)
    {
        this.handlerStorage = handlerStorage;
        this.typeId = typeId;
        this.emptyResource = emptyResource;
        this.emptySlotCapacity = emptySlotCapacity;
    }

    protected abstract IStackKey<?> toKey(R resource);

    /**
     * Resource corresponding to stack; returns an empty resource for a stack of another type
     */
    protected abstract R toResource(Object stack);

    protected abstract boolean matches(Object stack, R resource);

    protected abstract long maxStackSize(R resource);

    private boolean inRange(int index)
    {
        return index >= 0 && index < handlerStorage.getSlots();
    }

    /**
     * Resource of this type in the slot; returns null if out of range, empty, or a different type
     */
    private KeyAmount contentAt(int index)
    {
        if (!inRange(index)) return null;
        KeyAmount content = handlerStorage.getStackBySlot(index);
        return content.isEmpty() || !content.key().getTypeId().equals(typeId) ? null : content;
    }

    /**
     * Prefer the cached stack to avoid copying on every read
     */
    private Object stackOf(KeyAmount content)
    {
        Object cached = handlerStorage.getOutStackByKey(content.key());
        return cached != null ? cached : content.key().copyStack();
    }

    @Override
    public int size()
    {
        return handlerStorage.getSlots();
    }

    @Override
    public R getResource(int index)
    {
        KeyAmount content = contentAt(index);
        return content == null ? emptyResource : toResource(stackOf(content));
    }

    @Override
    public long getAmountAsLong(int index)
    {
        KeyAmount content = contentAt(index);
        return content == null ? 0L : Math.max(0L, content.amount());
    }

    @Override
    public long getCapacityAsLong(int index, R resource)
    {
        if (!inRange(index)) return 0L;
        if (!resource.isEmpty() && !isValid(index, resource)) return 0L;

        long byType = resource.isEmpty() ? emptySlotCapacity : maxStackSize(resource);
        return Math.max(0L, Math.min(byType, handlerStorage.getSlotCapacity(index)));
    }

    @Override
    public boolean isValid(int index, R resource)
    {
        TransferPreconditions.checkNonEmpty(resource);
        return inRange(index) && handlerStorage.isStackValid(index, toKey(resource));
    }

    @Override
    public int insert(int index, R resource, int amount, @NotNull TransactionContext transaction)
    {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        if (amount == 0 || !inRange(index)) return 0;

        IStackKey<?> key = toKey(resource);
        if (handlerStorage.insert(index, key, amount, true).amount() >= amount) return 0;

        handlerStorage.recordSlot(index, transaction);
        KeyAmount left = handlerStorage.insert(index, key, amount, false);
        return BDMath.clampLongToInt(Math.max(0L, amount - left.amount()));
    }

    /**
     * Merge into existing resources of the same type before using empty slots
     */
    @Override
    public int insert(R resource, int amount, @NotNull TransactionContext transaction)
    {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);

        int inserted = 0;
        int firstEmpty = size();
        for (int index = 0; index < size() && inserted < amount; index++)
        {
            if (!handlerStorage.getStackBySlot(index).isEmpty())
                inserted += insert(index, resource, amount - inserted, transaction);
            else if (firstEmpty == size())
                firstEmpty = index;
        }
        for (int index = firstEmpty; index < size() && inserted < amount; index++)
        {
            if (handlerStorage.getStackBySlot(index).isEmpty())
                inserted += insert(index, resource, amount - inserted, transaction);
        }
        return inserted;
    }

    @Override
    public int extract(int index, R resource, int amount, @NotNull TransactionContext transaction)
    {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        if (amount == 0) return 0;

        KeyAmount content = contentAt(index);
        if (content == null || !matches(stackOf(content), resource)) return 0;
        if (handlerStorage.extract(index, amount, true).amount() <= 0L) return 0;

        handlerStorage.recordSlot(index, transaction);
        KeyAmount taken = handlerStorage.extract(index, amount, false);
        return BDMath.clampLongToInt(Math.max(0L, taken.amount()));
    }
}
