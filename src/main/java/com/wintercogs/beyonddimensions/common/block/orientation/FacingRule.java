package com.wintercogs.beyonddimensions.common.block.orientation;

import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import org.jetbrains.annotations.Nullable;

/**
 * The allowed front directions and block state properties that store orientation. On placement the front faces the player.
 * Blocks that can face up or down face up or down when placed from above or below; {@link #topFor} sets the top.
 * <ul>
 * <li>HORIZONTAL: four horizontal fronts with top up, 4 orientations stored in facing (horizontal).</li>
 * <li>UPRIGHT: six fronts without tilting sideways. Horizontal fronts have top up; vertical fronts have one of four horizontal tops, 12 orientations
 * stored in facing and top.</li>
 * <li>FREE: six fronts with four rotations around each front, 24 orientations stored in facing and spin.</li>
 * </ul>
 * Orientations that rotate around the front can be turned with a wrench; see {@link #turned}
 */
public enum FacingRule
{
    HORIZONTAL,
    UPRIGHT,
    FREE;

    /**
     * Top direction for an UPRIGHT block facing up or down; unused when the front is horizontal
     */
    public static final EnumProperty<Direction> TOP = EnumProperty.create("top", Direction.class, Direction.Plane.HORIZONTAL);

    /**
     * Number of clockwise 90 degree turns around the front of a FREE block, viewed from the front; starts with top up for horizontal fronts and north for vertical fronts
     */
    public static final IntegerProperty SPIN = IntegerProperty.create("spin", 0, 3);

    public void addProperties(StateDefinition.Builder<Block, BlockState> builder)
    {
        switch (this)
        {
            case HORIZONTAL -> builder.add(BlockStateProperties.HORIZONTAL_FACING);
            case UPRIGHT -> builder.add(BlockStateProperties.FACING, TOP);
            case FREE -> builder.add(BlockStateProperties.FACING, SPIN);
        }
    }

    /**
     * Front faces north; an UPRIGHT block facing up or down defaults to a south-facing top
     */
    public BlockState defaultState(BlockState state)
    {
        return switch (this)
        {
            case HORIZONTAL -> state.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
            case UPRIGHT -> state.setValue(BlockStateProperties.FACING, Direction.NORTH).setValue(TOP, Direction.SOUTH);
            case FREE -> state.setValue(BlockStateProperties.FACING, Direction.NORTH).setValue(SPIN, 0);
        };
    }

    public BlockState placed(BlockState state, BlockPlaceContext context)
    {
        Direction front = this == HORIZONTAL
                ? context.getHorizontalDirection().getOpposite()
                : context.getNearestLookingDirection().getOpposite();
        return with(state, new Orientation(front, topFor(front, context)));
    }

    /**
     * Direction of the top edge when the face is upright to the player: the top edge of an upward face points away from the player,
     * the top edge of a downward face points toward the player, and the top edge of a horizontal face points up
     */
    public static Direction topFor(Direction face, BlockPlaceContext context)
    {
        return switch (face)
        {
            case UP -> context.getHorizontalDirection();
            case DOWN -> context.getHorizontalDirection().getOpposite();
            default -> Direction.UP;
        };
    }

    /**
     * State after a clockwise 90 degree turn around the front, viewed from the front, or null if it cannot turn: HORIZONTAL never turns, UPRIGHT only when vertical
     */
    public @Nullable BlockState turned(BlockState state)
    {
        Orientation orientation = orientation(state);
        boolean turnable = switch (this)
        {
            case HORIZONTAL -> false;
            case UPRIGHT -> orientation.front().getAxis().isVertical();
            case FREE -> true;
        };
        return turnable ? with(state, orientation.turned()) : null;
    }

    public BlockState rotate(BlockState state, Rotation rotation)
    {
        return with(state, orientation(state).rotated(rotation));
    }

    public BlockState mirror(BlockState state, Mirror mirror)
    {
        return with(state, orientation(state).mirrored(mirror));
    }

    /**
     * Write orientation to the block state; HORIZONTAL uses only the front, UPRIGHT uses the top only when the front is vertical
     */
    private BlockState with(BlockState state, Orientation orientation)
    {
        Direction front = orientation.front();
        return switch (this)
        {
            case HORIZONTAL -> state.setValue(BlockStateProperties.HORIZONTAL_FACING, front);
            case UPRIGHT ->
            {
                BlockState facing = state.setValue(BlockStateProperties.FACING, front);
                yield front.getAxis().isVertical() ? facing.setValue(TOP, orientation.top()) : facing;
            }
            case FREE -> state.setValue(BlockStateProperties.FACING, front).setValue(SPIN, spinOf(orientation));
        };
    }

    /**
     * Current block orientation; blocks without orientation are treated as front north and top up
     */
    public static Orientation orientation(BlockState state)
    {
        if (state.hasProperty(BlockStateProperties.FACING))
        {
            Direction front = state.getValue(BlockStateProperties.FACING);
            if (state.hasProperty(SPIN))
            {
                Orientation orientation = new Orientation(front, spinStart(front));
                for (int turn = 0; turn < state.getValue(SPIN); turn++)
                    orientation = orientation.turned();
                return orientation;
            }
            Direction top = front.getAxis().isVertical() ? state.getOptionalValue(TOP).orElse(Direction.SOUTH) : Direction.UP;
            return new Orientation(front, top);
        }
        Direction front = state.getOptionalValue(BlockStateProperties.HORIZONTAL_FACING).orElse(Direction.NORTH);
        return new Orientation(front, Direction.UP);
    }

    private static Direction spinStart(Direction front)
    {
        return front.getAxis().isVertical() ? Direction.NORTH : Direction.UP;
    }

    private static int spinOf(Orientation orientation)
    {
        Orientation turned = new Orientation(orientation.front(), spinStart(orientation.front()));
        for (int spin = 0; spin < 4; spin++, turned = turned.turned())
            if (turned.top() == orientation.top())
                return spin;
        throw new IllegalStateException("No spin turns " + orientation.front() + " to top " + orientation.top());
    }
}
