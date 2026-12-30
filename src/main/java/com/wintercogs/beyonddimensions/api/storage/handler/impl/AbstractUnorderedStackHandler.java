package com.wintercogs.beyonddimensions.api.storage.handler.impl;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import com.mojang.serialization.DynamicOps;
import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.storage.handler.IStackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.ErrorData;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EmptyStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.util.LegacyItemData;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

public abstract class AbstractUnorderedStackHandler implements IStackHandler
{

    /* ---- Whether to retain keys with amount==0 ---- */
    public enum ZeroPolicy
    {KEEP_ZERO, REMOVE_ON_ZERO}

    /* ---- UI timestamp maintenance policy ---- */
    public enum UiTimestampPolicy
    {NONE, AUTO} // NONE: no automatic maintenance; AUTO: automatic maintenance

    private @NotNull ZeroPolicy zeroPolicy;
    private @NotNull UiTimestampPolicy uiTimestampPolicy; // Automatic maintenance by default (configurable via setter)

    protected AbstractUnorderedStackHandler(ZeroPolicy policy, UiTimestampPolicy uiTimestampPolicy)
    {
        this.zeroPolicy = Objects.requireNonNull(policy);
        this.uiTimestampPolicy = Objects.requireNonNull(uiTimestampPolicy);
    }

    /* ---- Internal storage ---- */
    protected final Map<IStackKey<?>, Long> storage = new HashMap<>();
    protected final ArrayList<IStackKey<?>> slotIndex = new ArrayList<>();
    protected final Map<IStackKey<?>, Integer> posMap = new HashMap<>();
    /**
     * Stack exposed externally for slot-based capability reads, created on first read; see {@link #getOutStackByKey}
     */
    protected final Map<IStackKey<?>, Object> key2stackMap = new HashMap<>();
    protected final Map<Identifier, TypeBucket> type2buckets = new HashMap<>();
    /**
     * Tag index, created on first extraction by tag and rebuilt after tags reload; read through {@link #tagIndex()}
     */
    protected final Multimap<TagKey<?>, IStackKey<?>> tag2stackMap = HashMultimap.create();

    /**
     * Sequence number assigned when each key is added. Variants use it for ordering; rollback restores it, preserving order among equal amounts.
     */
    private final Map<IStackKey<?>, Long> joinOrder = new HashMap<>();
    private long nextJoinOrder;

    /* ---- Tag index generation: incremented on tag reload, invalidating each storage tag index ---- */
    private static volatile int tagGeneration;
    private int tagIndexGeneration = -1;

    /* ---- Save: encoded NBT for each key. Keys are immutable and encoded data is not modified, so it can be reused ---- */
    private final Map<IStackKey<?>, CompoundTag> encodedKeys = new HashMap<>();
    private HolderGetter.Provider encodedProvider;

    /* ---- Load: original saved data for each key, written back if encoding fails; no longer needed after a successful encoding ---- */
    private final Map<IStackKey<?>, Tag> loadedKeys = new HashMap<>();

    /* ---- Timestamps for UI use only ---- */
    /**
     * Time when this Key most recently gained a slot from nothing (millisecond timestamp). For UI display only.
     */
    protected final Map<IStackKey<?>, Long> creationTimeMap = new HashMap<>();
    /**
     * Time when this Key's amount was last modified (millisecond timestamp). For UI display only.
     */
    protected final Map<IStackKey<?>, Long> lastModifiedTimeMap = new HashMap<>();

    /* ---- Read-only, dynamic KeyAmount view ---- */
    private final List<KeyAmount> entriesView = Collections.unmodifiableList(
            new AbstractList<>()
            {
                @Override
                public KeyAmount get(int index)
                {
                    IStackKey<?> key = slotIndex.get(index);
                    long amt = storage.getOrDefault(key, 0L);
                    return new KeyAmount(key, amt);
                }

                @Override
                public int size()
                {
                    return slotIndex.size();
                }
            }
    );

    /* ---- Subscriptions: strong/weak and incremental context ---- */
    @FunctionalInterface
    public interface DeltaListener
    {
        void onDelta(IStackKey<?> key, long size, boolean insert);
    }

    @FunctionalInterface
    public interface AnyChangeListener
    {
        void onAnyChange();
    }

    @FunctionalInterface
    public interface QuadConsumer<A, B, C, D>
    {
        void accept(A a, B b, C c, D d);
    }

    private static final class OwnerRef extends WeakReference<Object>
    {
        OwnerRef(Object owner, ReferenceQueue<Object> q)
        {
            super(owner, q);
        }
    }

    private static final class AnyEntry
    {
        final OwnerRef ownerRef;
        final AnyChangeListener listener;

        AnyEntry(OwnerRef ref, AnyChangeListener l)
        {
            this.ownerRef = ref;
            this.listener = l;
        }
    }

    private static final class DeltaEntry
    {
        final OwnerRef ownerRef;
        final DeltaListener listener;

        DeltaEntry(OwnerRef ref, DeltaListener l)
        {
            this.ownerRef = ref;
            this.listener = l;
        }
    }

