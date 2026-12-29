package com.wintercogs.beyonddimensions.api.capability.helper.unordered;

import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EnergyStackKey;
import com.wintercogs.beyonddimensions.util.BDMath;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jetbrains.annotations.NotNull;

public class EnergyUnifiedStorageHandler implements EnergyHandler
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
    public long getAmountAsLong()
    {
        return Math.max(0L, storage.getStackByKey(EnergyStackKey.INSTANCE).amount());
    }

    @Override
    public long getCapacityAsLong()
    {
        return Math.max(0L, storage.getSlotCapacity(0));
    }

    @Override
    public int insert(int amount, @NotNull TransactionContext transaction)
    {
        TransferPreconditions.checkNonNegative(amount);
        if (amount == 0 || !receives) return 0;
        return BDMath.clampLongToInt(storage.insert(EnergyStackKey.INSTANCE, amount, transaction));
    }

    @Override
    public int extract(int amount, @NotNull TransactionContext transaction)
    {
        TransferPreconditions.checkNonNegative(amount);
        if (amount == 0 || !extracts) return 0;
        return BDMath.clampLongToInt(storage.extract(EnergyStackKey.INSTANCE, amount, transaction));
    }
}
