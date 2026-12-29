package com.wintercogs.beyonddimensions.common.machine;

import com.wintercogs.beyonddimensions.common.block.orientation.Orientation;
import net.minecraft.core.Direction;

/**
 * Six sides of a machine block relative to its front and top; left and right are viewed facing the front with your head toward the top
 */
public enum RelativeSide
{
    FRONT,
    BACK,
    LEFT,
    RIGHT,
    TOP,
    BOTTOM;

    /**
     * The face pointing toward side when the block has orientation
     */
    public static RelativeSide of(Orientation orientation, Direction side)
    {
        if (side == orientation.front())
            return FRONT;
        if (side == orientation.front().getOpposite())
            return BACK;
        if (side == orientation.top())
            return TOP;
        if (side == orientation.top().getOpposite())
            return BOTTOM;
        return side == orientation.left() ? LEFT : RIGHT;
    }

    /**
     * Direction of this face when the block has orientation
     */
    public Direction direction(Orientation orientation)
    {
        return switch (this)
        {
            case FRONT -> orientation.front();
            case BACK -> orientation.front().getOpposite();
            case LEFT -> orientation.left();
            case RIGHT -> orientation.left().getOpposite();
            case TOP -> orientation.top();
            case BOTTOM -> orientation.top().getOpposite();
        };
    }
}