    private final CopyOnWriteArrayList<AnyEntry> anyListeners = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<DeltaEntry> deltaListeners = new CopyOnWriteArrayList<>();
    private int deltaContextDepth = 0;

    private void beginDeltaContext()
    {
        deltaContextDepth++;
    }

    private void endDeltaContext()
    {
        deltaContextDepth = Math.max(0, deltaContextDepth - 1);
    }

    private boolean inDeltaContext()
    {
        return deltaContextDepth > 0;
    }

    private final ReferenceQueue<Object> refQueue = new ReferenceQueue<>();

    /* ---- Configurable capacity and slot limits ---- */
    public long slotCapacity = Long.MAX_VALUE;
    public int slotMaxSize = Integer.MAX_VALUE;

    /* ---- UI timestamp policy: utilities ---- */
    protected long nowMillis()
    {
        return System.currentTimeMillis();
    }

    /**
     * Explicitly override a key's slot creation time
     */
    public void setCreationTime(IStackKey<?> key, long timeMillis)
    {
        if (key != null) creationTimeMap.put(key, timeMillis);
    }

    /**
     * Explicitly override a key's last modified time
     */
    public void setLastModifiedTime(IStackKey<?> key, long timeMillis)
    {
        if (key != null) lastModifiedTimeMap.put(key, timeMillis);
    }

    /**
     * Get the slot creation time table; returns the actual reference, not a copy
     */
    public Map<IStackKey<?>, Long> getCreationTimeMap()
    {
        return creationTimeMap;
    }

    /**
     * Get the last modified time table; returns the actual reference, not a copy
     */
    public Map<IStackKey<?>, Long> getLastModifiedTimeMap()
    {
        return lastModifiedTimeMap;
    }

    /**
     * Change the UI timestamp policy
     */
    public void setUiTimestampPolicy(@NotNull UiTimestampPolicy policy)
    {
        Objects.requireNonNull(policy);
        if (this.uiTimestampPolicy == policy) return;

        this.uiTimestampPolicy = policy;
    }

    @NotNull
    public UiTimestampPolicy getUiTimestampPolicy()
    {
        return this.uiTimestampPolicy;
    }

    public void setZeroPolicy(@NotNull ZeroPolicy policy)
    {
        Objects.requireNonNull(policy);
        if (this.zeroPolicy == policy) return;

        this.zeroPolicy = policy;
        reconcileAfterZeroPolicyChange();
    }

    @NotNull
    public ZeroPolicy getZeroPolicy()
    {
        return this.zeroPolicy;
    }

    /**
     * Remove zero-amount keys when the zero policy changes to REMOVE_ON_ZERO
     */
    private void reconcileAfterZeroPolicyChange()
    {
        if (this.zeroPolicy != ZeroPolicy.REMOVE_ON_ZERO) return;

        boolean anyChange = false;
        for (Iterator<Map.Entry<IStackKey<?>, Long>> it = storage.entrySet().iterator(); it.hasNext(); )
        {
            Map.Entry<IStackKey<?>, Long> e = it.next();
            if (e.getValue() <= 0L)
            {
                anyChange = true;
                IStackKey<?> key = e.getKey();
                it.remove();
                removeFromIndex(key);
            }
        }

        if (anyChange)
        {
            onChange();
        }
    }

    /* ---- Public subscription API ---- */
    public AutoCloseable subscribeAny(Object owner, AnyChangeListener onAny)
    {
        if (owner == null || onAny == null) throw new IllegalArgumentException();
        drainRefQueue();
        AnyEntry e = new AnyEntry(new OwnerRef(owner, refQueue), onAny);
        anyListeners.add(e);
        return () -> anyListeners.remove(e);
    }

    public AutoCloseable subscribeDelta(Object owner, DeltaListener onDelta)
    {
        if (owner == null || onDelta == null) throw new IllegalArgumentException();
        drainRefQueue();
        DeltaEntry e = new DeltaEntry(new OwnerRef(owner, refQueue), onDelta);
        deltaListeners.add(e);
        return () -> deltaListeners.remove(e);
    }

    public <T> AutoCloseable subscribeAnyWeak(T owner, java.util.function.Consumer<T> onAny)
    {
        if (owner == null || onAny == null) throw new IllegalArgumentException();
        drainRefQueue();
        OwnerRef ref = new OwnerRef(owner, refQueue);
        AnyEntry e = new AnyEntry(ref, () -> {
            @SuppressWarnings("unchecked") T o = (T) ref.get();
            if (o != null) onAny.accept(o);
            else drainRefQueue();
        });
        anyListeners.add(e);
        return () -> anyListeners.remove(e);
    }

    public <T> AutoCloseable subscribeDeltaWeak(T owner, QuadConsumer<T, IStackKey<?>, Long, Boolean> onDelta)
    {
        if (owner == null || onDelta == null) throw new IllegalArgumentException();
        drainRefQueue();
        OwnerRef ref = new OwnerRef(owner, refQueue);
        DeltaEntry e = new DeltaEntry(ref, (type, size, insert) -> {
            @SuppressWarnings("unchecked") T o = (T) ref.get();
            if (o != null) onDelta.accept(o, type, size, insert);
            else drainRefQueue();
        });
        deltaListeners.add(e);
        return () -> deltaListeners.remove(e);
    }

