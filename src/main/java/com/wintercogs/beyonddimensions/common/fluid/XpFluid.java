package com.wintercogs.beyonddimensions.common.fluid;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;

import java.util.function.Supplier;

/**
 * Liquid XP. Since 26.4, source and flowing are states of the same fluid.
 */
public class XpFluid extends FlowingFluid
{
    private final Supplier<? extends LiquidBlock> block;

    public XpFluid(Properties properties, Supplier<? extends LiquidBlock> block)
    {
        super(properties);
        this.block = block;
    }

    @Override
    protected boolean canConvertToSource(ServerLevel level)
    {
        return false;
    }

    @Override
    protected void beforeDestroyingBlock(LevelAccessor level, BlockPos pos, BlockState state)
    {
        Block.dropResources(state, level, pos, state.hasBlockEntity() ? level.getBlockEntity(pos) : null);
    }

    @Override
    protected int getSlopeFindDistance(LevelReader level)
    {
        return 4;
    }

    @Override
    protected boolean canBeReplacedWith(FluidState state, BlockGetter level, BlockPos pos, FluidState other, Direction direction)
    {
        return direction == Direction.DOWN && !other.is(this);
    }

    @Override
    public int getTickDelay(LevelReader level)
    {
        return 5;
    }

    @Override
    protected BlockState createLegacyBlock(FluidState state)
    {
        return block.get().defaultBlockState().setValue(LiquidBlock.LEVEL, getLegacyLevel(state));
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
