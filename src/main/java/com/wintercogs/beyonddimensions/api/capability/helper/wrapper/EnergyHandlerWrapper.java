package com.wintercogs.beyonddimensions.api.capability.helper.wrapper;

import com.wintercogs.beyonddimensions.api.storage.key.impl.EnergyStackKey;
import com.wintercogs.beyonddimensions.api.longtype.EnergyType;
import com.wintercogs.beyonddimensions.util.BDMath;
import net.minecraft.resources.Identifier;
import net.minecraftforge.energy.IEnergyStorage;

public class EnergyHandlerWrapper implements IStackHandlerWrapper<EnergyType>
{
    private final IEnergyStorage energyStorage;

    public EnergyHandlerWrapper(Object energyStorage)
    {
        this.energyStorage = (IEnergyStorage) energyStorage;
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
        return new EnergyType(slot == 0 ? energyStorage.getEnergyStored() : 0);
    }

    @Override
    public long getCapacity(int slot)
    {
        return slot == 0 ? energyStorage.getMaxEnergyStored() : 0L;
    }

    @Override
    public boolean isStackValid(int slot, EnergyType stack)
    {
        return true;
    }

    @Override
    public long insert(int slot, EnergyType stack, boolean sim)
    {
        if (stack == null) return 0L;
        return slot == 0 ? insert(stack, sim) : Math.max(0L, stack.getStackCount());
    }

    @Override
    public long insert(EnergyType stack, boolean sim)
    {
        long amount = stack == null ? 0L : Math.max(0L, stack.getStackCount());
        if (amount == 0L) return 0L;
        return Math.max(0L, amount - energyStorage.receiveEnergy(BDMath.clampLongToInt(amount), sim));
    }

    @Override
    public long extract(int slot, long amount, boolean sim)
    {
        if (slot != 0 || amount <= 0L) return 0L;
        return Math.max(0L, energyStorage.extractEnergy(BDMath.clampLongToInt(amount), sim));
    }

    @Override
    public long extract(EnergyType stack, boolean sim)
    {
        return stack == null ? 0L : extract(0, stack.getStackCount(), sim);
    }
}
