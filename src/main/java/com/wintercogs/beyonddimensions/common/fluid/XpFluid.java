package com.wintercogs.beyonddimensions.common.fluid;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.LiquidBlock;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;

import java.util.function.Supplier;

/**
 * Liquid XP. Since 26.4, source and flowing are states of the same fluid.
 */
public class XpFluid extends BaseFlowingFluid
{
    public XpFluid(Properties properties, Supplier<? extends LiquidBlock> block)
    {
        super(properties, block);
    }

    // Same push as water.
    @Override
    public double getFlowScale(Level level)
    {
        return 0.014D;
    }

    @Override
    protected int getDropOff(LevelReader level)
    {
        return 2;
    }
}
