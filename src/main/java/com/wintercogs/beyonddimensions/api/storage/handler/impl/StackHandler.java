package com.wintercogs.beyonddimensions.api.storage.handler.impl;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.storage.handler.IStackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.ErrorData;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EmptyStackKey;
import com.wintercogs.beyonddimensions.util.LegacyItemData;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * Ordered, fixed-slot stack container implementation (like a chest).
 * - Fixed slot count; the same Key may occupy multiple slots (unlike a virtual container).
 * - Array storage, multi-level indexes (type and exact Key buckets), and a BitSet to locate empty slots quickly.
 * - insert(key, ...) merges existing slots with the same Key before filling empty slots.
 * - insert(slot, ...) tries only the specified slot.
 */
public class StackHandler implements IStackHandler
{

    private static final MapCodec<StackHandler> TYPE_CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    KeyAmount.CODEC.listOf().fieldOf("stacks")
                            .forGetter(sh -> {
                                ArrayList<KeyAmount> list = new ArrayList<>(sh.size);
                                for (int i = 0; i < sh.size; i++)
                                {
                                    list.add(new KeyAmount(sh.keys[i], sh.amounts[i]));
                                }
                                return list;
                            })
            ).apply(instance, StackHandler::new)
    );

    public static final Codec<StackHandler> CODEC = TYPE_CODEC.codec();

    /* ---- Basic storage (fixed size) ---- */

    private final int size;

    /**
     * Key in each slot (EmptyStackKey.INSTANCE means empty; null is not used)
     */
    private final IStackKey<?>[] keys;

    /**
     * Amount in each slot (empty slots must be 0, synchronized with keys)
     */
    private final long[] amounts;

    /**
     * Original saved data for each loaded resource, written back if encoding fails; no longer needed after a successful encoding
     */
    private final Map<IStackKey<?>, Tag> loadedKeys = new HashMap<>();

    /**
     * key -> stored object mapping (type only, not amount; EmptyStackKey is not cached)
     */
    private final Map<IStackKey<?>, Object> key2stackMap = new HashMap<>();

    /* ---- Read-only view ---- */

    private final List<KeyAmount> entriesView = Collections.unmodifiableList(new AbstractList<>()
    {
        @Override
        public KeyAmount get(int index)
        {
            if (index < 0 || index >= size) return new KeyAmount(EmptyStackKey.INSTANCE, 0L);
            IStackKey<?> k = keys[index];
            long amt = (k == EmptyStackKey.INSTANCE) ? 0L : amounts[index];
            return new KeyAmount(k, amt);
        }

        @Override
        public int size()
        {
            return size;
        }
    });

    /* ---- Indexes (type / exact Key / empty buckets) ---- */

    /**
     * A set of slots, always in ascending slot order. Capabilities access by index; order depends only on contents and is restored by rollback.
     */
    public static final class SlotBucket
    {
        private final ArrayList<Integer> slots = new ArrayList<>();

        void add(int slot)
        {
            int at = Collections.binarySearch(slots, slot);
            if (at < 0) slots.add(-at - 1, slot);
        }

        void remove(int slot)
        {
            int at = Collections.binarySearch(slots, slot);
            if (at >= 0) slots.remove(at);
        }

        public int size()
        {
            return slots.size();
        }

        public int get(int i)
        {
            return slots.get(i);
        }

        List<Integer> snapshot()
        {
            return new ArrayList<>(slots);
        } // Defensive copy
    }

    // typeId -> all non-empty slots of this type [excluding EmptyStackKey]
    private final Map<Identifier, SlotBucket> typeBuckets = new HashMap<>();

    private SlotBucket bucketOf(Identifier typeId)
    {
        return typeBuckets.computeIfAbsent(typeId, t -> new SlotBucket());
    }

    public Optional<SlotBucket> getBucket(Identifier typeId)
    {
        return Optional.ofNullable(typeBuckets.get(typeId));
    }

    // Exact Key -> all slots occupied by that Key (multiple slots per Key allowed) [including EmptyStackKey, an "empty bucket"]
    private final Map<IStackKey<?>, SlotBucket> keyBuckets = new HashMap<>();

    private SlotBucket bucketOf(IStackKey<?> key)
    {
        return keyBuckets.computeIfAbsent(key, k -> new SlotBucket());
    }

    public Optional<SlotBucket> getBucket(IStackKey<?> key)
    {
        return Optional.ofNullable(keyBuckets.get(key));
    }

    /* ---- Construction ---- */

    public StackHandler(int size)
    {
        this.size = Math.max(0, size);
        this.keys = new IStackKey<?>[this.size];
        this.amounts = new long[this.size];

        // Initially all empty: use EmptyStackKey.INSTANCE, not null
        Arrays.fill(this.keys, EmptyStackKey.INSTANCE);
        Arrays.fill(this.amounts, 0L);

        // Initialize the empty bucket: all slots are empty
        SlotBucket eb = bucketOf(EmptyStackKey.INSTANCE);
        for (int i = 0; i < this.size; i++)
        {
            eb.add(i);
        }
    }

    public StackHandler(List<KeyAmount> stacks)
    {
        this(stacks.size());
        for (int i = 0; i < this.size; i++)
        {
            KeyAmount ka = stacks.get(i);
            if (ka != null)
            {
                setStackDirectly(i, ka.key(), ka.amount());
            }
            else
            {
                setStackDirectly(i, EmptyStackKey.INSTANCE, 0);
            }
        }
    }

    /* ---- IStackHandler implementation ---- */

    @Override
    public List<KeyAmount> getStorage()
    {
        return entriesView;
    }

    @Override
    public void onChange()
    { /* Override as needed (saving, dirty flag, events) */ }

    @Override
    public int getSlots()
    {
        return size;
    }

    @Override
    public void clearStorage()
    {
        // Clear the arrays (using EmptyStackKey.INSTANCE as the empty marker)
        Arrays.fill(keys, EmptyStackKey.INSTANCE);
        Arrays.fill(amounts, 0L);

        // Clear indexes
        typeBuckets.clear();
        keyBuckets.clear();

        // Clear the external type cache
        key2stackMap.clear();

        // Rebuild the empty bucket
        SlotBucket eb = bucketOf(EmptyStackKey.INSTANCE);
        for (int i = 0; i < size; i++)
        {
            eb.add(i);
        }
        onChange();
    }

    @Override
    public @NotNull KeyAmount getStackBySlot(int slot)
    {
        if (slot < 0 || slot >= size) return new KeyAmount(EmptyStackKey.INSTANCE, 0L);
        IStackKey<?> k = keys[slot];
        return new KeyAmount(k, (k == EmptyStackKey.INSTANCE) ? 0L : amounts[slot]);
    }

    @Override
    public @NotNull KeyAmount getStackByKey(IStackKey<?> key)
    {
        if (key == null || key == EmptyStackKey.INSTANCE) return new KeyAmount(EmptyStackKey.INSTANCE, 0L);
        SlotBucket b = keyBuckets.get(key);
        if (b == null || b.size() == 0) return new KeyAmount(key, 0L);
        int slot = b.get(0); // First stack found
        return new KeyAmount(key, amounts[slot]);
    }

    @Override
    public boolean hasStack(IStackKey<?> key)
    {
        if (key == null || key == EmptyStackKey.INSTANCE) return false;
        SlotBucket b = keyBuckets.get(key);
        return b != null && b.size() > 0;
    }

    @Override
    public void setStackDirectly(int slot, IStackKey<?> key, long amount)
    {
        if (slot < 0 || slot >= size) return;

        // Remove the old slot mapping first (use get(), not a new bucket)
        IStackKey<?> oldKey = keys[slot];
        if (oldKey == EmptyStackKey.INSTANCE)
        {
            // Remove from the empty bucket
            SlotBucket eb = keyBuckets.get(EmptyStackKey.INSTANCE);
            if (eb != null) eb.remove(slot);
        }
        else
        {
            SlotBucket tb = typeBuckets.get(oldKey.getTypeId());
            if (tb != null)
            {
                tb.remove(slot);
                if (tb.size() == 0) typeBuckets.remove(oldKey.getTypeId());
            }
            SlotBucket kb = keyBuckets.get(oldKey);
            if (kb != null)
            {
                kb.remove(slot);
                if (kb.size() == 0) keyBuckets.remove(oldKey);
            }
        }

        // Empty or non-positive -> clear (always use EmptyStackKey.INSTANCE)
        if (key == null || key == EmptyStackKey.INSTANCE || amount <= 0L)
        {
            keys[slot] = EmptyStackKey.INSTANCE;
            amounts[slot] = 0L;

            // Add to the empty bucket
            bucketOf(EmptyStackKey.INSTANCE).add(slot);

            // Remove the external cache only when the container no longer has the old key
            removeFromIndex(oldKey);

            onChange();
            return;
        }

        long clamped = Math.max(0L, Math.min(amount, getSlotCapacity(slot)));
        if (clamped == 0L)
        {
            keys[slot] = EmptyStackKey.INSTANCE;
            amounts[slot] = 0L;

            // Add to the empty bucket
            bucketOf(EmptyStackKey.INSTANCE).add(slot);

            removeFromIndex(oldKey);

            onChange();
            return;
        }

        // Write the new key
        keys[slot] = key;
        amounts[slot] = clamped;

        // Remove from the empty bucket
        SlotBucket eb = keyBuckets.get(EmptyStackKey.INSTANCE);
        if (eb != null) eb.remove(slot);

        // Create new mappings (non-empty keys only)
        bucketOf(key.getTypeId()).add(slot);
        bucketOf(key).add(slot);
        ensureInIndex(key);

        // If changing keys, remove the old cache when no slots use it
        removeFromIndex(oldKey);

        onChange();
    }

    @Override
    public void addStackDirectly(IStackKey<?> key, long amount)
    {
        if (key == null || key == EmptyStackKey.INSTANCE || amount <= 0L) return;
        SlotBucket eb = keyBuckets.get(EmptyStackKey.INSTANCE);
        if (eb == null || eb.size() == 0) return; // No empty slot
        int empty = eb.get(0); // Insert into the first empty slot
        setStackDirectly(empty, key, amount);
    }

    @Override
    public @NotNull KeyAmount insert(int slot, IStackKey<?> key, long amount, boolean simulate)
    {
        if (key == null || key == EmptyStackKey.INSTANCE || amount <= 0L)
            return new KeyAmount(EmptyStackKey.INSTANCE, 0L);
        if (slot < 0 || slot >= size) return new KeyAmount(key, amount);
        if (!isStackValid(slot, key)) return new KeyAmount(key, amount);

        long left = amount;

        IStackKey<?> curKey = keys[slot];
        if (curKey == EmptyStackKey.INSTANCE)
        {
            long cap = Math.min(key.getVanillaMaxStackSize(), getSlotCapacity(slot));
            long ins = Math.min(left, cap);
            if (ins <= 0) return new KeyAmount(key, left);
            if (!simulate)
            {
                keys[slot] = key;
                amounts[slot] = ins;

                // Remove from the empty bucket
                SlotBucket eb = keyBuckets.get(EmptyStackKey.INSTANCE);
                if (eb != null) eb.remove(slot);

                bucketOf(key.getTypeId()).add(slot);
                bucketOf(key).add(slot);
                ensureInIndex(key);
                onChange();
            }
            left -= ins;
            return new KeyAmount(key, left);
        }

        // Non-empty: types must match (identical Key)
        if (!curKey.equals(key))
        {
            return new KeyAmount(key, left);
        }

        long cap = Math.min(key.getVanillaMaxStackSize(), getSlotCapacity(slot));
        long room = Math.max(0L, cap - amounts[slot]);
        long ins = Math.min(left, room);
        if (ins <= 0) return new KeyAmount(key, left);
        if (!simulate)
        {
            amounts[slot] += ins;
            onChange();
        }
        left -= ins;
        return new KeyAmount(key, left);
    }

    @Override
    public @NotNull KeyAmount insert(IStackKey<?> key, long amount, boolean simulate)
    {
        if (key == null || key == EmptyStackKey.INSTANCE || amount <= 0L)
            return new KeyAmount(EmptyStackKey.INSTANCE, 0L);

        long left = amount;

        // First phase: merge slots with the same Key
        SlotBucket exact = keyBuckets.get(key);
        if (exact != null && exact.size() > 0)
        {
            List<Integer> slots = exact.snapshot(); // Snapshot
            for (int slot : slots)
            {
                if (left <= 0) break;
                long cap = Math.min(key.getVanillaMaxStackSize(), getSlotCapacity(slot));
                long room = Math.max(0L, cap - amounts[slot]);
                if (room <= 0) continue;
                long ins = Math.min(left, room);
                if (!simulate)
                {
                    amounts[slot] += ins;
                }
                left -= ins;
            }
        }

        // Second phase: fill empty slots (candidates from the empty bucket)
        if (left > 0)
        {
            SlotBucket eb = keyBuckets.get(EmptyStackKey.INSTANCE);
            if (eb != null && eb.size() > 0)
            {
                List<Integer> slots = eb.snapshot(); // Snapshot
                for (int idx : slots)
                {
                    if (left <= 0) break;
                    if (!isStackValid(idx, key)) continue;

                    long cap = Math.min(key.getVanillaMaxStackSize(), getSlotCapacity(idx));
                    long ins = Math.min(left, cap);
                    if (ins > 0)
                    {
                        if (!simulate)
                        {
                            keys[idx] = key;
                            amounts[idx] = ins;

                            // Remove from the empty bucket
                            eb.remove(idx);

                            bucketOf(key.getTypeId()).add(idx);
                            bucketOf(key).add(idx);
                            ensureInIndex(key);
                        }
                        left -= ins;
                    }
                }
            }
        }

        if (!simulate && left != amount)
        {
            onChange(); // Insertion by type may affect multiple slots; report one change
        }

        return new KeyAmount(key, left);
    }

    @Override
    public @NotNull KeyAmount extract(int slot, long count, boolean simulate)
    {
        if (slot < 0 || slot >= size || count <= 0L) return new KeyAmount(EmptyStackKey.INSTANCE, 0L);
        IStackKey<?> k = keys[slot];
        if (k == EmptyStackKey.INSTANCE) return new KeyAmount(EmptyStackKey.INSTANCE, 0L);

        long have = amounts[slot];
        long take = Math.min(count, have);
        if (take <= 0) return new KeyAmount(k, 0L);

        if (!simulate)
        {
            long left = have - take;
            if (left == 0L)
            {
                // Clear and maintain indexes
                SlotBucket tb = typeBuckets.get(k.getTypeId());
                if (tb != null)
                {
                    tb.remove(slot);
                    if (tb.size() == 0) typeBuckets.remove(k.getTypeId());
                }
                SlotBucket kb = keyBuckets.get(k);
                if (kb != null)
                {
                    kb.remove(slot);
                    if (kb.size() == 0) keyBuckets.remove(k);
                }
                keys[slot] = EmptyStackKey.INSTANCE;
                amounts[slot] = 0L;

                // Add to the empty bucket
                bucketOf(EmptyStackKey.INSTANCE).add(slot);

                // Remove the cache only when the container no longer has this key
                removeFromIndex(k);
            }
            else
            {
                amounts[slot] = left;
            }
            onChange();
        }
        return new KeyAmount(k, take);
    }

    /**
     * The fuzzy-matching variant with the largest combined amount across slots, or null if none
     */
    private @Nullable IStackKey<?> mostAbundantVariant(IStackKey<?> key)
    {
        IStackKey<?> best = null;
        long most = 0L;
        for (Map.Entry<IStackKey<?>, SlotBucket> entry : keyBuckets.entrySet())
        {
            IStackKey<?> variant = entry.getKey();
            if (variant == EmptyStackKey.INSTANCE || !variant.isSame(key)) continue;
            SlotBucket bucket = entry.getValue();
            long total = 0L;
            for (int i = 0; i < bucket.size(); i++)
            {
                total += amounts[bucket.get(i)];
            }
            if (total > most)
            {
                most = total;
                best = variant;
            }
        }
        return best;
    }

    /**
     * For fuzzy matches, choose the variant with the largest combined amount across slots
     */
    @Override
    public @NotNull KeyAmount extract(IStackKey<?> key, long amount, boolean simulate, boolean fuzzy)
    {
        var realKey = key;
        if (fuzzy)
        {
            realKey = mostAbundantVariant(key);
        }
        if (realKey == null || realKey == EmptyStackKey.INSTANCE || amount <= 0L)
        {
            return new KeyAmount(EmptyStackKey.INSTANCE, 0L);
        }
        SlotBucket exact = keyBuckets.get(realKey);
        if (exact == null || exact.size() == 0) return new KeyAmount(realKey, 0L);

        long need = amount;
        long taken = 0L;

        // Snapshot prevents structural changes during iteration
        List<Integer> slots = exact.snapshot();
        for (int slot : slots)
        {
            if (need <= 0) break;
            long have = amounts[slot];
            if (have <= 0) continue;
            long t = Math.min(need, have);

            if (!simulate)
            {
                long left = have - t;
                if (left == 0L)
                {
                    // Remove slot mapping
                    SlotBucket tb = typeBuckets.get(realKey.getTypeId());
                    if (tb != null)
                    {
                        tb.remove(slot);
                        if (tb.size() == 0) typeBuckets.remove(realKey.getTypeId());
                    }
                    SlotBucket kb = keyBuckets.get(realKey);
                    if (kb != null)
                    {
                        kb.remove(slot);
                        if (kb.size() == 0) keyBuckets.remove(realKey);
                    }
                    keys[slot] = EmptyStackKey.INSTANCE;
                    amounts[slot] = 0L;

                    // Add to the empty bucket
                    bucketOf(EmptyStackKey.INSTANCE).add(slot);

                    // Remove the cache only when the container no longer has this key
                    removeFromIndex(realKey);
                }
                else
                {
                    amounts[slot] = left;
                }
            }
            taken += t;
            need -= t;
        }

        if (!simulate && taken > 0) onChange();
        return new KeyAmount(realKey, taken);
    }

    @Override
    public long getSlotCapacity(int slot)
    {
        return Long.MAX_VALUE;
    }

    @Override
    public boolean isStackValid(int slot, IStackKey<?> key)
    {
        return key != null; // Override or use a policy for allowlists or denylists; empty keys are filtered outside
    }

    @Override
    public boolean isEmpty()
    {
        SlotBucket eb = keyBuckets.get(EmptyStackKey.INSTANCE);
        return eb != null && eb.size() == size;
    }

    // Saved slots beyond the current size, for example after the configured capacity was lowered. Saving writes them back unchanged.
    private final List<CompoundTag> hiddenSlots = new ArrayList<>();

    /**
     * Resources in saved slots beyond the current size, to hand out when the machine is removed
     */
    public List<KeyAmount> takeHiddenStacks(HolderGetter.Provider provider)
    {
        RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, provider);
        List<KeyAmount> taken = new ArrayList<>();
        // An entry that cannot be read stays, because a mod may be missing
        hiddenSlots.removeIf(entry -> KeyAmount.CODEC.parse(ops, entry).result().map(taken::add).orElse(false));
        taken.removeIf(KeyAmount::isEmpty);
        return taken;
    }

    /**
     * Save in the same format as {@link #CODEC}, with a data version. Encode each slot; write original loaded data or error data for failed resources.
     * A single resource cannot prevent the whole machine from being saved.
     */
    public CompoundTag serializeNBT(HolderGetter.Provider provider)
    {
        RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, provider);
        ListTag stacks = new ListTag();
        for (int i = 0; i < size; i++)
        {
            ErrorData.Saved key = ErrorData.encodeForSave(keys[i], ops, loadedKeys.get(keys[i]));
            CompoundTag entry = new CompoundTag();
            if (key == null)
            {
                // Skip resources that cannot even be stored as error data and mark the slot empty
                entry.put("key", IStackKey.CODEC.encodeStart(ops, EmptyStackKey.INSTANCE).getOrThrow());
                entry.putLong("amount", 0L);
            }
            else
            {
                if (key.encoded()) loadedKeys.remove(keys[i]);
                entry.put("key", key.tag());
                entry.putLong("amount", amounts[i]);
            }
            stacks.add(entry);
        }
        hiddenSlots.forEach(stacks::add);
        CompoundTag tag = new CompoundTag();
        LegacyItemData.markVersion(tag, LegacyItemData.currentVersion());
        tag.put("stacks", stacks);
        return tag;
    }

    /**
     * Load each slot and catch all errors. Wrap unparseable resources as error data in their original slots; log and leave empty if even that fails.
     * Also record the original saved data for each resource.
     */
    public void deserializeNBT(HolderGetter.Provider provider, CompoundTag tag)
    {
        clearStorage();
        loadedKeys.clear();
        hiddenSlots.clear();
        if (tag == null || tag.isEmpty()) return;
        LegacyItemData.updateStorage(tag);
        RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, provider);
        try (ErrorData.Report ignored = ErrorData.report("device storage"))
        {
            ListTag stacks = tag.getListOrEmpty("stacks");
            for (int i = size; i < stacks.size(); i++)
                hiddenSlots.add(stacks.getCompoundOrEmpty(i));
            for (int i = 0; i < Math.min(size, stacks.size()); i++)
            {
                CompoundTag entry = stacks.getCompoundOrEmpty(i);
                try
                {
                    KeyAmount slot = KeyAmount.CODEC.parse(ops, entry).getOrThrow();
                    setStackDirectly(i, slot.key(), slot.amount());
                    Tag raw = entry.get("key");
                    if (raw != null && !slot.key().isEmpty()) loadedKeys.put(slot.key(), raw);
                }
                catch (Throwable e)
                {
                    BeyondDimensions.LOGGER.warn("Skipped device storage slot {}: {}", i, e.toString());
                }
            }
        }
    }

    /* ================= Fabric transactions ================= */

    // The log belongs to the storage: multiple capabilities on it (such as different sides) share it so rollback restores the earliest state
    private final Map<Integer, SlotJournal> journals = new HashMap<>();

    /**
     * Call before changing this slot in a transaction to restore its current contents on rollback
     */
    public void recordSlot(int slot, TransactionContext transaction)
    {
        journals.computeIfAbsent(slot, SlotJournal::new).updateSnapshots(transaction);
    }

    private final class SlotJournal extends SnapshotParticipant<KeyAmount>
    {
        private final int slot;

        SlotJournal(int slot)
        {
            this.slot = slot;
        }

        @Override
        protected KeyAmount createSnapshot()
        {
            return getStackBySlot(slot);
        }

        @Override
        protected void readSnapshot(KeyAmount snapshot)
        {
            setStackDirectly(slot, snapshot.key(), snapshot.amount());
        }
    }

    private void ensureInIndex(IStackKey<?> key)
    {
        if (key != null && key != EmptyStackKey.INSTANCE && !key2stackMap.containsKey(key))
        {
            key2stackMap.put(key, key.copyStack());
        }
    }

    private void removeFromIndex(IStackKey<?> key)
    {
        if (key == null || key == EmptyStackKey.INSTANCE) return;

        // Does the container still have this key?
        SlotBucket kb = keyBuckets.get(key); // Do not use bucketOf(), which could create a bucket
        boolean stillPresent = (kb != null && kb.size() > 0);

        if (!stillPresent)
        {
            // Remove the bucket if empty to avoid leaks
            if (kb != null && kb.size() == 0)
            {
                keyBuckets.remove(key);
            }
            key2stackMap.remove(key); // Remove the cache only when completely absent
        }
    }

    /**
     * Get the cached stack for key and check its type yourself. Its count is unset; call setCount and copy it if caching.
     */
    public @Nullable Object getOutStackByKey(IStackKey<?> key)
    {
        return (key == null || key == EmptyStackKey.INSTANCE) ? null : key2stackMap.get(key);
    }
}
