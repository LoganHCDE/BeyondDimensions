package com.wintercogs.beyonddimensions.common.menu;

import dev.compixel.sync.action.ActionResult;
import dev.compixel.sync.action.ActionStatus;
import dev.compixel.sync.action.ActionSubmission;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

/**
 * Client: a value the player requested that has not come back from the server yet. Screens show it and step from it,
 * so several quick clicks add up on a slow connection. Use on the game thread.
 */
public final class PendingValue<T>
{
    // The changed value follows the answer within a few ticks. If it does not, the server kept another value.
    private static final long SYNC_MILLIS = 1000L;

    private @Nullable T value;
    private long sequence;
    private boolean answered;
    private @Nullable T syncedAtAnswer;
    private long answeredAt;

    /**
     * Remember a value after sending it
     *
     * @return whether the request was sent
     */
    public boolean requested(T value, ActionSubmission submission)
    {
        if (!submission.queued())
            return false;
        this.value = value;
        sequence = submission.sequence();
        answered = false;
        return true;
    }

    /**
     * The server answered a request. Only the answer to the latest one matters, as each request carries the whole value.
     *
     * @param synced the last value the server sent
     */
    public void answered(ActionResult result, T synced)
    {
        if (value == null || result.sequence() != sequence)
            return;
        if (result.status() != ActionStatus.APPLIED)
            value = null;
        answered = true;
        syncedAtAnswer = synced;
        answeredAt = Util.getMillis();
    }

    /**
     * The value to show, given the last one the server sent. A value that changes after the answer already contains the request,
     * so a different one comes from someone else.
     */
    public T current(T synced)
    {
        if (value != null && answered && (value.equals(synced) || !synced.equals(syncedAtAnswer) || Util.getMillis() - answeredAt > SYNC_MILLIS))
            value = null;
        return value == null ? synced : value;
    }

    public boolean isPending()
    {
        return value != null;
    }
}