    protected void fireChange()
    {
        if (inDeltaContext()) return;
        drainRefQueue();
        for (AnyEntry e : anyListeners)
        {
            try
            {
                e.listener.onAnyChange();
            }
            catch (Throwable ignored)
            {
            }
        }
    }

    protected void fireDelta(IStackKey<?> type, long size, boolean insert)
    {
        drainRefQueue();
        for (DeltaEntry e : deltaListeners)
        {
            try
            {
                e.listener.onDelta(type, size, insert);
            }
            catch (Throwable ignored)
            {
            }
        }
    }

    private void drainRefQueue()
    {
        OwnerRef ref;
        while ((ref = (OwnerRef) refQueue.poll()) != null)
        {
            OwnerRef dead = ref;
            anyListeners.removeIf(e -> e.ownerRef == dead);
            deltaListeners.removeIf(e -> e.ownerRef == dead);
        }
    }

    /* ---- Lifecycle: common entry points for subclasses to override ---- */
    @Override
    public void onChange()
    {
        fireChange();
    }

    protected void onContentChanged(IStackKey<?> type, long size, boolean insert)
    {
        beginDeltaContext();
        try
        {
            onChange();
        }
        finally
        {
            endDeltaContext();
        }
        fireDelta(type, size, insert);
    }

    /* ---- IStackHandler implementation (general) ---- */
    @Override
    public List<KeyAmount> getStorage()
    {
        return entriesView;
    }

    @Override
    public void clearStorage()
    {
        resetContents();
        onChange();
    }

    private void resetContents()
    {
        storage.clear();
        slotIndex.clear();
        posMap.clear();
        key2stackMap.clear();
        type2buckets.clear();
        tag2stackMap.clear();
        tagIndexGeneration = -1;
        joinOrder.clear();
        encodedKeys.clear();
        loadedKeys.clear();
        creationTimeMap.clear();
        lastModifiedTimeMap.clear();
    }

    @Override
    public @NotNull KeyAmount getStackBySlot(int slot)
    {
        if (slot < 0 || slot >= slotIndex.size()) return new KeyAmount(EmptyStackKey.INSTANCE, 0L);
        IStackKey<?> key = slotIndex.get(slot);
        return new KeyAmount(key, storage.getOrDefault(key, 0L));
    }

    @Override
    public @NotNull KeyAmount getStackByKey(IStackKey<?> key)
    {
        if (key == null) return new KeyAmount(EmptyStackKey.INSTANCE, 0L);
        return new KeyAmount(key, storage.getOrDefault(key, 0L));
    }

    @Override
    public boolean hasStack(IStackKey<?> key)
    {
        if (key == null) return false;
        if (this.zeroPolicy == ZeroPolicy.KEEP_ZERO)
        {
            return storage.containsKey(key);
        }
        return storage.getOrDefault(key, 0L) > 0L;
    }

    public long setAmountByKey(IStackKey<?> key, long amount)
    {
        if (key == null) return 0L;

        long current = storage.getOrDefault(key, 0L);
        long target = Math.max(0L, Math.min(amount, slotCapacity));
        if (target == current) return current;

        if (target == 0L)
        {
            if (zeroPolicy == ZeroPolicy.REMOVE_ON_ZERO)
            {
                if (current > 0L || posMap.containsKey(key))
                {
                    storage.remove(key);
                    removeFromIndex(key);
                    // Modification time: amount changed
                    if (uiTimestampPolicy == UiTimestampPolicy.AUTO)
                    {
                        lastModifiedTimeMap.put(key, nowMillis());
                    }
                    onContentChanged(key, current, false);
                }
            }
            else
            { // KEEP_ZERO policy: retain zero-amount keys
                storage.put(key, 0L);
                ensureInIndex(key); // ensureInIndex records the initial slot creation time
                if (uiTimestampPolicy == UiTimestampPolicy.AUTO)
                {
                    lastModifiedTimeMap.put(key, nowMillis());
                }
                long delta = current; // Remove all
                if (delta > 0L) onContentChanged(key, delta, false);
            }
            return 0L;
        }

        // The following handles target greater than 0
        boolean isNew = (current == 0L) && !posMap.containsKey(key);
        if (isNew && slotIndex.size() >= slotMaxSize)
        {
            return current;
        }
        storage.put(key, target);
        ensureInIndex(key);
        if (uiTimestampPolicy == UiTimestampPolicy.AUTO)
        {
            lastModifiedTimeMap.put(key, nowMillis());
        }
        long delta = Math.abs(target - current);
        if (delta > 0L) onContentChanged(key, delta, target > current);
        return target;
    }

