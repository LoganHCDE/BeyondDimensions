package com.wintercogs.beyonddimensions.integration.module.rs.block.entity;

import com.refinedmods.refinedstorage.api.resource.ResourceAmount;
import com.refinedmods.refinedstorage.api.resource.ResourceKey;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.common.block.entity.NetedBlockEntity;
import com.wintercogs.beyonddimensions.integration.module.rs.RSHelper;
import com.wintercogs.beyonddimensions.integration.module.rs.init.RSModuleBlockEntities;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;

public class RSNetPathwayBlockEntity extends NetedBlockEntity
{

    /**
     * ResourceKey -> amount
     */
    private final Object2LongOpenHashMap<ResourceKey> counts = new Object2LongOpenHashMap<>();
    /**
     * ResourceKey -> its index in all
     */
    private final Object2IntOpenHashMap<ResourceKey> index = new Object2IntOpenHashMap<>();
    /**
     * Flattened view
     */
    private final ArrayList<ResourceAmount> all = new ArrayList<>();

    // ---- Subscription binding ----

    /**
     * Currently subscribed UnifiedStorage (use object identity for idempotence)
     */
    private @Nullable UnifiedStorage subscribedUnified = null;

    private @Nullable AutoCloseable unifiedDeltaSub = null;
    private @Nullable AutoCloseable unifiedAnySub = null;

    /**
     * Periodic full reconciliation (0 disables it)
     */
    private static final int FULL_REBUILD_INTERVAL_TICKS = 0;
    private long lastFullBuildGt = Long.MIN_VALUE;

    /**
     * Avoid registering network change callbacks twice
     */
    private boolean netTaskRegistered = false;

    public RSNetPathwayBlockEntity(BlockPos pos, BlockState blockState)
    {
        super(RSModuleBlockEntities.RS_NET_PATHWAY_BLOCK_ENTITY.get(), pos, blockState);

        index.defaultReturnValue(-1);
        counts.defaultReturnValue(0L);

        ensureNetTaskRegistered();
    }

    private void ensureNetTaskRegistered()
    {
        if (netTaskRegistered) return;
        netTaskRegistered = true;

        // A change to netId / net triggers setChanged() -> onNetChange()
        // Register rebinding logic once here
        addNetChangeTask(() -> runOnServerThread(this::refreshBindingIfNeeded));
    }

    @Override
    public void onLoad()
    {
        super.onLoad();
        // Try binding immediately after BE load instead of waiting for the first iterator
        refreshBindingIfNeeded();
    }

    @Override
    public void setRemoved()
    {
        super.setRemoved();
        cancelUnifiedSub();
        clearSnapshot();
    }

    @Override
    public void onChunkUnloaded()
    {
        super.onChunkUnloaded();
        cancelUnifiedSub();
        clearSnapshot();
    }

    // ---- Called by Provider ----

    /**
     * iterator() data source: performs lightweight rebinding fallback and optional periodic reconciliation
     */
    public Iterator<ResourceAmount> rsExternalSnapshotIterator()
    {
        refreshBindingIfNeeded();
        maybePeriodicFullRebuild();
        if (all.isEmpty())
        {
            return Collections.emptyIterator();
        }
        return all.iterator();
    }

    /**
     * For insert/extract: return the current unified (may be null)
     */
    public @Nullable UnifiedStorage getUnifiedStorageForRsOrNull()
    {
        DimensionsNet net = getNet();
        if (net == null) return null;
        return net.getUnifiedStorage();
    }

    // ---- Binding / subscription ----

