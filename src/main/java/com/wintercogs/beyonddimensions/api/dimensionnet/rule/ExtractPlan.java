package com.wintercogs.beyonddimensions.api.dimensionnet.rule;

import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;

/**
 * Extraction rule plan. The requested resource always comes from existing network stock. Rules decide whether to give it, the maximum amount, and additional costs per unit;
 * additional resources deducted pass through extraction rules again.
 * <p>
 * Extraction is not divided into portions: if simulation gives n units, an actual extraction of at most n succeeds in the same state
 * <pre>{@code
 * ExtractPlan.reject()                          // Give nothing
 * ExtractPlan.allow().limit(request.stored(request.key()) - 1000) // Keep 1000
 * ExtractPlan.allow().take(energy, 10)          // Deduct 10 energy per unit extracted; give nothing if insufficient
 * }</pre>
 */
public final class ExtractPlan extends StoragePlan
{
    private ExtractPlan(boolean rejected)
    {
        super(rejected, 1L);
    }

    /**
     * Give nothing
     */
    public static ExtractPlan reject()
    {
        return new ExtractPlan(true);
    }

    /**
     * Give normally
     */
    public static ExtractPlan allow()
    {
        return new ExtractPlan(false);
    }

    /**
     * Deduct an additional amount of key for each unit given
     */
    public ExtractPlan take(IStackKey<?> key, long amount)
    {
        addChange(key, amount, false);
        return this;
    }

    /**
     * Give at most max units, treating negative values as 0
     */
    public ExtractPlan limit(long max)
    {
        setLimit(max);
        return this;
    }

    /**
     * Run after commit with the actual amount given
     */
    public ExtractPlan onCommit(StorageEffect effect)
    {
        addEffect(effect);
        return this;
    }
}