    @Override
    public void setStackDirectly(int slot, IStackKey<?> newKey, long amount)
    {
        if (slot < 0 || slot >= slotIndex.size()) return;

        IStackKey<?> oldKey = slotIndex.get(slot);
        long target = Math.max(0L, amount);

        if (Objects.equals(oldKey, newKey))
        {
            setAmountByKey(oldKey, target);
            return;
        }

        long oldAmt = storage.getOrDefault(oldKey, 0L);
        if (zeroPolicy == ZeroPolicy.REMOVE_ON_ZERO)
        {
            storage.remove(oldKey);
            removeFromIndex(oldKey);
        }
        else
        {
            storage.put(oldKey, 0L);
            // Retain the index
        }
        if (uiTimestampPolicy == UiTimestampPolicy.AUTO)
        {
            lastModifiedTimeMap.put(oldKey, nowMillis());
        }
        if (oldAmt > 0L) onContentChanged(oldKey, oldAmt, false);

        if (newKey != null)
        {
            setAmountByKey(newKey, target);
            if (uiTimestampPolicy == UiTimestampPolicy.AUTO)
            {
                lastModifiedTimeMap.put(newKey, nowMillis());
            }
        }
    }

    @Override
    public void addStackDirectly(IStackKey<?> key, long amount)
    {
        insert(key, amount, false);
    }

    protected long insertionLimit(IStackKey<?> key)
    {
        return slotCapacity;
    }

    @Override
    public @NotNull KeyAmount insert(int slot, IStackKey<?> key, long amount, boolean simulate)
    {
        return insert(key, amount, simulate);
    }

    @Override
    public @NotNull KeyAmount insert(IStackKey<?> key, long amount, boolean simulate)
    {
        if (key == null) return new KeyAmount(EmptyStackKey.INSTANCE, Math.max(0L, amount));
        long add = Math.max(0L, amount);
        if (add == 0L) return new KeyAmount(key, 0L);

        long current = storage.getOrDefault(key, 0L);
        boolean needNewSlot = (current == 0L) && !posMap.containsKey(key);
        if (needNewSlot && slotIndex.size() >= slotMaxSize)
        {
            return new KeyAmount(key, add);
        }

        long cap = insertionLimit(key);
        long room = cap <= current ? 0L : (cap - current);
        if (room <= 0L) return new KeyAmount(key, add);

        long actual = Math.min(room, add);
        long leftover = add - actual;

        if (!simulate)
        {
            storage.put(key, current + actual);
            ensureInIndex(key);
            if (uiTimestampPolicy == UiTimestampPolicy.AUTO)
            {
                lastModifiedTimeMap.put(key, nowMillis());
            }
            onContentChanged(key, actual, true);
        }
        return new KeyAmount(key, leftover);
    }

    private @NotNull KeyAmount extractByKey(IStackKey<?> key, long count, boolean simulate)
    {
        long current = storage.getOrDefault(key, 0L);
        if (current <= 0L) return new KeyAmount(key, 0L);

        long take = Math.min(count, current);
        if (!simulate)
        {
            long left = current - take;
            if (left == 0L)
            {
                if (uiTimestampPolicy == UiTimestampPolicy.AUTO)
                {
                    lastModifiedTimeMap.put(key, nowMillis());
                }
                if (zeroPolicy == ZeroPolicy.REMOVE_ON_ZERO)
                {
                    storage.remove(key);
                    removeFromIndex(key);
                }
                else
                {
                    storage.put(key, 0L);
                    ensureInIndex(key);
                }
            }
            else
            {
                storage.put(key, left);
                if (uiTimestampPolicy == UiTimestampPolicy.AUTO)
                {
                    lastModifiedTimeMap.put(key, nowMillis());
                }
            }
            onContentChanged(key, take, false);
        }
        return new KeyAmount(key, take);
    }

    @Override
    public @NotNull KeyAmount extract(int slot, long count, boolean simulate)
    {
        if (slot < 0 || slot >= slotIndex.size() || count <= 0L)
        {
            return new KeyAmount(EmptyStackKey.INSTANCE, 0L);
        }
        IStackKey<?> key = slotIndex.get(slot);
        return extractByKey(key, count, simulate);
    }

    /**
     * For fuzzy matches, choose the variant with the largest amount, or the earliest added if tied
     */
    @Override
    public @NotNull KeyAmount extract(IStackKey<?> key, long amount, boolean simulate, boolean fuzzy)
    {
        if (fuzzy && key != null)
        {
            key = mostAbundantVariant(key);
        }
        if (key == null || amount <= 0L) return new KeyAmount(EmptyStackKey.INSTANCE, 0L);
        return extractByKey(key, amount, simulate);
    }

    /**
     * The fuzzy-matching variant with the largest amount; ties favor the earliest added, or null if none
     */
    protected @Nullable IStackKey<?> mostAbundantVariant(IStackKey<?> key)
    {
        FuzzyVariants variants = fuzzyVariants(key);
        if (variants == null) return null;
        IStackKey<?> best = null;
        long most = 0L;
        for (Variant entry = variants.first; entry != null; entry = entry.next)
        {
            IStackKey<?> variant = entry.key;
            long amount = storage.getOrDefault(variant, 0L);
            if (amount > most && variant.isSame(key))
            {
                most = amount;
                best = variant;
            }
        }
        return best;
    }

