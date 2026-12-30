package com.wintercogs.beyonddimensions.api.dimensionnet;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.dimensionnet.rule.UnifiedStorageRules;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.UnorderedStackHandlerRemoveZero;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EmptyStackKey;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.tags.TagKey;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;

/**
 * Unified storage for a dimensional network:
 * - Uses the remove-at-zero policy (inherits UnorderedStackHandlerRemoveZero)
 * - onChange() calls DimensionsNet.setDirty(), then broadcasts the change (calls super.onChange())
 * - All resource transfers pass through {@link UnifiedStorageRules}; rules only provide plans, calculated here in one transaction,
 * and accepted whole units commit together. The remainder is always the resource supplied by the caller
 * - This storage is only for dimensional networks, which use only this storage for network-specific features
 */
public class UnifiedStorage extends UnorderedStackHandlerRemoveZero
{
    // While rules calculate a plan, the same thread cannot modify any unified storage
    private static final ThreadLocal<int[]> PLANNING = ThreadLocal.withInitial(() -> new int[1]);

    /**
     * Corresponding dimensional network, used only to mark persistence dirty
     */
    private final DimensionsNet net;

    public UnifiedStorage(DimensionsNet net, UiTimestampPolicy uiTimestampPolicy)
    {
        super(uiTimestampPolicy);
        this.net = net;
    }

    public UnifiedStorage(DimensionsNet net, UiTimestampPolicy uiTimestampPolicy, long slotCapacity, int slotMaxSize)
    {
        super(uiTimestampPolicy, slotCapacity, slotMaxSize);
        this.net = net;
    }

    /**
     * Return a completely unavailable empty implementation (0 capacity, 0 slots) that appears empty and never marks dirty
     */
    public static UnifiedStorage getEmpty()
    {
        return new UnifiedStorage(null, UiTimestampPolicy.NONE, 0, 0)
        {
            @Override
            public void onChange()
            {
                // no-op: the empty implementation neither marks dirty nor broadcasts
            }

            @Override
            public long getSlotCapacity(int slot)
            {
                return 0L;
            }

            @Override
            public boolean isEmpty()
            {
                return true;
            }
        };
    }

    @Nullable
    public DimensionsNet getNet()
    {
        return net;
    }

    @Override
    public void onChange()
    {
        if (net != null)
        {
            net.setDirty();
        }
        // Call the base class broadcast logic (Any/Delta subscriptions)
        super.onChange();
    }

    @Override
    public @NotNull KeyAmount insert(IStackKey<?> key, long amount, boolean simulate)
    {
        return insert(key, amount, simulate, null);
    }

    /**
     * Insert, accepting only portions whose final resources added to the network all satisfy admits, including resources produced by rules
     *
     * @param admits null means unrestricted
     * @return remainder, always of the supplied resource type
     */
    public @NotNull KeyAmount insert(IStackKey<?> key, long amount, boolean simulate, @Nullable Predicate<IStackKey<?>> admits)
    {
        if (!simulate)
            checkNotPlanning();
        if (key == null || key.isEmpty() || amount <= 0L)
            return new KeyAmount(Objects.requireNonNullElse(key, EmptyStackKey.INSTANCE), Math.max(0L, amount));
        // A deleted network takes nothing, not even for a rule that discards it; devices may still hold its storage
        if (net != null && net.deleted)
            return new KeyAmount(key, amount);
        // Empty storage without a network skips rules so destruction rules cannot consume items without a network
        if (net == null || !StorageTransaction.hasInsertRule(key))
        {
            if (admits != null && !admits.test(key))
                return new KeyAmount(key, amount);
            return insertDirectly(key, amount, simulate);
        }
        StorageTransaction transaction = new StorageTransaction(this, admits);
        long accepted;
        try
        {
            accepted = transaction.insert(key, amount);
        }
        catch (StorageTransaction.RuleFailed failed)
        {
            return new KeyAmount(key, amount);
        }
        if (!simulate)
            transaction.commit(journal::runEffect);
        return new KeyAmount(key, amount - accepted);
    }

    @Override
    public @NotNull KeyAmount extract(int slot, long amount, boolean simulate)
    {
        if (amount <= 0L)
            return new KeyAmount(EmptyStackKey.INSTANCE, 0L);

        KeyAmount stack = getStackBySlot(slot);
        if (stack.isEmpty())
            return stack;

        return extract(stack.key(), amount, simulate, false);
    }

