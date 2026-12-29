package com.wintercogs.beyonddimensions.integration.module.ae2.me;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.cells.CellState;
import appeng.api.storage.cells.StorageCell;
import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.integration.module.ae2.AEHelper;
import net.minecraft.network.chat.Component;

import java.util.Optional;

public class NetStorageCell implements StorageCell
{

    private final UnifiedStorage storage;

    // ---- Cached snapshot ----
    private final KeyCounter snapshot = new KeyCounter();

    // Subscription handle
    private AutoCloseable deltaSub = null;
    private AutoCloseable anySub = null;

    public NetStorageCell(UnifiedStorage storage)
    {
        this.storage = storage;

        // Initial full build
        fullRebuildSnapshot();

        this.deltaSub = storage.subscribeDeltaWeak(this, NetStorageCell::applyDelta);
        this.anySub = storage.subscribeAnyWeak(this, NetStorageCell::fullRebuildSnapshot);
    }

    @Override
    public CellState getStatus()
    {
        // An IO Port moves a cell on once it is empty
        return snapshot.isEmpty() ? CellState.EMPTY : CellState.NOT_EMPTY;
    }

    @Override
    public double getIdleDrain()
    {
        return 1;
    }

    @Override
    public boolean canFitInsideCell()
    {
        return true; // Allow insertion into other storage components because this item is a very lightweight adapter
    }

    @Override
    public void persist()
    {
        // UnifiedStorage notifies saves after its internal operations
        // No handling is needed here
    }

    @Override
    public boolean isPreferredStorageFor(AEKey what, IActionSource source)
    {
        return true;
    }

    @Override
    public long insert(AEKey what, long amount, Actionable mode, IActionSource source)
    {
        return AEHelper.fromAEKeyToIStack(what)
                .map(stack -> amount - storage.insert(stack, amount, mode.isSimulate()).amount())
                .orElse(0L);
    }

    @Override
    public long extract(AEKey what, long amount, Actionable mode, IActionSource source)
    {
        return AEHelper.fromAEKeyToIStack(what)
                .map(stack -> storage.extract(stack, amount, mode.isSimulate(), false).amount())
                .orElse(0L);
    }

    @Override
    public void getAvailableStacks(KeyCounter out)
    {
        out.addAll(snapshot);
    }

    @Override
    public Component getDescription()
    {
        return Component.empty();
    }

    // ---- Snapshot maintenance ----

    /**
     * Incremental patch: O(1) KeyCounter update
     */
    private void applyDelta(IStackKey<?> type, long size, boolean insert)
    {
        Optional<AEKey> keyOpt = AEHelper.fromIStackToAEKey(type);
        if (keyOpt.isEmpty()) return;
        AEKey key = keyOpt.get();

        long cur = snapshot.get(key);
        long next = insert ? (cur + size) : (cur - size);

        if (next > 0)
        {
            snapshot.set(key, next);
        }
        else
        {
            snapshot.remove(key);
        }
    }

    /**
     * Full rebuild
     */
    private void fullRebuildSnapshot()
    {
        snapshot.clear();
        for (KeyAmount stack : storage.getStorage())
        {
            if (stack.isEmpty()) continue;
            AEHelper.fromIStackToAEKey(stack.key()).ifPresent(aeKey -> {
                snapshot.add(aeKey, stack.amount());
            });
        }
    }


    // No active cleanup is needed; retain this method. The class lifetime ends when it is removed from the drive.
    // Wait for UnifiedStorage to clean it up before GC.
    public void close()
    {
        try
        {
            if (deltaSub != null) deltaSub.close();
        }
        catch (Exception ignored)
        {
        }
        try
        {
            if (anySub != null) anySub.close();
        }
        catch (Exception ignored)
        {
        }
        deltaSub = anySub = null;
    }

}
