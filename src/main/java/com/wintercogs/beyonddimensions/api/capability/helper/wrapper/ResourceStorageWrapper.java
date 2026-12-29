package com.wintercogs.beyonddimensions.api.capability.helper.wrapper;

import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.TransferVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;

import java.util.ArrayList;
import java.util.List;

/**
 * Wrapper for another mod's {@link Storage}. Storage without fixed slots uses its contents at first access as slots: views may become invalid or change resources after content changes,
 * so only the types and amounts are recorded, and transfers insert or extract by type. Use the wrapper for one operation only; do not retain it.
 */
abstract class ResourceStorageWrapper<V extends TransferVariant<?>, T> implements IStackHandlerWrapper<T>
{
    private final Storage<V> storage;
    // External units per internal unit: 1 for items, 81 droplets per 1 mB for fluids.
    private final long unit;
    private List<Content<V>> contents;

    ResourceStorageWrapper(Storage<V> storage, long unit)
    {
        this.storage = storage;
        this.unit = unit;
    }

    protected abstract V variantOf(T stack);

    /**
     * Stack amount, or 0 for an empty stack
     */
    protected abstract long countOf(T stack);

    protected abstract T stackOf(V variant, int amount);

    protected abstract T emptyStack();

    @Override
    public int getSlots()
    {
        if (storage instanceof SlottedStorage<V> slotted)
            return slotted.getSlotCount();
        if (contents == null)
        {
            contents = new ArrayList<>();
            for (StorageView<V> view : storage)
                contents.add(Content.of(view));
        }
        return contents.size();
    }

    // Current content of a slot; for storage without fixed slots, content at first access.
    private Content<V> content(int slot)
    {
        if (slot < 0 || slot >= getSlots()) return null;
        return storage instanceof SlottedStorage<V> slotted ? Content.of(slotted.getSlot(slot)) : contents.get(slot);
    }

    private record Content<V>(V variant, boolean blank, long amount, long capacity)
    {
        static <V> Content<V> of(StorageView<V> view)
        {
            return new Content<>(view.getResource(), view.isResourceBlank(), view.getAmount(), view.getCapacity());
        }
    }

    @Override
    public T getStackInSlot(int slot)
    {
        Content<V> content = content(slot);
        if (content == null || content.blank()) return emptyStack();
        long amount = content.amount() / unit;
        return amount <= 0L ? emptyStack() : stackOf(content.variant(), (int) Math.min(amount, Integer.MAX_VALUE));
    }

    @Override
    public long getCapacity(int slot)
    {
        Content<V> content = content(slot);
        return content == null ? 0L : Math.max(0L, content.capacity() / unit);
    }

    @Override
    public boolean isStackValid(int slot, T stack)
    {
        return content(slot) != null && countOf(stack) > 0L && storage.supportsInsertion();
    }

    @Override
    public long insert(int slot, T stack, TransactionContext transaction)
    {
        long request = countOf(stack);
        if (request <= 0L) return 0L;
        // The slot may have just disappeared: nothing was inserted, so return everything
        if (content(slot) == null) return request;
        Storage<V> target = storage instanceof SlottedStorage<V> slotted ? slotted.getSlot(slot) : storage;
        return request - whole(request, transaction, (amount, nested) -> target.insert(variantOf(stack), amount, nested));
    }

    @Override
    public long insert(T stack, TransactionContext transaction)
    {
        long request = countOf(stack);
        if (request <= 0L) return 0L;
        return request - whole(request, transaction, (amount, nested) -> storage.insert(variantOf(stack), amount, nested));
    }

    @Override
    public long extract(int slot, long amount, TransactionContext transaction)
    {
        Content<V> content = content(slot);
        if (content == null || amount <= 0L || content.blank()) return 0L;
        Storage<V> source = storage instanceof SlottedStorage<V> slotted ? slotted.getSlot(slot) : storage;
        return whole(amount, transaction, (request, nested) -> source.extract(content.variant(), request, nested));
    }

    @Override
    public long extract(T stack, TransactionContext transaction)
    {
        long request = countOf(stack);
        if (request <= 0L) return 0L;
        return whole(request, transaction, (amount, nested) -> storage.extract(variantOf(stack), amount, nested));
    }

    private interface Operation
    {
        long run(long amount, TransactionContext transaction);
    }

    /**
     * Transfer only whole internal units. If the other side returns a remainder, roll back and retry with the remainder removed.
     *
     * @param amount amount in internal units
     * @return amount actually transferred in internal units
     */
    private long whole(long amount, TransactionContext transaction, Operation operation)
    {
        long request = Math.min(amount, Long.MAX_VALUE / unit);
        while (request > 0L)
        {
            try (Transaction nested = Transaction.openNested(transaction))
            {
                long moved = operation.run(request * unit, nested);
                if (moved % unit == 0L)
                {
                    nested.commit();
                    return Math.max(0L, moved / unit);
                }
                // moved is less than the requested amount, so removing the remainder always makes it smaller.
                request = moved / unit;
            }
        }
        return 0L;
    }
}