    /**
     * Resources given out always come from existing network stock; fuzzy matching first selects the largest variant, which rules then see.
     * If simulation gives n units, actual extraction of at most n units succeeds in the same state
     */
    @Override
    public @NotNull KeyAmount extract(IStackKey<?> key, long amount, boolean simulate, boolean fuzzy)
    {
        if (!simulate)
            checkNotPlanning();
        if (key == null || amount <= 0L)
            return new KeyAmount(EmptyStackKey.INSTANCE, 0L);
        IStackKey<?> target = fuzzy ? mostAbundantVariant(key) : key;
        if (target == null)
            return new KeyAmount(EmptyStackKey.INSTANCE, 0L);
        if (net == null || !StorageTransaction.hasExtractRule(target))
            return extractDirectly(target, amount, simulate);
        StorageTransaction transaction = new StorageTransaction(this, null);
        long delivered;
        try
        {
            delivered = transaction.extract(target, amount);
        }
        catch (StorageTransaction.RuleFailed failed)
        {
            return new KeyAmount(target, 0L);
        }
        if (!simulate)
            transaction.commit(journal::runEffect);
        return new KeyAmount(target, delivered);
    }

    /**
     * Take all of these or none. Extraction rules see them as one request, so what they charge is taken only if everything can be.
     */
    public boolean extractAll(List<KeyAmount> wanted)
    {
        checkNotPlanning();
        if (net == null || net.deleted)
            return false;
        StorageTransaction transaction = new StorageTransaction(this, null);
        try
        {
            for (KeyAmount part : wanted)
            {
                if (transaction.extract(part.key(), part.amount()) < part.amount())
                    return false;
            }
        }
        catch (StorageTransaction.RuleFailed failed)
        {
            return false;
        }
        transaction.commit(journal::runEffect);
        return true;
    }

    /**
     * Move resources elsewhere without extracting and returning them first: simulate supply and acceptance, then extract only what can be accepted.
     * Fuzzy matching selects a variant; extraction then matches it exactly
     *
     * @param accepts simulate how much the recipient can accept without changing it
     * @param place put extracted resources into the recipient and return the amount not placed
     * @return resources placed in the recipient
     */
    public @NotNull KeyAmount extractInto(IStackKey<?> key, long amount, boolean fuzzy, ToLongFunction<KeyAmount> accepts, ToLongFunction<KeyAmount> place)
    {
        KeyAmount offer = extract(key, amount, true, fuzzy);
        if (offer.isEmpty())
            return offer;
        long fits = Math.min(offer.amount(), accepts.applyAsLong(offer));
        if (fits <= 0L)
            return new KeyAmount(offer.key(), 0L);

        checkNotPlanning();
        IStackKey<?> target = offer.key();
        if (net != null && StorageTransaction.hasExtractRule(target))
        {
            StorageTransaction transaction = new StorageTransaction(this, null);
            long taken;
            try
            {
                taken = transaction.extract(target, fits);
            }
            catch (StorageTransaction.RuleFailed failed)
            {
                return new KeyAmount(target, 0L);
            }
            if (taken <= 0L)
                return new KeyAmount(target, 0L);
            return transaction.deliver(new KeyAmount(target, taken), place, journal::runEffect);
        }

        long[] moved = {0L};
        changeTogether(() -> {
            KeyAmount taken = extractDirectly(target, fits, false);
            if (taken.isEmpty())
                return;
            long left = placeWithRefund(taken, place, Map.of(target, -taken.amount()));
            if (left > 0L)
                putBack(target, left);
            moved[0] = taken.amount() - left;
        });
        return new KeyAmount(target, moved[0]);
    }

    private final Map<IStackKey<?>, Long> pendingRefunds = new HashMap<>();

    boolean hasPendingTransfer()
    {
        return !pendingRefunds.isEmpty() || !journal.changes.isEmpty();
    }

    @Override
    protected long insertionLimit(IStackKey<?> key)
    {
        long reserved = pendingRefunds.getOrDefault(key, 0L);
        if (!journal.recording)
            reserved += journal.reservation(key).space();
        return slotCapacity <= reserved ? 0L : slotCapacity - reserved;
    }

    // A transaction can reuse a withdrawn kind's slot while a rollback still needs it.
    boolean canAddKind(IStackKey<?> key, int slots)
    {
        return slots < slotMaxSize || slots == slotMaxSize && (hasReservedSlot(key) || storage.containsKey(key));
    }

