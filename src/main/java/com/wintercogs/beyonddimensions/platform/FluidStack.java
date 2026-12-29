package com.wintercogs.beyonddimensions.platform;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * A fluid amount in mB. Convert to Fabric droplets only for external exchange, so saves match other loaders.
 */
public final class FluidStack
{
    /**
     * Droplets per mB
     */
    public static final long DROPLETS = 81L;
    public static final int BUCKET_VOLUME = 1000;
    public static final FluidStack EMPTY = new FluidStack(FluidVariant.blank(), 0);

    private final FluidVariant variant;
    private int amount;

    public FluidStack(FluidVariant variant, int amount)
    {
        this.variant = variant;
        this.amount = amount;
    }

    public FluidStack(Fluid fluid, int amount)
    {
        this(FluidVariant.of(fluid), amount);
    }

    public FluidStack(Holder<Fluid> fluid, int amount)
    {
        this(fluid.value(), amount);
    }

    public FluidStack(Holder<Fluid> fluid, int amount, DataComponentPatch components)
    {
        this(FluidVariant.of(fluid.value(), components), amount);
    }

    public FluidVariant getVariant()
    {
        return variant;
    }

    public Fluid getFluid()
    {
        return isEmpty() ? Fluids.EMPTY : variant.getFluid();
    }

    public DataComponentPatch getComponentsPatch()
    {
        return isEmpty() ? DataComponentPatch.EMPTY : variant.getComponentsPatch();
    }

    public int getAmount()
    {
        return isEmpty() ? 0 : amount;
    }

    public void setAmount(int amount)
    {
        if (this == EMPTY)
            throw new IllegalStateException("The empty fluid stack cannot be changed");
        this.amount = amount;
    }

    public boolean isEmpty()
    {
        return variant.isBlank() || amount <= 0;
    }

    public Component getHoverName()
    {
        return FluidVariantAttributes.getName(variant);
    }

    @Override
    public String toString()
    {
        return amount + " mB " + variant;
    }
}