    /** Count matching stock up to the requested limit without collecting the variants. */
    public long fuzzyAmount(IStackKey<?> key, long limit)
    {
        if (key == null || limit <= 0L) return 0L;
        if (storage.getOrDefault(key, 0L) >= limit) return limit;
        FuzzyVariants variants = fuzzyVariants(key);
        if (variants == null) return 0L;
        long total = 0L;
        for (Variant entry = variants.first; entry != null; entry = entry.next)
        {
            IStackKey<?> variant = entry.key;
            long amount = storage.getOrDefault(variant, 0L);
            if (amount <= 0L || !variant.isSame(key)) continue;
            if (amount >= limit - total) return limit;
            total += amount;
        }
        return total;
    }

    @Override
    public List<KeyAmount> getFuzzyMatches(IStackKey<?> key)
    {
        if (key == null) return List.of();
        FuzzyVariants variants = fuzzyVariants(key);
        if (variants == null) return List.of();
        List<KeyAmount> out = new ArrayList<>(variants.byOrder.size());
        for (Variant entry = variants.first; entry != null; entry = entry.next)
        {
            IStackKey<?> variant = entry.key;
            long amount = storage.getOrDefault(variant, 0L);
            if (amount > 0L && variant.isSame(key)) out.add(new KeyAmount(variant, amount));
        }
        return out;
    }

    public @NotNull KeyAmount extract(TagKey<?> tagKey, long amount, boolean simulate)
    {
        var key = tagIndex().get(tagKey).stream().findFirst();
        if (key.isEmpty() || amount <= 0L) return new KeyAmount(EmptyStackKey.INSTANCE, 0L);
        return extractByKey(key.get(), amount, simulate);
    }

    /**
     * Tag-to-resource index, built on first call and rebuilt after tags reload
     */
    protected Multimap<TagKey<?>, IStackKey<?>> tagIndex()
    {
        if (tagIndexGeneration != tagGeneration)
        {
            tag2stackMap.clear();
            for (IStackKey<?> key : slotIndex)
            {
                key.getTags().forEach(tag -> tag2stackMap.put(tag, key));
            }
            tagIndexGeneration = tagGeneration;
        }
        return tag2stackMap;
    }

    /**
     * Call after tags reload to rebuild every storage tag index on next use
     */
    public static void invalidateTagIndexes()
    {
        tagGeneration++;
    }

    public static int tagGeneration()
    {
        return tagGeneration;
    }

    /**
     * Add an amount directly, bypassing insert hooks and capacity and type limits, for loading saves and merging networks.
     * Sends incremental notifications only; the caller invokes {@link #onChange()} after a batch.
     */
    public void restore(IStackKey<?> key, long amount)
    {
        if (key == null || key.isEmpty() || amount <= 0L) return;
        add(key, amount);
        fireDelta(key, amount, true);
    }

    private void add(IStackKey<?> key, long amount)
    {
        long current = storage.getOrDefault(key, 0L);
        long next = current + amount;
        storage.put(key, next < 0L ? Long.MAX_VALUE : next);
        ensureInIndex(key);
        if (uiTimestampPolicy == UiTimestampPolicy.AUTO)
        {
            lastModifiedTimeMap.put(key, nowMillis());
        }
    }

    /**
     * Move everything from another storage here in one step, for merging networks. Bypasses insert hooks and limits, and the other storage accepts nothing afterwards.
     * Tells nobody, so the caller must call {@link #announce} with the returned resources when both networks are in their final state.
     */
    public List<KeyAmount> takeAll(AbstractUnorderedStackHandler other)
    {
        List<KeyAmount> contents = List.copyOf(other.getStorage());
        other.slotCapacity = 0L;
        other.slotMaxSize = 0;
        other.resetContents();
        for (KeyAmount stack : contents)
            add(stack.key(), stack.amount());
        return contents;
    }

    /**
     * Tell listeners about resources that {@link #takeAll} added
     */
    public void announce(List<KeyAmount> added)
    {
        for (KeyAmount stack : added)
            fireDelta(stack.key(), stack.amount(), true);
        onChange();
    }

    @Override
    public long getSlotCapacity(int slot)
    {
        return slotCapacity;
    }

    @Override
    public boolean isStackValid(int slot, IStackKey<?> key)
    {
        return true;
    }

    @Override
    public boolean isEmpty()
    {
        return slotIndex.isEmpty();
    }

    /* ---- Undo: restore a resource to its state before a change when a transaction rolls back ---- */

    /**
     * State of a resource before a change. Position and time are recorded too, preserving slot read order after restoration.
     */
    protected record EntryState(IStackKey<?> key, long amount, int slot, int bucketSlot, long order, @Nullable Long created,
                                @Nullable Long modified, @Nullable CompoundTag encoded, @Nullable Tag loaded)
    {
    }

    protected final EntryState captureEntry(IStackKey<?> key)
    {
        Integer slot = posMap.get(key);
        if (slot == null)
            return new EntryState(key, 0L, -1, -1, -1L, null, null, null, null);
        return new EntryState(key, storage.getOrDefault(key, 0L), slot, bucketOf(key.getTypeId()).pos.get(key), joinOrder.get(key),
                creationTimeMap.get(key), lastModifiedTimeMap.get(key), encodedKeys.get(key), loadedKeys.get(key));
    }

