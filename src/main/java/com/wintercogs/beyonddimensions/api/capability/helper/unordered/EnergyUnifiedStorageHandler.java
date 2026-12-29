package com.wintercogs.beyonddimensions.api.capability.helper.unordered;

import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EnergyStackKey;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import org.jetbrains.annotations.NotNull;
import team.reborn.energy.api.EnergyStorage;

public class EnergyUnifiedStorageHandler implements EnergyStorage
{
    private final UnifiedStorage storage;
    private final boolean receives;
    private final boolean extracts;

    public EnergyUnifiedStorageHandler(UnifiedStorage storage)
    {
        this(storage, true, true);
    }

    /**
     * @param receives whether energy can be inserted into the network
     * @param extracts whether energy can be extracted from the network
     */
    public EnergyUnifiedStorageHandler(UnifiedStorage storage, boolean receives, boolean extracts)
    {
        this.storage = storage;
        this.receives = receives;
        this.extracts = extracts;
    }

    @Override
    public boolean supportsInsertion()
    {
        return receives;
    }

    @Override
    public boolean supportsExtraction()
    {
        return extracts;
    }

    @Override
    public long getAmount()
    {
        return Math.max(0L, storage.getStackByKey(EnergyStackKey.INSTANCE).amount());
    }

    @Override
    public long getCapacity()
    {
        return Math.max(0L, storage.getSlotCapacity(0));
    }

    @Override
    public long insert(long maxAmount, @NotNull TransactionContext transaction)
    {
        StoragePreconditions.notNegative(maxAmount);
        return maxAmount == 0L || !receives ? 0L : storage.insert(EnergyStackKey.INSTANCE, maxAmount, transaction);
    }

    @Override
    public long extract(long maxAmount, @NotNull TransactionContext transaction)
    {
        StoragePreconditions.notNegative(maxAmount);
        return maxAmount == 0L || !extracts ? 0L : storage.extract(EnergyStackKey.INSTANCE, maxAmount, transaction);
    }
}
