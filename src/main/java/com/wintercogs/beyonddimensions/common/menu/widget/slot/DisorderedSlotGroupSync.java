package com.wintercogs.beyonddimensions.common.menu.widget.slot;

import com.wintercogs.beyonddimensions.api.storage.handler.impl.AbstractUnorderedStackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu;

import java.util.List;

/**
 * A group of slots sharing the same unordered storage.
 * <p>
 * The server only marks storage changes for menu resource synchronization; the synchronization library handles deltas, batches and sessions.
 * The client receives synchronization results through {@link #loadChange} and writes them to local storage.
 */
public class DisorderedSlotGroupSync
{
    /**
     * New amount and sorting timestamps for a resource in synchronization; an amount of 0 means removal
     */
    public record Change(IStackKey<?> key, long count, long modified, long inserted)
    {
    }

    public final int groupId;
    private final AbstractUnorderedStackHandler storage;
    private AutoCloseable anySubscriber;
    private AutoCloseable deltaSubscriber;

    public DisorderedSlotGroupSync(BDBaseMenu menu, int groupId, AbstractUnorderedStackHandler storage)
    {
        this.groupId = groupId;
        this.storage = storage;
        if (!menu.player.level().isClientSide())
        {
            anySubscriber = storage.subscribeAny(menu, () -> menu.resources().invalidateGroup(groupId));
            deltaSubscriber = storage.subscribeDelta(menu, (key, amount, insert) -> menu.resources().invalidateResource(groupId, key));
        }
    }

    public AbstractUnorderedStackHandler getStorage()
    {
        return storage;
    }

    public int getGroupId()
    {
        return groupId;
    }

    /**
     * Unsubscribe from storage when the menu closes
     */
    public void dispose()
    {
        closeQuietly(anySubscriber);
        closeQuietly(deltaSubscriber);
        anySubscriber = null;
        deltaSubscriber = null;
    }

    private static void closeQuietly(AutoCloseable subscriber)
    {
        if (subscriber == null)
            return;
        try
        {
            subscriber.close();
        }
        catch (Exception ignored)
        {
            // If closing the subscription fails, storage releases the listener naturally after the menu is collected
        }
    }

    /**
     * Client: apply a batch of synchronized changes
     */
    public void loadChange(List<Change> changes)
    {
        for (Change change : changes)
        {
            storage.setAmountByKey(change.key(), change.count());
            if (storage.hasStack(change.key()))
            {
                storage.setLastModifiedTime(change.key(), change.modified());
                storage.setCreationTime(change.key(), change.inserted());
            }
            else
            {
                storage.getLastModifiedTimeMap().remove(change.key());
                storage.getCreationTimeMap().remove(change.key());
            }
        }
        afterLoadChange(changes.stream().map(Change::key).toList());
    }

    /**
     * Client: called after applying a batch; subclasses can refresh the view
     */
    public void afterLoadChange(List<IStackKey<?>> changedKeys)
    {
    }
}