    /**
     * Undo a change by adjusting the amount in reverse by change, preserving other changes to the same resource made meanwhile.
     * Transaction changes were not reported to anyone, so undo does not notify either.
     *
     * @param change amount changed at the time, positive for an increase
     */
    protected final void revertEntry(EntryState before, long change)
    {
        IStackKey<?> key = before.key();
        long current = storage.getOrDefault(key, 0L);
        // Something else may have filled the space that a withdrawal left, so stop at the largest amount instead of overflowing
        long target = change < 0L && current > Long.MAX_VALUE + change ? Long.MAX_VALUE : Math.max(0L, current - change);
        if (target == 0L && (before.slot() < 0 || zeroPolicy == ZeroPolicy.REMOVE_ON_ZERO))
        {
            storage.remove(key);
            removeFromIndex(key);
        }
        else
        {
            boolean gone = !posMap.containsKey(key);
            storage.put(key, target);
            ensureInIndex(key);
            if (gone && before.slot() >= 0)
            {
                swapSlots(posMap.get(key), before.slot());
                bucketOf(key.getTypeId()).swap(key, before.bucketSlot());
                leaveFuzzyGroup(key);
                joinFuzzyGroup(key, before.order());
                if (before.encoded() != null) encodedKeys.put(key, before.encoded());
                if (before.loaded() != null) loadedKeys.put(key, before.loaded());
            }
            if (before.created() != null) creationTimeMap.put(key, before.created());
            if (before.modified() != null) lastModifiedTimeMap.put(key, before.modified());
        }
    }

    private void swapSlots(int a, int b)
    {
        if (a == b || b >= slotIndex.size()) return;
        Collections.swap(slotIndex, a, b);
        posMap.put(slotIndex.get(a), a);
        posMap.put(slotIndex.get(b), b);
    }

    private static final class Variant
    {
        final IStackKey<?> key;
        @Nullable Variant next;

        Variant(IStackKey<?> key, @Nullable Variant next)
        {
            this.key = key;
            this.next = next;
        }
    }

    // Polling emitters follow the links without allocating an iterator. The tree locates
    // the previous variant when a transaction restores a key at its original position.
    private static final class FuzzyVariants
    {
        final TreeMap<Long, Variant> byOrder = new TreeMap<>();
        @Nullable Variant first;
        int complexItems;

        void add(long order, IStackKey<?> key)
        {
            if (key instanceof ItemStackKey item && !item.hasSimpleStackingKey())
                complexItems++;
            var previous = byOrder.lowerEntry(order);
            Variant entry = new Variant(key, previous == null ? first : previous.getValue().next);
            if (previous == null)
                first = entry;
            else
                previous.getValue().next = entry;
            byOrder.put(order, entry);
        }

        void remove(long order)
        {
            Variant entry = byOrder.remove(order);
            if (entry.key instanceof ItemStackKey item && !item.hasSimpleStackingKey())
                complexItems--;
            if (first == entry)
                first = entry.next;
            else
                byOrder.lowerEntry(order).getValue().next = entry.next;
        }
    }

    private @Nullable FuzzyVariants fuzzyVariants(IStackKey<?> key)
    {
        TypeBucket bucket = type2buckets.get(key.getTypeId());
        return bucket == null ? null : bucket.fuzzyIndex.get(key.fuzzyGroup());
    }

    private void joinFuzzyGroup(IStackKey<?> key, long order)
    {
        joinOrder.put(key, order);
        bucketOf(key.getTypeId()).fuzzyIndex.computeIfAbsent(key.fuzzyGroup(), g -> new FuzzyVariants()).add(order, key);
    }

    private void leaveFuzzyGroup(IStackKey<?> key)
    {
        Long order = joinOrder.remove(key);
        if (order == null) return;
        var fuzzyIndex = bucketOf(key.getTypeId()).fuzzyIndex;
        Object group = key.fuzzyGroup();
        FuzzyVariants variants = fuzzyIndex.get(group);
        variants.remove(order);
        if (variants.first == null) fuzzyIndex.remove(group);
    }

    /* ---- Index maintenance: O(1) swap with last ---- */
    protected void ensureInIndex(IStackKey<?> key)
    {
        if (posMap.containsKey(key)) return;
        int idx = slotIndex.size();
        slotIndex.add(key);
        posMap.put(key, idx);
        bucketOf(key.getTypeId()).add(key);
        joinFuzzyGroup(key, nextJoinOrder++);
        if (tagIndexGeneration == tagGeneration)
        {
            key.getTags().forEach(tag -> tag2stackMap.put(tag, key));
        }
        // New slot creation time
        if (uiTimestampPolicy == UiTimestampPolicy.AUTO)
        {
            creationTimeMap.put(key, nowMillis());
        }
    }

