package com.wintercogs.beyonddimensions.api.capability.helper.ordered;

import com.wintercogs.beyonddimensions.api.storage.handler.impl.StackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EmptyStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EnergyStackKey;
import com.wintercogs.beyonddimensions.util.BDMath;
import net.minecraftforge.energy.IEnergyStorage;

/**
 * Expose energy in {@link StackHandler} as {@link IEnergyStorage}.
 */
public class EnergyStackTypedHandler implements IEnergyStorage
{
    private final StackHandler handlerStorage;

    public EnergyStackTypedHandler(StackHandler handlerStorage)
    {
        this.handlerStorage = handlerStorage;
    }

    @Override
    public int getEnergyStored()
    {
        return BDMath.clampLongToInt(stored());
    }

    @Override
    public int getMaxEnergyStored()
    {
        return BDMath.clampLongToInt(capacity());
    }

    private long stored()
    {
        return handlerStorage.getBucket(EnergyStackKey.ID)
                .map(bucket -> {
                    long sum = 0L;
                    int n = bucket.size();
                    for (int i = 0; i < n; i++)
                    {
                        int slot = bucket.get(i);
                        long amt = handlerStorage.getStackBySlot(slot).amount();
                        if (amt <= 0L) continue;

                        long remain = Long.MAX_VALUE - sum;
                        if (amt >= remain)
                        {
                            return Long.MAX_VALUE;
                        }
                        sum += amt;
                    }
                    return sum;
                })
                .orElse(0L);
    }

    private long capacity()
    {
        long sum = 0L;
        long perSlotByType = EnergyStackKey.INSTANCE.getVanillaMaxStackSize();

        var energyBucketOpt = handlerStorage.getBucket(EnergyStackKey.ID);
        if (energyBucketOpt.isPresent())
        {
            var bucket = energyBucketOpt.get();
            for (int i = 0; i < bucket.size(); i++)
            {
                int slot = bucket.get(i);
                long cap = Math.max(0L, Math.min(perSlotByType, handlerStorage.getSlotCapacity(slot)));
                long remain = Long.MAX_VALUE - sum;
                if (cap >= remain) return Long.MAX_VALUE;
                sum += cap;
            }
        }

        var emptyBucketOpt = handlerStorage.getBucket(EmptyStackKey.INSTANCE);
        if (emptyBucketOpt.isPresent())
        {
            var bucket = emptyBucketOpt.get();
            for (int i = 0; i < bucket.size(); i++)
            {
                int slot = bucket.get(i);
                long cap = Math.max(0L, Math.min(perSlotByType, handlerStorage.getSlotCapacity(slot)));
                long remain = Long.MAX_VALUE - sum;
                if (cap >= remain) return Long.MAX_VALUE;
                sum += cap;
            }
        }

        return sum;
    }

    // Storage merges into existing energy first, then uses empty slots.
    @Override
    public int receiveEnergy(int maxReceive, boolean simulate)
    {
        if (maxReceive <= 0) return 0;
        return maxReceive - BDMath.clampLongToInt(handlerStorage.insert(EnergyStackKey.INSTANCE, maxReceive, simulate).amount());
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate)
    {
        if (maxExtract <= 0) return 0;
        return BDMath.clampLongToInt(handlerStorage.extract(EnergyStackKey.INSTANCE, maxExtract, simulate, false).amount());
    }

    @Override
    public boolean canExtract()
    {
        return handlerStorage.allowsOutput();
    }

    @Override
    public boolean canReceive()
    {
        return handlerStorage.allowsInput();
    }
}
