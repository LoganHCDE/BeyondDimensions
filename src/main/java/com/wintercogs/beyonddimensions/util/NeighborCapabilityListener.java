package com.wintercogs.beyonddimensions.util;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.ICapabilityInvalidationListener;

/**
 * Notify the block entity to reacquire capabilities when an adjacent block is placed, removed, loaded or actively invalidates its capability.
 * The world holds only a weak reference to the listener, so the block entity must hold it.
 */
public final class NeighborCapabilityListener implements ICapabilityInvalidationListener
{
    private final BlockEntity owner;
    private final Runnable changed;

    private NeighborCapabilityListener(BlockEntity owner, Runnable changed)
    {
        this.owner = owner;
        this.changed = changed;
    }

    public static NeighborCapabilityListener register(ServerLevel level, BlockEntity owner, Runnable changed)
    {
        NeighborCapabilityListener listener = new NeighborCapabilityListener(owner, changed);
        for (Direction direction : Direction.values())
            level.registerCapabilityListener(owner.getBlockPos().relative(direction), listener);
        return listener;
    }

    @Override
    public boolean onInvalidate()
    {
        if (owner.isRemoved())
            return false;
        changed.run();
        return true;
    }
}
