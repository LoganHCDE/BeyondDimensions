package com.wintercogs.beyonddimensions.api.dimensionnet.rule;

import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Rule plan describing network changes per unit. Only complete units can be accepted; partial units are returned to the caller
 */
public abstract sealed class StoragePlan permits InsertPlan, ExtractPlan
{
    /**
     * One resource added to (add true) or deducted from the network per unit
     */
    public record Change(@NotNull IStackKey<?> key, long amount, boolean add)
    {
    }

    private final boolean rejected;
    private final long unit;
    private long limit = -1L;
    private final List<Change> changes = new ArrayList<>();
    private final List<StorageEffect> effects = new ArrayList<>();

    StoragePlan(boolean rejected, long unit)
    {
        if (unit <= 0L)
            throw new IllegalArgumentException("A plan unit must be positive, got " + unit);
        this.rejected = rejected;
        this.unit = unit;
    }

    void addChange(IStackKey<?> key, long amount, boolean add)
    {
        Objects.requireNonNull(key);
        if (key.isEmpty() || amount <= 0L)
            throw new IllegalArgumentException("A plan change needs a resource and a positive amount, got " + amount + " of " + key);
        changes.add(new Change(key, amount, add));
    }

    void setLimit(long max)
    {
        limit = Math.max(0L, max);
    }

    void addEffect(StorageEffect effect)
    {
        effects.add(Objects.requireNonNull(effect));
    }

    /**
     * Whether to reject entirely
     */
    public boolean rejected()
    {
        return rejected;
    }

    /**
     * Requested quantity per unit
     */
    public long unit()
    {
        return unit;
    }

    /**
     * Maximum requested quantity to process, or a negative value for no limit
     */
    public long limit()
    {
        return limit;
    }

    /**
     * Additional changes per unit in the order added to the plan
     */
    public List<Change> changes()
    {
        return Collections.unmodifiableList(changes);
    }

    /**
     * Effect run after commit
     */
    public List<StorageEffect> effects()
    {
        return Collections.unmodifiableList(effects);
    }
}
