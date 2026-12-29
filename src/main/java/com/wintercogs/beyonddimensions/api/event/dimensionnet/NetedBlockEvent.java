package com.wintercogs.beyonddimensions.api.event.dimensionnet;

import com.wintercogs.beyonddimensions.common.block.NetedBlock;
import com.wintercogs.beyonddimensions.common.block.entity.NetedBlockEntity;
import com.wintercogs.beyonddimensions.platform.Events;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Event for changes to the binding between a {@link NetedBlock} or subclass and a dimensional network.
 * <p>
 * Dispatched only on the server. Replacing or destroying a block dispatches unbinding before the block entity is removed.
 */
public abstract class NetedBlockEvent
{
    private final int netId;
    private final @NotNull ServerLevel level;
    private final @NotNull BlockPos pos;
    private final @NotNull BlockState blockState;
    private final @NotNull NetedBlock block;
    private final @NotNull NetedBlockEntity blockEntity;

    protected NetedBlockEvent(int netId, @NotNull ServerLevel level,
                              @NotNull BlockPos pos, @NotNull BlockState blockState,
                              @NotNull NetedBlock block, @NotNull NetedBlockEntity blockEntity)
    {
        this.netId = netId;
        this.level = Objects.requireNonNull(level);
        this.pos = Objects.requireNonNull(pos).immutable();
        this.blockState = Objects.requireNonNull(blockState);
        this.block = Objects.requireNonNull(block);
        this.blockEntity = Objects.requireNonNull(blockEntity);
    }

    public int getNetId()
    {
        return netId;
    }

    public @NotNull ServerLevel getLevel()
    {
        return level;
    }

    public @NotNull BlockPos getPos()
    {
        return pos;
    }

    public @NotNull BlockState getBlockState()
    {
        return blockState;
    }

    public @NotNull NetedBlock getBlock()
    {
        return block;
    }

    public @NotNull NetedBlockEntity getBlockEntity()
    {
        return blockEntity;
    }

    /**
     * Dispatched after a block is bound.
     */
    public static final class Bound extends NetedBlockEvent
    {
        public static final Event<Consumer<Bound>> EVENT = Events.create();

        public Bound(int netId, @NotNull ServerLevel level,
                     @NotNull BlockPos pos, @NotNull BlockState blockState,
                     @NotNull NetedBlock block, @NotNull NetedBlockEntity blockEntity)
        {
            super(netId, level, pos, blockState, block, blockEntity);
        }
    }

    /**
     * Dispatched after a block is actively unbound or unbound because it was removed.
     */
    public static final class Unbound extends NetedBlockEvent
    {
        public static final Event<Consumer<Unbound>> EVENT = Events.create();

        public Unbound(int netId, @NotNull ServerLevel level,
                       @NotNull BlockPos pos, @NotNull BlockState blockState,
                       @NotNull NetedBlock block, @NotNull NetedBlockEntity blockEntity)
        {
            super(netId, level, pos, blockState, block, blockEntity);
        }
    }
}
