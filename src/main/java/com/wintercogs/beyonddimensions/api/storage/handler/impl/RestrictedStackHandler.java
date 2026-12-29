package com.wintercogs.beyonddimensions.api.storage.handler.impl;

import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EmptyStackKey;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * A view of another {@link StackHandler}: forwards reads and can forbid insertion or extraction for side-based block capability restrictions.
 * Stores nothing itself. Every public StackHandler method must be forwarded here, including newly added methods.
 */
public class RestrictedStackHandler extends StackHandler
{
    private final StackHandler delegate;
    private final boolean allowsInput;
    private final boolean allowsOutput;

    public RestrictedStackHandler(StackHandler delegate, boolean allowsInput, boolean allowsOutput)
    {
        super(0);
        this.delegate = delegate;
        this.allowsInput = allowsInput;
        this.allowsOutput = allowsOutput;
    }

    // Direct modification bypasses insertion and extraction restrictions, so forward only when both are allowed
    private boolean unrestricted()
    {
        return allowsInput && allowsOutput;
    }

    private static KeyAmount refused(@Nullable IStackKey<?> key, long amount)
    {
        return key == null || key == EmptyStackKey.INSTANCE || amount <= 0L
                ? new KeyAmount(EmptyStackKey.INSTANCE, 0L)
                : new KeyAmount(key, amount);
    }

    @Override
    public Optional<SlotBucket> getBucket(Identifier typeId)
    {
        return delegate.getBucket(typeId);
    }

    @Override
    public Optional<SlotBucket> getBucket(IStackKey<?> key)
    {
        return delegate.getBucket(key);
    }

    @Override
    public List<KeyAmount> getStorage()
    {
        return delegate.getStorage();
    }

    @Override
    public void onChange()
    {
        delegate.onChange();
    }

    @Override
    public int getSlots()
    {
        return delegate.getSlots();
    }

    @Override
    public void clearStorage()
    {
        if (unrestricted())
            delegate.clearStorage();
    }

    @Override
    public @NotNull KeyAmount getStackBySlot(int slot)
    {
        return delegate.getStackBySlot(slot);
    }

    @Override
    public @NotNull KeyAmount getStackByKey(IStackKey<?> key)
    {
        return delegate.getStackByKey(key);
    }

    @Override
    public boolean hasStack(IStackKey<?> key)
    {
        return delegate.hasStack(key);
    }

    @Override
    public void setStackDirectly(int slot, IStackKey<?> key, long amount)
    {
        if (unrestricted())
            delegate.setStackDirectly(slot, key, amount);
    }

    @Override
    public void addStackDirectly(IStackKey<?> key, long amount)
    {
        if (unrestricted())
            delegate.addStackDirectly(key, amount);
    }

    @Override
    public @NotNull KeyAmount insert(int slot, IStackKey<?> key, long amount, boolean simulate)
    {
        return allowsInput ? delegate.insert(slot, key, amount, simulate) : refused(key, amount);
    }

    @Override
    public @NotNull KeyAmount insert(IStackKey<?> key, long amount, boolean simulate)
    {
        return allowsInput ? delegate.insert(key, amount, simulate) : refused(key, amount);
    }

    @Override
    public @NotNull KeyAmount extract(int slot, long count, boolean simulate)
    {
        return allowsOutput ? delegate.extract(slot, count, simulate) : new KeyAmount(EmptyStackKey.INSTANCE, 0L);
    }

    @Override
    public @NotNull KeyAmount extract(IStackKey<?> key, long amount, boolean simulate, boolean fuzzy)
    {
        return allowsOutput ? delegate.extract(key, amount, simulate, fuzzy) : new KeyAmount(EmptyStackKey.INSTANCE, 0L);
    }

    @Override
    public long getSlotCapacity(int slot)
    {
        return delegate.getSlotCapacity(slot);
    }

    @Override
    public boolean isStackValid(int slot, IStackKey<?> key)
    {
        return allowsInput && delegate.isStackValid(slot, key);
    }

    @Override
    public boolean isEmpty()
    {
        return delegate.isEmpty();
    }

    @Override
    public CompoundTag serializeNBT(HolderGetter.Provider provider)
    {
        return delegate.serializeNBT(provider);
    }

    @Override
    public void deserializeNBT(HolderGetter.Provider provider, CompoundTag tag)
    {
        if (unrestricted())
            delegate.deserializeNBT(provider, tag);
    }

    @Override
    public void recordSlot(int slot, TransactionContext transaction)
    {
        delegate.recordSlot(slot, transaction);
    }

    @Override
    public @Nullable Object getOutStackByKey(IStackKey<?> key)
    {
        return delegate.getOutStackByKey(key);
    }
}
