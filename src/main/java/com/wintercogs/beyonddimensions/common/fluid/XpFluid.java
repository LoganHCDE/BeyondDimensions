package com.wintercogs.beyonddimensions.common.fluid;

import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.ForgeFlowingFluid;
import net.minecraft.world.level.Level;


/**
 * Liquid XP. Since 26.4, source and flowing are states of the same fluid.
 */
public class XpFluid extends ForgeFlowingFluid
{
    public XpFluid(Fluid.Properties fluidProperties, Properties properties)
    {
        super(fluidProperties, properties.levelDecreasePerBlock(2));
    }

    // Same push as water.
    @Override
    public double getFlowScale(Level level)
    {
        return 0.014D;
    }
}
