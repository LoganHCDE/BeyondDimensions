package com.wintercogs.beyonddimensions.api.capability.helper.wrapper;

import com.wintercogs.beyonddimensions.api.longtype.EnergyType;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EnergyStackKey;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.resources.Identifier;
import team.reborn.energy.api.EnergyStorage;

/**
 * Wrapper for another mod's energy storage with one slot; 1 E is treated as 1 FE
 */
public class EnergyHandlerWrapper implements IStackHandlerWrapper<EnergyType>
{
    private final EnergyStorage storage;

    public EnergyHandlerWrapper(Object storage)
    {
        this.storage = (EnergyStorage) storage;
    }

    private static long countOf(EnergyType stack)
    {
        return stack == null ? 0L : Math.max(0L, stack.getStackCount());
    }

    @Override
    public Identifier getTypeId()
    {
        return EnergyStackKey.ID;
    }

    @Override
    public int getSlots()
    {
        return 1;
    }

    @Override
    public EnergyType getStackInSlot(int slot)
    {
        return new EnergyType(slot == 0 ? storage.getAmount() : 0L);
    }

    @Override
    public long getCapacity(int slot)
    {
        return slot == 0 ? storage.getCapacity() : 0L;
    }

    @Override
    public boolean isStackValid(int slot, EnergyType stack)
    {
        return slot == 0 && storage.supportsInsertion();
    }

    @Override
    public long insert(int slot, EnergyType stack, TransactionContext transaction)
    {
        return slot == 0 ? insert(stack, transaction) : countOf(stack);
    }

    @Override
    public long insert(EnergyType stack, TransactionContext transaction)
    {
        long amount = countOf(stack);
        return amount == 0L ? 0L : Math.max(0L, amount - storage.insert(amount, transaction));
    }

    @Override
    public long extract(int slot, long amount, TransactionContext transaction)
    {
        return slot != 0 || amount <= 0L ? 0L : Math.max(0L, storage.extract(amount, transaction));
    }

    @Override
    public long extract(EnergyType stack, TransactionContext transaction)
    {
        return extract(0, countOf(stack), transaction);
    }
}