    protected void removeFromIndex(IStackKey<?> key)
    {
        Integer pos = posMap.remove(key);
        if (pos == null) return;
        int last = slotIndex.size() - 1;
        if (pos != last)
        {
            IStackKey<?> tail = slotIndex.get(last);
            slotIndex.set(pos, tail);
            posMap.put(tail, pos);
        }
        slotIndex.remove(last);
        bucketOf(key.getTypeId()).remove(key);
        key2stackMap.remove(key);
        leaveFuzzyGroup(key);
        if (tagIndexGeneration == tagGeneration)
        {
            key.getTags().forEach(tag -> tag2stackMap.remove(tag, key));
        }
        encodedKeys.remove(key);
        loadedKeys.remove(key);
        // Remove timestamps with the slot to avoid unbounded growth
        creationTimeMap.remove(key);
        lastModifiedTimeMap.remove(key);
    }

    /* ---- Type buckets ---- */
    public static final class TypeBucket
    {
        // Keep the fuzzy groups by type so a lookup needs no composite key.
        private final Map<Object, FuzzyVariants> fuzzyIndex = new HashMap<>();
        private @Nullable List<IStackKey<?>> snapshot;
        final ArrayList<IStackKey<?>> keys = new ArrayList<>();
        final Map<IStackKey<?>, Integer> pos = new HashMap<>();

        void add(IStackKey<?> k)
        {
            if (pos.containsKey(k)) return;
            int i = keys.size();
            snapshot = null;
            keys.add(k);
            pos.put(k, i);
        }

        void remove(IStackKey<?> k)
        {
            Integer p = pos.remove(k);
            if (p == null) return;
            snapshot = null;
            int last = keys.size() - 1;
            if (p != last)
            {
                IStackKey<?> tail = keys.get(last);
                keys.set(p, tail);
                pos.put(tail, p);
            }
            keys.remove(last);
        }

        void swap(IStackKey<?> k, int to)
        {
            Integer from = pos.get(k);
            if (from == null || from == to || to >= keys.size()) return;
            snapshot = null;
            Collections.swap(keys, from, to);
            pos.put(keys.get(from), from);
            pos.put(k, to);
        }

        public int size()
        {
            return keys.size();
        }

        public IStackKey<?> get(int i)
        {
            return keys.get(i);
        }

        /**
         * All keys at this moment; later additions and removals do not affect the copy.
         */
        public List<IStackKey<?>> snapshot()
        {
            if (snapshot == null)
                snapshot = List.copyOf(keys);
            return snapshot;
        }

        public List<IStackKey<?>> copy()
        {
            return new ArrayList<>(keys);
        }
    }

    // Add-ons built for 0.9.1.3 call this signature.
    public @Nullable List<ItemStackKey> hopperCandidates(HopperBlockEntity hopper)
    {
        return hopperCandidates((Hopper) hopper);
    }

    /**
     * A vanilla hopper or hopper minecart with no empty slots can only stack items it already holds.
     * Return null to keep the full handler when component equality may differ from key equality.
     */
    public @Nullable List<ItemStackKey> hopperCandidates(Hopper hopper)
    {
        for (int i = 0; i < hopper.getContainerSize(); i++)
            if (hopper.getItem(i).isEmpty()) return null;

        TypeBucket bucket = type2buckets.get(ItemStackKey.ID);
        if (bucket == null) return List.of();
        TreeMap<Integer, ItemStackKey> matches = new TreeMap<>();
        for (int i = 0; i < hopper.getContainerSize(); i++)
        {
            var stack = hopper.getItem(i);
            if (stack.getCount() >= stack.getMaxStackSize()) continue;
            FuzzyVariants variants = bucket.fuzzyIndex.get(stack.getItem());
            if (variants == null) continue;
            ItemStackKey key = new ItemStackKey(stack);
            if (variants.complexItems != 0 || !key.hasSimpleStackingKey()) return null;
            Integer index = bucket.pos.get(key);
            if (index != null && bucket.get(index) instanceof ItemStackKey stored)
                matches.put(index, stored);
        }
        return List.copyOf(matches.values());
    }

    protected TypeBucket bucketOf(Identifier type)
    {
        return type2buckets.computeIfAbsent(type, t -> new TypeBucket());
    }

    public Optional<TypeBucket> getBucket(Identifier type)
    {
        return Optional.ofNullable(type2buckets.get(type));
    }

    /**
     * Stack exposed externally. The same object is returned for each resource, created on first read; null if absent from storage.
     */
    public Object getOutStackByKey(IStackKey<?> key)
    {
        Object out = key2stackMap.get(key);
        if (out == null && key != null && posMap.containsKey(key))
        {
            out = key.copyStack();
            key2stackMap.put(key, out);
        }
        return out;
    }

    /* ---- NBT serialization (new format only) ---- */
    public CompoundTag serializeNBT(HolderGetter.Provider provider)
    {
        CompoundTag tag = new CompoundTag();
        LegacyItemData.markVersion(tag, LegacyItemData.currentVersion());
        tag.putLong("slot_capacity", this.slotCapacity);
        tag.putInt("slot_max_size", this.slotMaxSize);

        ListTag stacksTag = new ListTag();
        final boolean writeZero = (zeroPolicy == ZeroPolicy.KEEP_ZERO);
        final DynamicOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, provider);
        if (encodedProvider != provider)
        {
            encodedKeys.clear();
            encodedProvider = provider;
        }