    boolean hasReservedSlot(IStackKey<?> key)
    {
        return pendingRefunds.containsKey(key) || !journal.recording && journal.reservation(key).space() > 0L;
    }

    // The recipient can deposit or start another transfer before it reports how much it took.
    long placeWithRefund(KeyAmount taken, ToLongFunction<KeyAmount> place, Map<IStackKey<?>, Long> deductions)
    {
        deductions.forEach((key, delta) -> pendingRefunds.merge(key, -delta, Long::sum));
        try
        {
            return Math.clamp(place.applyAsLong(taken), 0L, taken.amount());
        }
        finally
        {
            deductions.forEach((key, delta) -> pendingRefunds.compute(key,
                    (k, reserved) -> reserved + delta == 0L ? null : reserved + delta));
        }
    }

    /**
     * Return resources just extracted but not delivered. The recipient may have inserted into the network while accepting, so rules and limits do not apply.
     * Use only to undo extraction and finish a rule conversion; use {@link #insert} to store resources
     */
    public void putBack(IStackKey<?> key, long amount)
    {
        long left = insertDirectly(key, amount, false).amount();
        if (left <= 0L)
            return;
        restore(key, left);
        onChange();
    }

    @Override
    public @NotNull KeyAmount extract(TagKey<?> tagKey, long amount, boolean simulate)
    {
        var key = tagIndex().get(tagKey).stream().findFirst();
        if (key.isEmpty() || amount <= 0L)
            return new KeyAmount(EmptyStackKey.INSTANCE, 0L);

        return extract(key.get(), amount, simulate, false);
    }

    /* ---------- Fabric transactions ---------- */

    // All capabilities share this journal so changes to one network through several capabilities roll back in the correct order
    private final Journal journal = new Journal();

    /**
     * Insert in a Fabric transaction with normal rules. Rollback undoes all changes; rule effects are deferred until the outermost transaction commits.
     *
     * @return amount accepted
     */
    public long insert(IStackKey<?> key, long amount, TransactionContext transaction)
    {
        return journal.record(transaction, () -> amount - insert(key, amount, false).amount());
    }

    /**
     * Extract in a Fabric transaction; see {@link #insert(IStackKey, long, TransactionContext)}.
     *
     * @return amount extracted
     */
    public long extract(IStackKey<?> key, long amount, TransactionContext transaction)
    {
        return journal.record(transaction, () -> extract(key, amount, false, false).amount());
    }

    private record Reservation(long space, long stock)
    {
        static final Reservation NONE = new Reservation(0L, 0L);
    }

    long pendingDeposit(IStackKey<?> key)
    {
        return journal.recording ? 0L : journal.reservation(key).stock();
    }

    private record Change(EntryState before, long amount, Reservation previousReservation)
    {
    }

    /**
     * Journal length at a point in time, restored on rollback
     */
    private record Mark(int changes, int effects)
    {
    }

    /**
     * Record only changed resources, independent of network size
     */
    private final class Journal extends SnapshotParticipant<Mark>
    {
        private final List<Change> changes = new ArrayList<>();
        private final List<Runnable> effects = new ArrayList<>();
        private final Map<IStackKey<?>, Reservation> reservations = new HashMap<>();
        private boolean recording;

        Reservation reservation(IStackKey<?> key)
        {
            return reservations.getOrDefault(key, Reservation.NONE);
        }

        // Independent operations must leave room to undo withdrawals and stock to undo deposits.
        // A nested rollback can stop at any earlier step, so a net balance alone is insufficient.
        void addChange(EntryState before, long amount)
        {
            IStackKey<?> key = before.key();
            Reservation previous = reservation(key);
            changes.add(new Change(before, amount, previous));
            reservations.put(key, new Reservation(Math.max(0L, previous.space() - amount),
                    Math.max(0L, previous.stock() + amount)));
        }

        long record(TransactionContext transaction, LongSupplier operation)
        {
            updateSnapshots(transaction);
            boolean outer = recording;
            recording = true;
            try
            {
                return operation.getAsLong();
            }
            finally
            {
                recording = outer;
            }
        }

        void runEffect(Runnable effect)
        {
            if (recording)
                effects.add(effect);
            else
                effect.run();
        }

        @Override
        protected Mark createSnapshot()
        {
            return new Mark(changes.size(), effects.size());
        }

