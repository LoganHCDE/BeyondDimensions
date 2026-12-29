package com.wintercogs.beyonddimensions.api.dimensionnet;

import com.mojang.logging.LogUtils;
import com.wintercogs.beyonddimensions.api.dimensionnet.rule.*;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.LongPredicate;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;

/**
 * One unified storage operation: calculate network changes from the request according to the rules, recording them here without touching storage.
 * Discard on simulation; on execution write to storage at once, then run the planned effects
 */
final class StorageTransaction
{
    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * A rule failed, invalidating the entire operation; the rule table has already logged it
     */
    static final class RuleFailed extends RuntimeException
    {
        private RuleFailed()
        {
            super(null, null, false, false);
        }
    }

    private static final RuleFailed RULE_FAILED = new RuleFailed();

    private record Undo(IStackKey<?> key, long previous, boolean existed)
    {
    }

    private record Effect(UnifiedStorageRules.Entry<?> entry, StorageEffect effect, StorageRequest request, long amount)
    {
    }

    /**
     * Rules already applied on a conversion chain
     */
    private record Path(UnifiedStorageRules.Entry<?> entry, @Nullable Path parent)
    {
        static boolean contains(@Nullable Path path, UnifiedStorageRules.Entry<?> entry)
        {
            for (Path p = path; p != null; p = p.parent)
                if (p.entry == entry) return true;
            return false;
        }
    }

    private final class Request implements StorageRequest
    {
        private final IStackKey<?> key;
        private final long amount;

        Request(IStackKey<?> key, long amount)
        {
            this.key = key;
            this.amount = amount;
        }

        @Override
        public IStackKey<?> key()
        {
            return key;
        }

        @Override
        public long amount()
        {
            return amount;
        }

        @Override
        public DimensionsNet net()
        {
            return storage.getNet();
        }

        @Override
        public long stored(IStackKey<?> key)
        {
            return amountOf(key);
        }
    }

    private final UnifiedStorage storage;
    private final @Nullable Predicate<IStackKey<?>> admits;
    private final UnifiedStorageRules.Table<InsertRule> insertRules = UnifiedStorageRules.insertTable();
    private final UnifiedStorageRules.Table<ExtractRule> extractRules = UnifiedStorageRules.extractTable();
    // Changes relative to existing storage amounts, in order of first change
    private final Map<IStackKey<?>, Long> changes = new LinkedHashMap<>();
    private final List<Undo> journal = new ArrayList<>();
    private final List<Effect> effects = new ArrayList<>();
    private int slotsInUse;
    // After a failed attempt, the units for which the change that fell short would have been complete
    private long supportedUnits;
    // After an attempt, the units must be a multiple of this so that the rules further down get whole units
    private long unitStep = 1L;
    // The common multiple of the unit steps that the last search met
    private long searchedStep = 1L;
    // The amount last accepted or given is always a multiple of this
    private long amountStep = 1L;
    private static final int MAX_DIRECT_ATTEMPTS = 64;

    /**
     * @param admits accepts only portions whose final added resources all satisfy this predicate; null means unrestricted
     */
    StorageTransaction(UnifiedStorage storage, @Nullable Predicate<IStackKey<?>> admits)
    {
        this.storage = storage;
        this.admits = admits;
        this.slotsInUse = storage.slotsInUse();
    }

    static boolean hasInsertRule(IStackKey<?> key)
    {
        return UnifiedStorageRules.insertTable().next(key, null) != null;
    }

    static boolean hasExtractRule(IStackKey<?> key)
    {
        return UnifiedStorageRules.extractTable().next(key, null) != null;
    }

    /**
     * Add amount units of key and return the amount accepted
     */
    long insert(IStackKey<?> key, long amount)
    {
        return insert(key, amount, null);
    }

    /**
     * Give out amount units of key and return the amount given
     */
    long extract(IStackKey<?> key, long amount)
    {
        return extract(key, amount, null);
    }

    private long insert(IStackKey<?> key, long amount, @Nullable Path path)
    {
        for (var entry = insertRules.next(key, null); entry != null; entry = insertRules.next(key, entry))
        {
            if (Path.contains(path, entry))
                continue;
            Request request = new Request(key, amount);
            InsertPlan plan;
            UnifiedStorage.beginPlanning();
            try
            {
                plan = entry.rule().plan(request);
            }
            catch (RuntimeException failure)
            {
                entry.report("planning an insert of " + amount + " " + key, failure);
                throw RULE_FAILED;
            }
            finally
            {
                UnifiedStorage.endPlanning();
            }
            if (plan != null)
                return apply(entry, plan, request, new Path(entry, path));
        }
        amountStep = 1L;
        return add(key, amount);
    }