    /**
     * Idempotent rebind: unsubscribe from the old target and subscribe to the new one when unified identity changes (including to or from null)
     */
    private void refreshBindingIfNeeded()
    {
        UnifiedStorage current = getUnifiedStorageForRsOrNull();

        if (current == subscribedUnified) return;

        cancelUnifiedSub();
        subscribedUnified = current;

        if (current == null)
        {
            // Target disappeared: clear the view once so RS no longer sees stale data
            clearSnapshot();
            return;
        }

        // delta: O(1) snapshot update
        unifiedDeltaSub = current.subscribeDeltaWeak(
                this,
                (be, type, size, insert) -> RSHelper.fromIStackToRSKey(type)
                        .ifPresent(key -> be.applyDelta(key, insert ? size : -size))
        );

        // any: schedule a full rebuild on the main thread
        unifiedAnySub = current.subscribeAnyWeak(
                this,
                be -> be.runOnServerThread(((RSNetPathwayBlockEntity) be)::fullRebuildSnapshot)
        );

        // New target: perform a full build to synchronize
        fullRebuildSnapshot();
    }

    private void cancelUnifiedSub()
    {
        if (unifiedDeltaSub != null)
        {
            try
            {
                unifiedDeltaSub.close();
            }
            catch (Exception ignored)
            {
            }
            unifiedDeltaSub = null;
        }
        if (unifiedAnySub != null)
        {
            try
            {
                unifiedAnySub.close();
            }
            catch (Exception ignored)
            {
            }
            unifiedAnySub = null;
        }
    }

    // ---- Snapshot maintenance (O(1) incremental updates) ----

    private void applyDelta(ResourceKey key, long diff)
    {
        if (diff == 0) return;

        long old = counts.getLong(key);
        long now = old + diff;

        if (now > 0)
        {
            counts.put(key, now);
            int i = index.getInt(key);
            if (i >= 0)
            {
                all.set(i, new ResourceAmount(key, now));
            }
            else
            {
                index.put(key, all.size());
                all.add(new ResourceAmount(key, now));
            }
        }
        else
        {
            counts.removeLong(key);
            int i = index.getInt(key);
            if (i >= 0)
            {
                int last = all.size() - 1;
                if (i != last)
                {
                    ResourceAmount tail = all.get(last);
                    all.set(i, tail);
                    index.put(tail.resource(), i);
                }
                all.remove(last);
                index.removeInt(key);
            }
        }
    }

    private void clearSnapshot()
    {
        counts.clear();
        index.clear();
        all.clear();
        lastFullBuildGt = getGameTimeSafe();
    }

    private void fullRebuildSnapshot()
    {
        counts.clear();
        index.clear();
        all.clear();

        UnifiedStorage us = getUnifiedStorageForRsOrNull();
        if (us != null)
        {
            for (KeyAmount s : us.getStorage())
            {
                if (s == null || s.isEmpty()) continue;

                RSHelper.fromIStackToRSKey(s.key()).ifPresent(k -> {
                    long prev = counts.getLong(k);
                    long now = prev + s.amount();
                    if (prev == 0)
                    {
                        counts.put(k, now);
                        index.put(k, all.size());
                        all.add(new ResourceAmount(k, now));
                    }
                    else
                    {
                        counts.put(k, now);
                        int i = index.getInt(k);
                        if (i >= 0)
                        {
                            all.set(i, new ResourceAmount(k, now));
                        }
                        else
                        {
                            index.put(k, all.size());
                            all.add(new ResourceAmount(k, now));
                        }
                    }
                });
            }
        }

        lastFullBuildGt = getGameTimeSafe();
    }

    private void maybePeriodicFullRebuild()
    {
        if (FULL_REBUILD_INTERVAL_TICKS <= 0) return;
        long gt = getGameTimeSafe();
        if (gt - lastFullBuildGt >= FULL_REBUILD_INTERVAL_TICKS)
        {
            fullRebuildSnapshot();
        }
    }

    private long getGameTimeSafe()
    {
        if (this.level == null) return 0L;
        return this.level.getGameTime();
    }

    private void runOnServerThread(Runnable r)
    {
        if (this.level == null) return;
        MinecraftServer server = this.level.getServer();
        if (server == null) return;
        server.execute(r);
    }
}