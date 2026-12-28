package com.wintercogs.beyonddimensions.common.fluid;

import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.ForgeFlowingFluid;
import net.minecraft.world.level.Level;


/**
 * 经验流体。源与流动从 26.4 起是同一种流体的不同状态
 */
public class XpFluid extends ForgeFlowingFluid
{
    public XpFluid(Fluid.Properties fluidProperties, Properties properties)
    {
        super(fluidProperties, properties.levelDecreasePerBlock(2));
    }

    // 与水的推力相同
    @Override
    public double getFlowScale(Level level)
    {
        return 0.014D;
    }
}
