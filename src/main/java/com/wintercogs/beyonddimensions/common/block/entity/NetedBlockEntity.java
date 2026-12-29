package com.wintercogs.beyonddimensions.common.block.entity;

import java.util.Map;
import java.util.HashMap;
import net.minecraft.core.Direction;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.common.capabilities.Capability;
import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.event.dimensionnet.NetedBlockEvent;
import com.wintercogs.beyonddimensions.common.block.NetedBlock;
import com.wintercogs.beyonddimensions.common.block.orientation.FacingRule;
import com.wintercogs.beyonddimensions.util.BDSaveData;
import com.wintercogs.beyonddimensions.util.SaveOrigin;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

public abstract class NetedBlockEntity extends BlockEntity
{
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String NET_ID = "net_id";
    private static final String LEGACY_NET_ID = "netId";

    // Dimensional network ID associated with this storage interface, used to interact with the network.
    private int netId = -1;// Initialize to -1; any ID below 0 means no network is bound.
    private DimensionsNet net = null; // Cached net
    private List<Runnable> onNetChangeRunnables = new ArrayList<>();

    public NetedBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState)
    {
        super(type, pos, blockState);
    }

    private record CapabilitySlot(Capability<?> type, @Nullable Direction side)
    {
    }

    // Capabilities provided to other mods, invalidated and rebuilt when the bound network, side configuration, or orientation changes.
    private final Map<CapabilitySlot, LazyOptional<?>> capabilities = new HashMap<>();

    /**
     * Implementation of the capability provided on this side; null if the capability is absent or this side is disabled.
     */
    protected @Nullable Object createHandler(Capability<?> type, @Nullable Direction side)
    {
        return null;
    }

    @Override
    public <T> @NotNull LazyOptional<T> getCapability(@NotNull Capability<T> type, @Nullable Direction side)
    {
        if (!isRemoved())
        {
            // The network may have been replaced by another instance or deleted; a change invalidates the cache.
            getNet();
            CapabilitySlot slot = new CapabilitySlot(type, side);
            LazyOptional<?> cached = capabilities.get(slot);
            if (cached == null)
            {
                Object handler = createHandler(type, side);
                if (handler != null)
                {
                    cached = LazyOptional.of(() -> handler);
                    capabilities.put(slot, cached);
                }
            }
            if (cached != null)
                return cached.cast();
        }
        return super.getCapability(type, side);
    }

    protected final void dropCapabilities()
    {
        List<LazyOptional<?>> dropped = List.copyOf(capabilities.values());
        capabilities.clear();
        dropped.forEach(LazyOptional::invalidate);
    }

    @Override
    public void invalidateCaps()
    {
        super.invalidateCaps();
        dropCapabilities();
    }

    /**
     * Capability contents changed: invalidate those already provided and notify adjacent blocks to fetch them again.
     */
    public void invalidateCapabilities()
    {
        dropCapabilities();
        if (level != null && !level.isClientSide())
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
    }

    public int getNetId()
    {
        return netId;
    }

    public void setNetId(int id)
    {
        if (this.netId == id)
            return;

        int previousNetId = this.netId;
        this.netId = id;

        // Update the cache when the identifier changes.
        if (level != null)
        {
            refreshNetCache();
            invalidateCapabilities();
            setChanged();
            syncToClient();

            if (level instanceof ServerLevel serverLevel && getBlockState().getBlock() instanceof NetedBlock block)
            {
                if (previousNetId >= 0)
                {
                    NetedBlockEvent.Unbound.BUS.post(new NetedBlockEvent.Unbound(
                            previousNetId, serverLevel, worldPosition, getBlockState(), block, this
                    ));
                }
                if (id >= 0)
                {
                    NetedBlockEvent.Bound.BUS.post(new NetedBlockEvent.Bound(
                            id, serverLevel, worldPosition, getBlockState(), block, this
                    ));
                }
            }
        }
    }

    public void clearNetId()
    {
        setNetId(-1);
    }

    // Unbind and emit NetedBlockEvent.Unbound when the block is removed; the block entity is no longer in the world afterward.
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state)
    {
        super.preRemoveSideEffects(pos, state);
        if (level instanceof ServerLevel && netId >= 0)
            clearNetId();
    }

    public void setNetIdFromPlayer(ServerPlayer player)
    {
        DimensionsNet net = DimensionsNet.getPrimaryNetFromPlayer(player);
        if (net != null)
        {
            setNetId(net.getId());
        }
    }

    public void setNetIdFromPlayerOrClean(ServerPlayer player)
    {
        DimensionsNet net = DimensionsNet.getPrimaryNetFromPlayer(player);
        if (net != null)
        {
            setNetId(net.getId());
        }
        else
        {
            clearNetId();
        }
    }

    public DimensionsNet getNet()
    {
        if (netId >= 0) // netId is the primary identifier of the block's network and takes precedence over the cache.
        {
            if (net == null || net.deleted)
            {
                // Try to correct an invalid cache.
                refreshNetCache();
            }
            return net; // Return the final cached value.
        }
        else
        {
            return null;
        }
    }

    // Update the network cache.
    protected void refreshNetCache()
    {
        if (getLevel() instanceof ServerLevel)
        {
            DimensionsNet previous = net;
            DimensionsNet netCache = DimensionsNet.getNetFromId(netId);
            if (netCache != null && !netCache.deleted)
            {
                net = netCache;
            }
            else
            {
                net = null;
            }
            if (net != previous)
                dropCapabilities();
        }
    }

    // A change of facing changes side capabilities. All block state changes pass through here; changes such as furnace ignition do not affect capabilities.
    @Override
    @SuppressWarnings("deprecation")
    public void setBlockState(@NotNull BlockState state)
    {
        boolean turned = !FacingRule.orientation(state).equals(FacingRule.orientation(getBlockState()));
        super.setBlockState(state);
        if (turned)
            dropCapabilities();
    }

    public void addNetChangeTask(Runnable runnable)
    {
        onNetChangeRunnables.add(runnable);
    }

    public void onNetChange()
    {
        for (Runnable runnable : onNetChangeRunnables)
            runnable.run();
    }

    @Override
    public void setChanged()
    {
        super.setChanged();
        onNetChange();
    }

    @Override
    protected void loadAdditional(@NotNull ValueInput input)
    {
        super.loadAdditional(input);
        readNetId(input);
        dropCapabilities(); // Commands, structures, and block items with data can directly change block entities in the world.
    }

    @Override
    protected void saveAdditional(@NotNull ValueOutput output)
    {
        super.saveAdditional(output);
        output.putInt(NET_ID, this.netId);
    }

    @Override
    public void onLoad()
    {
        // Refresh the cache after reading.
        super.onLoad();
        refreshNetCache();
    }

    /**
     * Data sent to the client in chunk and block update packets contains only fields written by {@link #saveClientData}:
     * The full save can be large enough to make a chunk packet exceed the protocol limit.
     */
    @Override
    public final @NotNull CompoundTag getUpdateTag(@NotNull HolderGetter.Provider registries)
    {
        try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(this.problemPath(), LOGGER))
        {
            TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
            saveClientData(output);
            return output.buildResult();
        }
    }

    @Override
    public final @Nullable Packet<ClientGamePacketListener> getUpdatePacket()
    {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /**
     * Runs on the client: receives {@link #getUpdateTag} data with a chunk packet
     */
    @Override
    public final void handleUpdateTag(@NotNull ValueInput input, HolderLookup.@NotNull Provider registries)
    {
        loadClientData(input);
    }

    /**
     * Runs on the client: receives a block update packet
     */
    @Override
    public final void onDataPacket(@NotNull Connection connection, @NotNull ValueInput input, HolderLookup.@NotNull Provider registries)
    {
        loadClientData(input);
    }

    /**
     * Writes client fields on the server for both chunk and block update packets; subclasses must call super before adding fields
     */
    protected void saveClientData(ValueOutput output)
    {
        output.putInt(NET_ID, netId);
    }

    /**
     * Reads fields written by {@link #saveClientData} on the client. This is not a full save, so fields may be missing; subclasses call super first.
     */
    protected void loadClientData(ValueInput input)
    {
        readNetId(input);
    }

    // Keep the existing value if this field is absent; the old save key is netId.
    private void readNetId(ValueInput input)
    {
        // A 1.21.1 save opened first in another 26.x version did not import old networks. Old IDs may belong to others, so unbind old machines.
        if (BDSaveData.isMachineFrom1211(input) && SaveOrigin.ofWorld() != SaveOrigin.IMPORTED)
        {
            this.netId = -1;
            BeyondDimensions.LOGGER.warn("Unbound {} at {}: it was placed on Minecraft 1.21.1, whose networks were not imported into this world", getType().builtInRegistryHolder().key().identifier(), worldPosition);
            return;
        }
        int previousNetId = this.netId;
        this.netId = input.getIntOr(NET_ID, input.getIntOr(LEGACY_NET_ID, previousNetId));
        if (this.netId != previousNetId)
            this.net = null; // The cache still contains the old network.
    }

    /**
     * Called on the server: send changes to data written by {@link #saveClientData} to nearby players
     */
    protected final void syncToClient()
    {
        if (level != null && !level.isClientSide())
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    protected HolderLookup.Provider lookupProvider()
    {
        if (this.level != null)
        {
            return this.level.registryAccess();
        }

        if (ServerLifecycleHooks.getCurrentServer() != null)
        {
            return ServerLifecycleHooks.getCurrentServer().registryAccess();
        }

        throw new IllegalStateException("No registry lookup provider available for block entity serialization");
    }
}
