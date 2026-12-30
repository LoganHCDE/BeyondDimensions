package com.wintercogs.beyonddimensions.api.capability.helper.ordered;

import com.wintercogs.beyonddimensions.api.storage.handler.impl.StackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey;
import com.wintercogs.beyonddimensions.util.BDMath;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.NotNull;

/**
 * Fluid view of {@link StackHandler}. Tank indices are storage slot numbers; see {@link ItemStackTypedHandler} for rules.
 */
public class FluidStackTypedHandler implements IFluidHandler
{
    private static final long TANK_CAPACITY = 64000L;

    private final StackHandler handlerStorage;

    public FluidStackTypedHandler(StackHandler handlerStorage)
    {
        this.handlerStorage = handlerStorage;
    }

    private boolean inRange(int tank)
    {
        return tank >= 0 && tank < handlerStorage.getSlots();
    }

    @Override
    public int getTanks()
    {
        return handlerStorage.getSlots();
    }

    @Override
    public @NotNull FluidStack getFluidInTank(int tank)
    {
        if (!inRange(tank)) return FluidStack.EMPTY;
        KeyAmount content = handlerStorage.getStackBySlot(tank);
        return !content.isEmpty() && content.key() instanceof FluidStackKey fluid && fluid.canRepresentInForge()
                ? fluid.copyStackWithCount(content.amount()) : FluidStack.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank)
    {
        return inRange(tank) ? BDMath.clampLongToInt(Math.min(TANK_CAPACITY, handlerStorage.getSlotCapacity(tank))) : 0;
    }

    @Override
    public boolean isFluidValid(int tank, @NotNull FluidStack stack)
    {
        return !stack.isEmpty() && inRange(tank) && handlerStorage.isStackValid(tank, new FluidStackKey(stack));
    }

    @Override
    public int fill(FluidStack resource, @NotNull FluidAction action)
    {
        if (resource.isEmpty()) return 0;
        int amount = resource.getAmount();
        long left = handlerStorage.insert(new FluidStackKey(resource), amount, action.simulate()).amount();
        return amount - BDMath.clampLongToInt(left);
    }

    @Override
    public @NotNull FluidStack drain(FluidStack resource, @NotNull FluidAction action)
    {
        return resource.isEmpty() ? FluidStack.EMPTY : drain(new FluidStackKey(resource), resource.getAmount(), action);
    }

    /**
     * When no fluid is specified, extract the type in the first slot containing fluid.
     */
    @Override
    public @NotNull FluidStack drain(int maxDrain, @NotNull FluidAction action)
    {
        if (maxDrain <= 0) return FluidStack.EMPTY;
        for (int tank = 0; tank < getTanks(); tank++)
        {
            KeyAmount content = handlerStorage.getStackBySlot(tank);
            if (!content.isEmpty() && content.key() instanceof FluidStackKey fluid && fluid.canRepresentInForge())
                return drain(fluid, maxDrain, action);
        }
        return FluidStack.EMPTY;
    }

    private FluidStack drain(FluidStackKey key, int amount, FluidAction action)
    {
        KeyAmount taken = handlerStorage.extract(key, amount, action.simulate(), false);
        return taken.isEmpty() ? FluidStack.EMPTY : key.copyStackWithCount(taken.amount());
    }
}
