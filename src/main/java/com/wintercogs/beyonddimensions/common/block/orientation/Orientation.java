package com.wintercogs.beyonddimensions.common.block.orientation;

import java.util.Objects;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;

/**
 * Block orientation: front and top directions, which are perpendicular
 */
public record Orientation(Direction front, Direction top)
{
    public static final Orientation NORTH_UP = new Orientation(Direction.NORTH, Direction.UP);

    public Orientation
    {
        if (front.getAxis() == top.getAxis())
            throw new IllegalArgumentException("Front " + front + " and top " + top + " are not perpendicular");
    }

    /**
     * Direction to the left when facing the front with your head toward the top
     */
    public Direction left()
    {
        Vec3i left = front.getUnitVec3i().cross(top.getUnitVec3i());
        // The cross product of two perpendicular unit vectors is a unit vector and therefore corresponds to a direction.
        return Objects.requireNonNull(Direction.getNearest(left, null));
    }

    /**
     * Orientation after a clockwise 90 degree turn around the front as viewed from the front: the top turns to the former right direction
     */
    public Orientation turned()
    {
        return new Orientation(front, left().getOpposite());
    }

    public Orientation rotated(Rotation rotation)
    {
        return new Orientation(rotation.rotate(front), rotation.rotate(top));
    }

    public Orientation mirrored(Mirror mirror)
    {
        return new Orientation(mirror.mirror(front), mirror.mirror(top));
    }
}
