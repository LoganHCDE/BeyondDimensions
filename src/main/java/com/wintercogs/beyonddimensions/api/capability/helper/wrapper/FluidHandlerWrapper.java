package com.wintercogs.beyonddimensions.api.capability.helper.wrapper;

import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;

import java.util.Optional;

public class FluidHandlerWrapper implements IStackHandlerWrapper<FluidStack>
{
    private final IFluidHandler fluidHandler;

    public FluidHandlerWrapper(Object fluidHandler)
    {
        this.fluidHandler = (IFluidHandler) fluidHandler;
    }

    private boolean inRange(int slot)
    {
        return slot >= 0 && slot < fluidHandler.getTanks();
    }

    private static FluidAction action(boolean sim)
    {
        return sim ? FluidAction.SIMULATE : FluidAction.EXECUTE;
    }

    @Override
    public Identifier getTypeId()
    {
        return FluidStackKey.ID;
    }

    @Override
    public int getSlots()
    {
        return Math.max(0, fluidHandler.getTanks());
    }

    @Override
    public FluidStack getStackInSlot(int slot)
    {
        return inRange(slot) ? fluidHandler.getFluidInTank(slot) : FluidStack.EMPTY;
    }

    @Override
    public long getCapacity(int slot)
    {
        return inRange(slot) ? Math.max(0L, fluidHandler.getTankCapacity(slot)) : 0L;
    }

    @Override
    public boolean isStackValid(int slot, FluidStack stack)
    {
        return stack != null && !stack.isEmpty() && inRange(slot) && fluidHandler.isFluidValid(slot, stack);
    }

    // IFluidHandler cannot specify which tank to fill.
    @Override
    public long insert(int slot, FluidStack stack, boolean sim)
    {
        if (stack == null || stack.isEmpty()) return 0L;
        return inRange(slot) ? insert(stack, sim) : stack.getAmount();
    }

    @Override
    public long insert(FluidStack stack, boolean sim)
    {
        if (stack == null || stack.isEmpty()) return 0L;
        int amount = stack.getAmount();
        return Math.max(0L, (long) amount - fluidHandler.fill(stack, action(sim)));
    }

    @Override
    public long extract(int slot, long amount, boolean sim)
    {
        if (!inRange(slot) || amount <= 0L) return 0L;
        FluidStack content = fluidHandler.getFluidInTank(slot);
        return content.isEmpty() ? 0L : extract(new FluidStack(content, (int) Math.min(amount, Integer.MAX_VALUE)), sim);
    }

    @Override
    public long extract(FluidStack stack, boolean sim)
    {
        if (stack == null || stack.isEmpty()) return 0L;
        return fluidHandler.drain(stack, action(sim)).getAmount();
    }

    @Override
    public Optional<ItemStack> getContainer()
    {
        return fluidHandler instanceof IFluidHandlerItem item ? Optional.of(item.getContainer()) : Optional.empty();
    }
}
