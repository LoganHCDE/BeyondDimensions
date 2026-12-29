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
 * 其他模组的 {@link Storage} 的包装。没有固定槽位的存储以第一次访问时的内容作为槽位：它的视图在内容变动后可能失效或换成别的资源，
 * 所以只记下当时的种类与数量，搬运时按种类向存储存取。包装只在一次操作里使用，不要长期持有
 */
abstract class ResourceStorageWrapper<V extends TransferVariant<?>, T> implements IStackHandlerWrapper<T>
{
    private final Storage<V> storage;
    // 内部的一个单位合多少对外的单位：物品为 1，流体的 1 mB 合 81 droplet
    private final long unit;
    private List<Content<V>> contents;

    ResourceStorageWrapper(Storage<V> storage, long unit)
    {
        this.storage = storage;
        this.unit = unit;
    }

    protected abstract V variantOf(T stack);

    /**
     * 堆叠的数量；空堆叠为 0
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

    // 一格此刻的内容；没有固定槽位时是第一次访问时的内容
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
        // 槽位可能刚刚消失：什么都没有放入，全部退回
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
     * 只搬运整数个内部单位。对方给出零头时撤销，再按去掉零头的数量重试
     *
     * @param amount 内部单位的数量
     * @return 实际搬运的数量，内部单位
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
                // moved 小于请求的数量，去掉零头后一定变小
                request = moved / unit;
            }
        }
        return 0L;
    }
}
