package com.wintercogs.beyonddimensions.common.block;

import com.wintercogs.beyonddimensions.common.block.entity.NetTerminalBlockEntity;
import com.wintercogs.beyonddimensions.common.block.orientation.FacingRule;
import com.wintercogs.beyonddimensions.common.menu.DimensionsNetMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class NetTerminalBlock extends NetedBlock implements EntityBlock
{
    /**
     * The face the terminal attaches to; the screen faces the opposite direction. When facing up or down, {@link FacingRule#TOP} gives the screen top direction.
     * Terminals in old saves lack this property; their top faces south on load, matching the original appearance.
     */
    public static final EnumProperty<@NotNull Direction> FACING = BlockStateProperties.FACING;

    // Define collision boxes for 6 directions (units: 1/16 block)
    private static final VoxelShape COLLISION_NORTH = Block.box(0, 0, 0, 16, 16, 3);  // North: plate with thickness 4
    private static final VoxelShape COLLISION_SOUTH = Block.box(0, 0, 13, 16, 16, 16); // South
    private static final VoxelShape COLLISION_EAST = Block.box(13, 0, 0, 16, 16, 16);  // East
    private static final VoxelShape COLLISION_WEST = Block.box(0, 0, 0, 3, 16, 16);    // West
    private static final VoxelShape COLLISION_UP = Block.box(0, 13, 0, 16, 16, 16);     // Up
    private static final VoxelShape COLLISION_DOWN = Block.box(0, 0, 0, 16, 3, 16);    // Down

    public NetTerminalBlock(Properties properties)
    {
        super(properties
                .noOcclusion()
                .dynamicShape());
        registerDefaultState(FacingRule.UPRIGHT.defaultState(stateDefinition.any()));
    }

    // Register block state properties
    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder)
    {
        FacingRule.UPRIGHT.addProperties(builder);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rot)
    {
        return FacingRule.UPRIGHT.rotate(state, rot);
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror)
    {
        return FacingRule.UPRIGHT.mirror(state, mirror);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context)
    {
        return getCollisionShape(state, level, pos, context);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context)
    {
        Direction facing = state.getValue(FACING);
        return switch (facing)
        {
            case NORTH -> COLLISION_NORTH;
            case SOUTH -> COLLISION_SOUTH;
            case EAST -> COLLISION_EAST;
            case WEST -> COLLISION_WEST;
            case UP -> COLLISION_UP;
            case DOWN -> COLLISION_DOWN;
        };
    }

    // Attach to the clicked block with the screen facing out; on floors or ceilings, orient the screen upright to the player
    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context)
    {
        Direction screen = context.getClickedFace();
        BlockState state = defaultBlockState().setValue(FACING, screen.getOpposite());
        return screen.getAxis().isVertical() ? state.setValue(FacingRule.TOP, FacingRule.topFor(screen, context)) : state;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult)
    {
        super.useWithoutItem(state, level, pos, player, hitResult);
        if (!level.isClientSide() && !player.isShiftKeyDown())
        {
            NetTerminalBlockEntity blockEntity = (NetTerminalBlockEntity) level.getBlockEntity(pos);
            if (blockEntity.getNet() != null)
                DimensionsNetMenu.open(player, blockEntity);
            else
                player.sendSystemMessage(Component.translatable(blockEntity.getNetId() >= 0
                        ? "msg.beyonddimensions.error_block_net" : "msg.beyonddimensions.block_need_bound"));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos blockPos, BlockState blockState)
    {
        return new NetTerminalBlockEntity(blockPos, blockState);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston)
    {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        Containers.updateNeighboursAfterDestroy(state, level, pos);
    }
}