    private long extract(IStackKey<?> key, long amount, @Nullable Path path)
    {
        for (var entry = extractRules.next(key, null); entry != null; entry = extractRules.next(key, entry))
        {
            if (Path.contains(path, entry))
                continue;
            Request request = new Request(key, amount);
            ExtractPlan plan;
            UnifiedStorage.beginPlanning();
            try
            {
                plan = entry.rule().plan(request);
            }
            catch (RuntimeException failure)
            {
                entry.report("planning an extraction of " + amount + " " + key, failure);
                throw RULE_FAILED;
            }
            finally
            {
                UnifiedStorage.endPlanning();
            }
            if (plan != null)
                return apply(entry, plan, request, new Path(entry, path));
        }
        amountStep = 1L;
        return remove(key, amount);
    }

    /**
     * Process the request according to the plan and return the amount accepted or given
     */
    private long apply(UnifiedStorageRules.Entry<?> entry, StoragePlan plan, Request request, Path path)
    {
        amountStep = 1L;
        if (plan.rejected())
            return 0L;
        long unit = plan.unit();
        long units = request.amount() / unit;
        unitStep = 1L;
        if (plan.limit() >= 0L)
            units = Math.min(units, plan.limit() / unit);
        long done = fit(units, k -> applyUnits(plan, request, k, path)) * unit;
        amountStep = multiply(unit, unitStep);
        if (done > 0L)
            for (StorageEffect effect : plan.effects())
                effects.add(new Effect(entry, effect, request, done));
        return done;
    }

    /**
     * Whether all changes for k units succeed; partial changes may remain on failure and must be rolled back by the caller
     */
    private boolean applyUnits(StoragePlan plan, Request request, long k, Path path)
    {
        long amount = k * plan.unit();
        // This rule alone decides the requested resource, which is stored or deducted directly; planned changes go through rules again
        if (!(plan instanceof InsertPlan insertPlan) || insertPlan.keepsInput())
        {
            long done = plan instanceof InsertPlan ? add(request.key(), amount) : remove(request.key(), amount);
            if (done < amount)
                return fellShort(done / plan.unit(), 1L);
        }
        long step = 1L;
        for (StoragePlan.Change change : plan.changes())
        {
            long total;
            try
            {
                total = Math.multiplyExact(change.amount(), k);
            }
            catch (ArithmeticException overflow)
            {
                return fellShort(Long.MAX_VALUE / change.amount(), step);
            }
            long done = change.add() ? insert(change.key(), total, path) : extract(change.key(), total, path);
            long needed = amountStep / gcd(amountStep, change.amount());
            step = multiply(step / gcd(step, needed), needed);
            if (done < total)
                return fellShort(done / change.amount(), step);
        }
        unitStep = step;
        return true;
    }

    private boolean fellShort(long supported, long step)
    {
        supportedUnits = supported;
        unitStep = step;
        return false;
    }

    private static long gcd(long a, long b)
    {
        while (b != 0L)
        {
            long rest = a % b;
            a = b;
            b = rest;
        }
        return a;
    }

    // Product of two positive numbers, at most Long.MAX_VALUE
    private static long multiply(long a, long b)
    {
        return a > Long.MAX_VALUE / b ? Long.MAX_VALUE : a * b;
    }

    /**
     * Maximum number of whole units that can succeed: try all, then binary search. Leave the successful changes in the transaction
     */
    private long fit(long units, LongPredicate apply)
    {
        if (units <= 0L)
            return 0L;
        int mark = journal.size();
        int effectMark = effects.size();
        if (apply.test(units))
            return units;
        rollback(mark, effectMark);
        long fits = 0L, fails = units;
        // A rule further down may take only whole multiples, so more units can fit than fewer. Try what it took, rounded to such a multiple, before searching.
        for (int attempt = 0; attempt < MAX_DIRECT_ATTEMPTS && fits == 0L; attempt++)
        {
            long supported = supportedUnits - supportedUnits % unitStep;
            if (supported <= 0L || supported >= fails)
                break;
            boolean ok = apply.test(supported);
            rollback(mark, effectMark);
            if (ok)
                fits = supported;
            else
                fails = supported;
        }
        long step = unitStep;
        fits = search(fits, fails, step, mark, effectMark, apply);
        // The search may have reached rules that the first attempts did not, and so may each further search
        for (long tried = step; searchedStep > tried && searchedStep < fails; )
        {
            tried = searchedStep;
            fits = search(fits, fails, tried, mark, effectMark, apply);
        }
        if (fits == 0L && step > 1L)
            fits = search(0L, fails, 1L, mark, effectMark, apply);
        if (fits > 0L && !apply.test(fits))
        {
            // The same state produced a different plan, so abandon this step
            rollback(mark, effectMark);
            return 0L;
        }
        return fits;
    }

