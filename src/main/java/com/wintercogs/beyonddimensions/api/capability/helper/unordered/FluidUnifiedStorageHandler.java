package com.wintercogs.beyonddimensions.api.capability.helper.unordered;

import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey;
import com.wintercogs.beyonddimensions.util.BDMath;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.NotNull;

/**
 * Fluid view of {@link UnifiedStorage}; see {@link ItemUnifiedStorageHandler} for rules.
 */
public class FluidUnifiedStorageHandler implements IFluidHandler
{
    private final UnifiedStorage storage;

    public FluidUnifiedStorageHandler(UnifiedStorage storage)
    {
        this.storage = storage;
    }

    private FluidStackKey keyAt(int tank)
    {
        if (tank < 0) return null;
        IStackKey<?> key = storage.getBucket(FluidStackKey.ID)
                .map(bucket -> tank < bucket.size() ? bucket.get(tank) : null)
                .orElse(null);
        return key instanceof FluidStackKey fluid && fluid.canRepresentInForge() ? fluid : null;
    }

    @Override
    public int getTanks()
    {
        int kinds = storage.getBucket(FluidStackKey.ID).map(UnifiedStorage.TypeBucket::size).orElse(0);
        return storage.isFullSlotsSize() ? kinds : kinds + 1;
    }

    @Override
    public @NotNull FluidStack getFluidInTank(int tank)
    {
        FluidStackKey key = keyAt(tank);
        if (key == null || !(storage.getOutStackByKey(key) instanceof FluidStack stack) || stack.isEmpty()) return FluidStack.EMPTY;
        int amount = BDMath.clampLongToInt(storage.getStackByKey(key).amount());
        if (amount <= 0) return FluidStack.EMPTY;
        stack.setAmount(amount);
        return stack;
    }

    @Override
    public int getTankCapacity(int tank)
    {
        return BDMath.clampLongToInt(storage.getSlotCapacity(0));
    }

    @Override
    public boolean isFluidValid(int tank, @NotNull FluidStack stack)
    {
        return !stack.isEmpty();
    }

    @Override
    public int fill(FluidStack resource, @NotNull FluidAction action)
    {
        if (resource.isEmpty()) return 0;
        int amount = resource.getAmount();
        return amount - BDMath.clampLongToInt(storage.insert(new FluidStackKey(resource), amount, action.simulate()).amount());
    }

    @Override
    public @NotNull FluidStack drain(FluidStack resource, @NotNull FluidAction action)
    {
        return resource.isEmpty() ? FluidStack.EMPTY : drain(new FluidStackKey(resource), resource.getAmount(), action);
    }

    @Override
    public @NotNull FluidStack drain(int maxDrain, @NotNull FluidAction action)
    {
        if (maxDrain <= 0) return FluidStack.EMPTY;
        int tanks = getTanks();
        for (int tank = 0; tank < tanks; tank++)
        {
            FluidStackKey key = keyAt(tank);
            if (key != null)
                return drain(key, maxDrain, action);
        }
        return FluidStack.EMPTY;
    }

    private FluidStack drain(FluidStackKey key, int amount, FluidAction action)
    {
        KeyAmount taken = storage.extract(key, amount, action.simulate(), false);
        return taken.isEmpty() ? FluidStack.EMPTY : key.copyStackWithCount(taken.amount());
    }
}
