package com.wintercogs.beyonddimensions.api.capability.helper.wrapper;

import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey;
import com.wintercogs.beyonddimensions.platform.FluidStack;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.minecraft.resources.Identifier;

public class FluidHandlerWrapper extends ResourceStorageWrapper<FluidVariant, FluidStack>
{
    @SuppressWarnings("unchecked")
    public FluidHandlerWrapper(Object storage)
    {
        super((Storage<FluidVariant>) storage, FluidStack.DROPLETS);
    }

    @Override
    public Identifier getTypeId()
    {
        return FluidStackKey.ID;
    }

    @Override
    protected FluidVariant variantOf(FluidStack stack)
    {
        return stack.getVariant();
    }

    @Override
    protected long countOf(FluidStack stack)
    {
        return stack == null ? 0L : stack.getAmount();
    }

    @Override
    protected FluidStack stackOf(FluidVariant variant, int amount)
    {
        return new FluidStack(variant, amount);
    }

    @Override
    protected FluidStack emptyStack()
    {
        return FluidStack.EMPTY;
    }
}
