package com.wintercogs.beyonddimensions.common.menu.state;

import com.wintercogs.beyonddimensions.common.init.BDNetDataTypes;
import com.wintercogs.beyonddimensions.common.init.BDNetTasks;

import java.util.Arrays;

/**
 * Recent network energy history: record stored amount every tick, aggregate every {@link #BAR_TICKS} ticks per bar, and retain the latest {@link #BARS} bars.
 * Attached to the network as in-memory data {@link BDNetDataTypes#ENERGY_HISTORY}, advanced by the per-tick task in {@link BDNetTasks}.
 */
public final class EnergyHistory
{
    /**
     * Ticks aggregated per bar
     */
    public static final int BAR_TICKS = 10;

    /**
     * Number of bars retained
     */
    public static final int BARS = 64;

    // Average recent rate over this many ticks.
    private static final int RECENT_TICKS = 20;

    // Sum of stored amount changes in each bar and amount at its end, stored in a ring; head is the next bar position.
    private final long[] flows = new long[BARS];
    private final long[] stored = new long[BARS];
    private int head;
    private int count;
    private long completed;

    // Bar currently being aggregated.
    private long barFlow;
    private int barTicks;

    // Recent per-tick changes, stored in a ring by tick.
    private final long[] recent = new long[RECENT_TICKS];
    private int recentCount;
    private long ticks;

    private long last;
    private boolean sampled;

    // Last retrieved snapshot, rebuilt only after a new bar completes.
    private Bars snapshot = Bars.EMPTY;
    private long snapshotCompleted;

    /**
     * Completed bars, oldest first: {@code flows} contains the sum of changes per bar, {@code stored} the amount at the end of each bar
     */
    public record Bars(long[] flows, long[] stored)
    {
        public static final Bars EMPTY = new Bars(new long[0], new long[0]);

        @Override
        public boolean equals(Object other)
        {
            return other instanceof Bars bars && Arrays.equals(flows, bars.flows) && Arrays.equals(stored, bars.stored);
        }

        @Override
        public int hashCode()
        {
            return 31 * Arrays.hashCode(flows) + Arrays.hashCode(stored);
        }
    }

    /**
     * Record the current stored amount; call once per tick
     */
    public void record(long now)
    {
        long change = sampled ? saturatedSubtract(now, last) : 0;
        last = now;
        sampled = true;
        recent[(int) (ticks++ % RECENT_TICKS)] = change;
        recentCount = Math.min(recentCount + 1, RECENT_TICKS);
        barFlow = saturatedAdd(barFlow, change);
        if (++barTicks < BAR_TICKS)
            return;
        flows[head] = barFlow;
        stored[head] = now;
        head = (head + 1) % BARS;
        count = Math.min(count + 1, BARS);
        completed++;
        barFlow = 0;
        barTicks = 0;
    }

    /**
     * Average change per tick over the last second; positive means incoming
     */
    public double recentRate()
    {
        if (recentCount == 0)
            return 0;
        double sum = 0;
        for (int i = 0; i < recentCount; i++)
            sum += recent[i];
        return sum / recentCount;
    }

    /**
     * Completed bars
     */
    public Bars bars()
    {
        if (snapshotCompleted != completed)
        {
            long[] flowCopy = new long[count];
            long[] storedCopy = new long[count];
            for (int i = 0; i < count; i++)
            {
                int index = Math.floorMod(head - count + i, BARS);
                flowCopy[i] = flows[index];
                storedCopy[i] = stored[index];
            }
            snapshot = new Bars(flowCopy, storedCopy);
            snapshotCompleted = completed;
        }
        return snapshot;
    }

    private static long saturatedAdd(long a, long b)
    {
        long sum = a + b;
        // Adding values of the same sign and getting the opposite sign indicates overflow.
        if (((a ^ sum) & (b ^ sum)) < 0)
            return a < 0 ? Long.MIN_VALUE : Long.MAX_VALUE;
        return sum;
    }

    private static long saturatedSubtract(long a, long b)
    {
        long difference = a - b;
        if (((a ^ b) & (a ^ difference)) < 0)
            return a < 0 ? Long.MIN_VALUE : Long.MAX_VALUE;
        return difference;
    }
}
