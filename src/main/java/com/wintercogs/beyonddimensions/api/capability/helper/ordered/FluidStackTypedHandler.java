package com.wintercogs.beyonddimensions.api.capability.helper.ordered;

import com.wintercogs.beyonddimensions.api.storage.handler.impl.StackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey;
import com.wintercogs.beyonddimensions.platform.FluidStack;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;

/**
 * Fluid view of a {@link StackHandler}; see {@link ResourceStackTypedHandler} for the rules
 */
public class FluidStackTypedHandler extends ResourceStackTypedHandler<FluidVariant>
{
    public FluidStackTypedHandler(StackHandler handlerStorage)
    {
        super(handlerStorage, FluidStackKey.ID, FluidVariant.blank(), 64000L, FluidStack.DROPLETS);
    }

    @Override
    protected FluidStackKey toKey(FluidVariant variant)
    {
        return new FluidStackKey(new FluidStack(variant, 1));
    }

    @Override
    protected FluidVariant toVariant(Object stack)
    {
        return stack instanceof FluidStack fluid && !fluid.isEmpty() ? fluid.getVariant() : FluidVariant.blank();
    }

    @Override
    protected long maxStackSize(FluidVariant variant)
    {
        return toKey(variant).getVanillaMaxStackSize();
    }
}