        @Override
        protected void readSnapshot(Mark mark)
        {
            while (changes.size() > mark.changes())
            {
                Change change = changes.removeLast();
                if (change.previousReservation() == Reservation.NONE)
                    reservations.remove(change.before().key());
                else
                    reservations.put(change.before().key(), change.previousReservation());
                revertEntry(change.before(), change.amount());
            }
            while (effects.size() > mark.effects())
                effects.removeLast();
        }

        @Override
        protected void onFinalCommit()
        {
            // Effects may open new transactions, so clear the journal before running them
            List<Runnable> pending = List.copyOf(effects);
            // HashMap.clear scans the entire table, even on a small transfer after a large one.
            for (Change change : changes)
                if (change.previousReservation() == Reservation.NONE)
                    reservations.remove(change.before().key());
            changes.clear();
            effects.clear();
            for (Runnable effect : pending)
            {
                try
                {
                    effect.run();
                }
                catch (RuntimeException e)
                {
                    // Changes are committed; a listener failure must not prevent other listeners receiving notifications
                    BeyondDimensions.LOGGER.error("A listener failed after a storage transaction was committed", e);
                }
            }
        }
    }

    // Transaction changes may roll back, so delay dirty marking and notifications until the outermost transaction commits
    @Override
    protected void onContentChanged(IStackKey<?> type, long size, boolean insert)
    {
        Runnable notice = () -> super.onContentChanged(type, size, insert);
        journal.runEffect(() ->
        {
            if (heldNotices != null)
                heldNotices.add(notice);
            else
                notice.run();
        });
    }

    // Set while several resources change together
    private @Nullable List<Runnable> heldNotices;

    /**
     * Make several changes before any listener hears of them, so a listener cannot take a resource that is already promised
     */
    void changeTogether(Runnable changes)
    {
        if (heldNotices != null)
        {
            changes.run();
            return;
        }
        List<Runnable> notices = new ArrayList<>();
        heldNotices = notices;
        try
        {
            changes.run();
        }
        finally
        {
            heldNotices = null;
            for (Runnable notice : notices)
                journal.runEffect(notice);
        }
    }

    // All resource transfers pass through these two methods; record changes here during transactions
    private @NotNull KeyAmount insertDirectly(IStackKey<?> key, long amount, boolean simulate)
    {
        // A pending deposit can disappear on rollback, leaving this deposit to occupy its slot.
        if (storedAmount(key) <= pendingDeposit(key) && !canAddKind(key, slotsInUse()))
            return new KeyAmount(key, amount);
        if (simulate || !journal.recording)
            return super.insert(key, amount, simulate);
        EntryState before = captureEntry(key);
        KeyAmount left = super.insert(key, amount, false);
        if (left.amount() < amount)
            journal.addChange(before, amount - left.amount());
        return left;
    }

    private @NotNull KeyAmount extractDirectly(IStackKey<?> key, long amount, boolean simulate)
    {
        if (simulate || !journal.recording)
        {
            long pending = pendingDeposit(key);
            if (pending > 0L)
                amount = Math.min(amount, storedAmount(key) - pending);
            return super.extract(key, amount, simulate, false);
        }
        EntryState before = captureEntry(key);
        KeyAmount taken = super.extract(key, amount, false, false);
        if (taken.amount() > 0L)
            journal.addChange(before, -taken.amount());
        return taken;
    }

    /* ---------- For transactions ---------- */

    static void beginPlanning()
    {
        PLANNING.get()[0]++;
    }

    static void endPlanning()
    {
        PLANNING.get()[0]--;
    }

    private static void checkNotPlanning()
    {
        if (PLANNING.get()[0] > 0)
            throw new IllegalStateException("A storage rule tried to modify a network storage while planning; put the change in its plan instead");
    }

    long storedAmount(IStackKey<?> key)
    {
        return storage.getOrDefault(key, 0L);
    }

    int slotsInUse()
    {
        int slots = slotIndex.size();
        for (IStackKey<?> key : pendingRefunds.keySet())
            if (!storage.containsKey(key))
                slots++;
        if (!journal.recording)
            for (var entry : journal.reservations.entrySet())
                if (entry.getValue().space() > 0L && !storage.containsKey(entry.getKey()) && !pendingRefunds.containsKey(entry.getKey()))
                    slots++;
        return slots;
    }

    /**
     * Deduct without rules and return the amount deducted, for transaction internals only
     */
    long removeWithoutRules(IStackKey<?> key, long amount)
    {
        return extractDirectly(key, amount, false).amount();
    }

}