    // Binary search over the multiples of step between fits, which works, and fails, which does not
    private long search(long fits, long fails, long step, int mark, int effectMark, LongPredicate apply)
    {
        long low = fits / step;
        long high = (fails - 1L) / step + 1L;
        long learned = step;
        while (high - low > 1L)
        {
            long middle = low + (high - low) / 2;
            boolean ok = apply.test(middle * step);
            learned = multiply(learned / gcd(learned, unitStep), unitStep);
            rollback(mark, effectMark);
            if (ok)
                low = middle;
            else
                high = middle;
        }
        searchedStep = learned;
        return Math.max(fits, low * step);
    }

    private long add(IStackKey<?> key, long amount)
    {
        if (amount <= 0L || admits != null && !admits.test(key))
            return 0L;
        long current = amountOf(key);
        if (current <= 0L && slotsInUse >= storage.slotMaxSize && !storage.hasReservedSlot(key))
            return 0L;
        long limit = storage.insertionLimit(key);
        long room = current >= limit ? 0L : limit - current;
        long added = Math.min(room, amount);
        if (added > 0L)
            change(key, added);
        return added;
    }

    private long remove(IStackKey<?> key, long amount)
    {
        long removed = Math.min(Math.max(0L, amountOf(key) - storage.pendingDeposit(key)), amount);
        if (removed > 0L)
            change(key, -removed);
        return removed;
    }

    long amountOf(IStackKey<?> key)
    {
        return storage.storedAmount(key) + changes.getOrDefault(key, 0L);
    }

    private void change(IStackKey<?> key, long delta)
    {
        long before = amountOf(key);
        Long previous = changes.get(key);
        journal.add(new Undo(key, previous == null ? 0L : previous, previous != null));
        changes.put(key, (previous == null ? 0L : previous) + delta);
        countSlot(key, before, before + delta);
    }

    private void rollback(int mark, int effectMark)
    {
        for (int i = journal.size() - 1; i >= mark; i--)
        {
            Undo undo = journal.remove(i);
            long before = amountOf(undo.key());
            if (undo.existed())
                changes.put(undo.key(), undo.previous());
            else
                changes.remove(undo.key());
            countSlot(undo.key(), before, amountOf(undo.key()));
        }
        while (effects.size() > effectMark)
            effects.remove(effects.size() - 1);
    }

    private void countSlot(IStackKey<?> key, long before, long after)
    {
        if (storage.hasReservedSlot(key))
            return;
        if (before <= 0L && after > 0L)
            slotsInUse++;
        else if (before > 0L && after <= 0L)
            slotsInUse--;
    }

    /**
     * Write to storage, then pass effects to effectRunner in order: run immediately without an outer transaction, otherwise defer until it commits
     */
    void commit(Consumer<Runnable> effectRunner)
    {
        storage.changeTogether(this::writeChanges);
        finish(effectRunner);
    }

    // Reserve the entire extraction before calling the destination. Extraction plans only deduct
    // whole amounts per unit, including nested fees, so we can refund exactly without replanning.
    KeyAmount deliver(KeyAmount taken, ToLongFunction<KeyAmount> place, Consumer<Runnable> effectRunner)
    {
        long[] delivered = {taken.amount()};
        storage.changeTogether(() -> {
            writeChanges();
            long left = storage.placeWithRefund(taken, place, changes);
            if (left == 0L)
                return;
            delivered[0] -= left;
            changes.forEach((key, delta) -> storage.putBack(key, -delta / taken.amount() * left));
            if (delivered[0] == 0L)
                effects.clear();
            else
                effects.replaceAll(e -> new Effect(e.entry(), e.effect(), e.request(), e.amount() / taken.amount() * delivered[0]));
        });
        finish(effectRunner);
        return new KeyAmount(taken.key(), delivered[0]);
    }

    private void writeChanges()
    {
        // Deduct before adding so the type limit cannot fill up midway.
        for (Map.Entry<IStackKey<?>, Long> change : changes.entrySet())
        {
            long amount = -change.getValue();
            if (amount > 0L && storage.removeWithoutRules(change.getKey(), amount) != amount)
                LOGGER.error("Storage changed during a transaction; could not remove {} {}", amount, change.getKey());
        }
        for (Map.Entry<IStackKey<?>, Long> change : changes.entrySet())
        {
            long amount = change.getValue();
            // If a listener inserts other resources before this batch finishes, still write the rest to avoid loss
            if (amount > 0L)
                storage.putBack(change.getKey(), amount);
        }
    }

    private void finish(Consumer<Runnable> effectRunner)
    {
        changes.clear();
        journal.clear();
        List<Effect> pending = List.copyOf(effects);
        effects.clear();
        for (Effect effect : pending)
            effectRunner.accept(() -> run(effect));
    }

    private static void run(Effect effect)
    {
        try
        {
            effect.effect().run(effect.request(), effect.amount());
        }
        catch (RuntimeException failure)
        {
            effect.entry().report("running an effect", failure);
        }
    }
}