        for (Map.Entry<IStackKey<?>, Long> entry : storage.entrySet())
        {
            IStackKey<?> key = entry.getKey();
            long value = entry.getValue();
            if (key == null || key.isEmpty()) continue;
            if (!writeZero && value <= 0L) continue;

            CompoundTag ct = encodedKeys.get(key);
            if (ct == null)
            {
                // An encoding failure does not interrupt the save: write back the original data from loading, or wrap it as error data
                ErrorData.Saved saved = ErrorData.encodeForSave(key, ops, loadedKeys.get(key));
                if (saved == null) continue;
                if (!(saved.tag() instanceof CompoundTag encodedTag))
                {
                    BeyondDimensions.LOGGER.warn("Encoded IStackKey is not a CompoundTag: {} | key={}",
                            saved.tag().getClass().getName(), key);
                    continue;
                }
                if (saved.encoded()) loadedKeys.remove(key);
                ct = encodedTag;
                encodedKeys.put(key, ct);
            }

            CompoundTag stackTag = new CompoundTag();
            stackTag.put("key", ct);
            stackTag.putLong("amount", value);
            stacksTag.add(stackTag);
        }

        tag.put("stacks", stacksTag);
        return tag;
    }

    /* ---- NBT deserialization (new format first, legacy compatible) ---- */

    /**
     * Load entries as saved, bypassing insert hooks and capacity and type limits; wrap unparseable resources as error data
     */
    public void deserializeNBT(HolderGetter.Provider provider, CompoundTag tag)
    {
        try (ErrorData.Report ignored = ErrorData.report("storage"))
        {
            readEntries(provider, tag);
        }
        onChange();
    }

    private void readEntries(HolderGetter.Provider provider, CompoundTag tag)
    {
        resetContents();
        LegacyItemData.updateStorage(tag);

        slotCapacity = tag.getLongOr("slot_capacity", Long.MAX_VALUE);
        slotMaxSize = tag.getIntOr("slot_max_size", Integer.MAX_VALUE);

        final DynamicOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, provider);

        ListTag stacksNew = tag.getListOrEmpty("stacks");
        if (!stacksNew.isEmpty())
        {
            for (int i = 0; i < stacksNew.size(); i++)
            {
                Tag el = stacksNew.get(i);
                if (!(el instanceof CompoundTag stackTag)) continue;

                long amount = stackTag.getLongOr("amount", 0);
                Tag keyTag = stackTag.get("key");
                if (keyTag == null) continue;

                try
                {
                    IStackKey<?> key = IStackKey.CODEC.parse(ops, keyTag).getOrThrow();
                    Tag overflow = ErrorData.overflowKey(key);
                    if (overflow != null)
                    {
                        keyTag = overflow;
                        key = IStackKey.CODEC.parse(ops, keyTag).getOrThrow();
                    }
                    acceptLoaded(key, amount, keyTag);
                }
                catch (Throwable t)
                {
                    BeyondDimensions.LOGGER.warn("Error while decoding new-format entry {}: {}", i, t.toString());
                }
            }
        }
    }

    // Write loaded entries as usual and record each key's original saved data
    private void acceptLoaded(IStackKey<?> key, long amount, Tag raw)
    {
        // Data fixes can turn several distinct variants into one key.
        long room = Long.MAX_VALUE - storage.getOrDefault(key, 0L);
        if (amount > room)
        {
            long excess = amount - room;
            int part = 0;
            IStackKey<?> wrapped;
            do
            {
                wrapped = ErrorData.overflow(key, raw, part++);
            }
            while (storage.containsKey(wrapped));
            acceptEntry(wrapped, excess);
            ErrorData.reportOverflow(key, excess);
            amount = room;
        }
        acceptEntry(key, amount);
        if (key != null && !key.isEmpty()) loadedKeys.put(key, raw);
    }

    /* ---- Helper: write decoded (key, amount) to the current structure as-is, including zero values and UI timestamp policy ---- */
    private void acceptEntry(IStackKey<?> key, long amount)
    {
        if (key == null || key.isEmpty()) return;

        if (amount <= 0L)
        {
            if (zeroPolicy == ZeroPolicy.KEEP_ZERO && !storage.containsKey(key))
            {
                storage.put(key, 0L);
                ensureInIndex(key);
            }
        }
        else
        {
            restore(key, amount);
        }

        if (uiTimestampPolicy == UiTimestampPolicy.AUTO)
        {
            long now = nowMillis();
            creationTimeMap.put(key, now);
            lastModifiedTimeMap.put(key, now);
        }
    }

    /* ---- Convenience settings ---- */
    public void setSlotCapacity(long capacity)
    {
        this.slotCapacity = capacity;
        onChange();
    }

    public void setSlotMaxSize(int maxSize)
    {
        this.slotMaxSize = maxSize;
        onChange();
    }

    public boolean isFullSlotsSize()
    {
        return slotIndex.size() >= slotMaxSize;
    }
}
