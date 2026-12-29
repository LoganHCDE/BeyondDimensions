package com.wintercogs.beyonddimensions.api.capability.helper.unordered;

import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey;
import com.wintercogs.beyonddimensions.platform.FluidStack;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;

/**
 * Fluid view of {@link UnifiedStorage}; see {@link ResourceUnifiedStorageHandler} for the rules
 */
public class FluidUnifiedStorageHandler extends ResourceUnifiedStorageHandler<FluidVariant>
{
    public FluidUnifiedStorageHandler(UnifiedStorage storage)
    {
        super(storage, FluidStackKey.ID, FluidVariant.blank(), FluidStack.DROPLETS);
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
}
