package com.wintercogs.beyonddimensions.common.block;

import com.wintercogs.beyonddimensions.common.block.orientation.FacingRule;
import com.wintercogs.beyonddimensions.common.machine.MachineSides;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;

/**
 * A machine block with side configuration: its front faces the player on placement, and side configuration uses it to distinguish front, back, left and right; see {@link MachineSides}.
 * Right-click with a wrench (c:tools/wrench) to rotate orientations that can turn around the front; see {@link FacingRule#turned}.
 */
public abstract class SidedMachineBlock extends BaseMachineBlock
{
    public SidedMachineBlock(Properties properties)
    {
        super(properties);
        registerDefaultState(facingRule().defaultState(stateDefinition.any()));
    }

    /**
     * Allowed front directions, see {@link FacingRule}. Called during block construction, so return only a constant.
     */
    protected FacingRule facingRule()
    {
        return FacingRule.HORIZONTAL;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder)
    {
        facingRule().addProperties(builder);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context)
    {
        return facingRule().placed(defaultBlockState(), context);
    }

    @Override
    public @NotNull BlockState rotate(BlockState state, Rotation rotation)
    {
        return facingRule().rotate(state, rotation);
    }

    @Override
    public @NotNull BlockState mirror(BlockState state, Mirror mirror)
    {
        return facingRule().mirror(state, mirror);
    }

    @Override
    protected @NotNull InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult)
    {
        BlockState turned = stack.is(ConventionalItemTags.WRENCH_TOOLS) ? facingRule().turned(state) : null;
        if (turned == null)
            return super.useItemOn(stack, state, level, pos, player, hand, hitResult);
        if (!level.isClientSide())
            level.setBlockAndUpdate(pos, turned);
        return InteractionResult.SUCCESS;
    }
}
