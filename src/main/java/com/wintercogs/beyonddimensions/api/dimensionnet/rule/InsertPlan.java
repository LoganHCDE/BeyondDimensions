package com.wintercogs.beyonddimensions.api.dimensionnet.rule;

import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;

/**
 * Insertion rule plan. Only the rule providing the plan decides the requested resource; resources listed by {@link #add} and {@link #take} go through rules again,
 * but each rule applies at most once in a conversion chain.
 * <pre>{@code
 * InsertPlan.convert(1).add(emptyBucket, 1).add(water, 1000) // Split each water bucket into an empty bucket and a bucket of water
 * InsertPlan.convert(10).add(gold, 64)                        // Convert every 10 to 64; return the remainder
 * InsertPlan.store().take(energy, 10)                         // Store normally, deducting 10 energy each; reject if insufficient
 * }</pre>
 */
public final class InsertPlan extends StoragePlan
{
    private final boolean keepsInput;

    private InsertPlan(boolean rejected, long unit, boolean keepsInput)
    {
        super(rejected, unit);
        this.keepsInput = keepsInput;
    }

    /**
     * Reject
     */
    public static InsertPlan reject()
    {
        return new InsertPlan(true, 1L, false);
    }

    /**
     * Store unchanged without applying later rules; additional changes, limits or effects may be added
     */
    public static InsertPlan store()
    {
        return new InsertPlan(false, 1L, true);
    }

    /**
     * Accept but store nothing
     */
    public static InsertPlan discard()
    {
        return new InsertPlan(false, 1L, false);
    }

    /**
     * Convert every unit requested resources into changes listed by {@link #add} and {@link #take}; do not store the resource itself
     */
    public static InsertPlan convert(long unit)
    {
        return new InsertPlan(false, unit, false);
    }

    /**
     * Add amount of key per unit
     */
    public InsertPlan add(IStackKey<?> key, long amount)
    {
        addChange(key, amount, true);
        return this;
    }

    /**
     * Deduct amount of key per unit
     */
    public InsertPlan take(IStackKey<?> key, long amount)
    {
        addChange(key, amount, false);
        return this;
    }

    /**
     * Accept at most max requested resources, treating negative values as 0
     */
    public InsertPlan limit(long max)
    {
        setLimit(max);
        return this;
    }

    /**
     * Run after commit with the actual amount accepted
     */
    public InsertPlan onCommit(StorageEffect effect)
    {
        addEffect(effect);
        return this;
    }

    /**
     * Whether the requested resource itself is stored
     */
    public boolean keepsInput()
    {
        return keepsInput;
    }
}
