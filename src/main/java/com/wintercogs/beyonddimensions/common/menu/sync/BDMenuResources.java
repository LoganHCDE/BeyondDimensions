package com.wintercogs.beyonddimensions.common.menu.sync;

import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu;
import com.wintercogs.beyonddimensions.common.menu.widget.slot.AbstractStackTypedSlot;
import com.wintercogs.beyonddimensions.common.menu.widget.slot.DisorderedSlotGroupSync;
import dev.compixel.forge.sync.MenuSync;
import dev.compixel.forge.sync.MinecraftSyncCodecs;
import dev.compixel.sync.state.SyncCodec;
import dev.compixel.sync.state.SyncCodecs;
import dev.compixel.sync.state.SyncMap;
import dev.compixel.sync.state.SyncSchema;

import java.util.*;

/**
 * Menu resource synchronization: the server assigns each resource a handle valid only within this menu,
 * then synchronizes the resource catalog, amounts in each slot group, and ordered slot contents as immutable key-value snapshots.
 * Ordinary amount changes visit only the changed resources.
 */
public final class BDMenuResources implements AutoCloseable
{
    /**
     * Resource catalog entry: a handle and its corresponding resource
     */
    public record Definition(long id, IStackKey<?> key)
    {
    }

    /**
     * One resource in a slot group
     */
    public record Ref(int group, long resource)
    {
    }

    /**
     * Counts and sorting timestamps for slot group resources
     */
    public record Amount(Ref ref, long count, long modified, long inserted)
    {
    }

    /**
     * Contents of an ordered slot; resource 0 means an empty slot
     */
    public record Ordered(int slot, int index, long resource, long count)
    {
    }

    // Resource actions may carry several large resource keys
    public static final int MAX_ACTION_BYTES = 8 * 1024 * 1024;

    private static final SyncCodec<Ref> REF = SyncCodec.of("beyonddimensions:resource_ref/1",
            (out, value) -> {
                out.writeInt(value.group());
                out.writeLong(value.resource());
            },
            in -> new Ref(in.readInt(), in.readLong()));

    private static final SyncCodec<Amount> AMOUNT = SyncCodec.of("beyonddimensions:resource_amount/1",
            (out, value) -> {
                REF.write(out, value.ref());
                out.writeLong(value.count());
                out.writeLong(value.modified());
                out.writeLong(value.inserted());
            },
            in -> new Amount(REF.read(in), in.readLong(), in.readLong(), in.readLong()));

    private static final SyncCodec<Ordered> ORDERED = SyncCodec.of("beyonddimensions:ordered_resource/1",
            (out, value) -> {
                out.writeInt(value.slot());
                out.writeInt(value.index());
                out.writeLong(value.resource());
                out.writeLong(value.count());
            },
            in -> new Ordered(in.readInt(), in.readInt(), in.readLong(), in.readLong()));

    /**
     * Server handle: records how many amount entries or ordered slots reference it
     */
    private static final class Handle
    {
        final long id;
        final IStackKey<?> key;
        int references;

        Handle(long id, IStackKey<?> key)
        {
            this.id = id;
            this.key = key;
        }
    }

    private final BDBaseMenu menu;
    private final SyncSchema<BDBaseMenu> schema;
    private final List<AbstractStackTypedSlot> orderedSlots = new ArrayList<>();
    private boolean closed;

    // Server state
    private final Map<IStackKey<?>, Handle> handles = new HashMap<>();
    private final Map<Long, Handle> handlesById = new HashMap<>();
    private final Set<Long> retiredHandles = new HashSet<>();
    // A click or recipe request may already be in flight when the last unit leaves storage.
    private final LinkedHashMap<Long, IStackKey<?>> recentHandles = new LinkedHashMap<>();
    private final Map<Integer, Set<IStackKey<?>>> trackedKeys = new HashMap<>();
    private final Set<Integer> fullGroups = new HashSet<>();
    private final Map<Integer, Set<IStackKey<?>>> dirtyKeys = new HashMap<>();
    private long nextId = 1;
    private boolean initial = true;
    private boolean orderedDirty = true;

    // Current snapshot; the client also keeps the last applied snapshot for comparison
    private SyncMap<Long, Definition> catalog = SyncMap.empty();
    private SyncMap<Ref, Amount> amounts = SyncMap.empty();
    private SyncMap<Integer, Ordered> ordered = SyncMap.empty();
    private SyncMap<Long, Definition> appliedCatalog = SyncMap.empty();
    private SyncMap<Ref, Amount> appliedAmounts = SyncMap.empty();
    private SyncMap<Integer, Ordered> appliedOrdered = SyncMap.empty();

    // Client state
    private final Map<IStackKey<?>, Long> clientHandles = new HashMap<>();
    private final Map<Long, Integer> clientReferences = new HashMap<>();

    public BDMenuResources(BDBaseMenu menu)
    {
        this.menu = menu;
        var nativeKey = MinecraftSyncCodecs.registry("beyonddimensions:stack_key/1", IStackKey.STREAM_CODEC);
        var definition = SyncCodec.<Definition>of("beyonddimensions:resource_definition/1:" + nativeKey.id(),
                (out, value) -> {
                    out.writeLong(value.id());
                    nativeKey.write(out, value.key());
                },
                in -> new Definition(in.readLong(), nativeKey.read(in)));
        this.schema = SyncSchema.<BDBaseMenu>builder("beyonddimensions:resources", 2)
                .keyedMap("catalog", SyncCodecs.LONG, definition, Definition::id,
                        m -> m.resources().catalog(), (m, value) -> m.resources().catalog = value)
                .keyedMap("amounts", REF, AMOUNT, Amount::ref,
                        m -> m.resources().amounts(), (m, value) -> m.resources().amounts = value)
                .keyedMap("ordered", SyncCodecs.INT, ORDERED, Ordered::slot,
                        m -> m.resources().ordered(), (m, value) -> m.resources().ordered = value)
                .build();
    }

    /**
     * Bind the menu with its own state schema and resource synchronization
     */
    public static <M extends BDBaseMenu> MenuSync<M> bind(M menu, SyncSchema<M> view)
    {
        var combined = SyncSchema.<M>builder(view.id(), 1)
                .include("view", view)
                .include("resources", menu.resources().schema)
                .build();
        return MenuSync.bind(menu, combined).onUpdate(m -> m.resources().applyClient());
    }

    /**
     * Menu that synchronizes resources only
     */
    public static <M extends BDBaseMenu> MenuSync<M> bind(M menu)
    {
        var schema = SyncSchema.<M>builder("beyonddimensions:resources", 2)
                .include("resources", menu.resources().schema)
                .build();
        return MenuSync.bind(menu, schema).onUpdate(m -> m.resources().applyClient());
    }

    public void slotAdded(AbstractStackTypedSlot slot)
    {
        orderedSlots.add(slot);
        orderedDirty = true;
    }

    /**
     * Check whether ordered slots differ from synchronized contents on each server broadcast
     */
    public void pollOrdered()
    {
        if (closed || orderedDirty)
            return;
        for (AbstractStackTypedSlot slot : orderedSlots)
        {
            var value = slot.getStack();
            Ordered previous = ordered.get(slot.index);
            long count = value.isEmpty() ? 0 : value.amount();
            if (previous == null
                    || previous.count() != count
                    || (previous.resource() == 0) != value.isEmpty()
                    || previous.resource() != 0 && !handlesById.get(previous.resource()).key.equals(value.key()))
            {
                orderedDirty = true;
                return;
            }
        }
    }

    public void invalidate()
    {
        if (!closed)
            orderedDirty = true;
    }

    /**
     * Rescan the entire group when the specific changes are unknown
     */
    public void invalidateGroup(int group)
    {
        if (closed)
            return;
        fullGroups.add(group);
        dirtyKeys.remove(group);
    }

    public void invalidateResource(int group, IStackKey<?> key)
    {
        if (closed || initial || fullGroups.contains(group))
            return;
        dirtyKeys.computeIfAbsent(group, ignored -> new HashSet<>()).add(key);
    }

    public SyncMap<Long, Definition> catalog()
    {
        capture();
        return catalog;
    }

    public SyncMap<Ref, Amount> amounts()
    {
        capture();
        return amounts;
    }

    public SyncMap<Integer, Ordered> ordered()
    {
        capture();
        return ordered;
    }

    /**
     * Resource for a handle; 0 is an empty resource, and unknown handles return null
     */
    public IStackKey<?> resolve(long id)
    {
        if (id == 0)
            return ItemStackKey.EMPTY;
        if (menu.player.level().isClientSide())
        {
            Definition definition = catalog.get(id);
            return definition == null ? null : definition.key();
        }
        Handle handle = handlesById.get(id);
        return handle == null ? recentHandles.get(id) : handle.key;
    }

    /**
     * Current handle for the resource, or 0 if it has none
     */
    public long idOf(IStackKey<?> key)
    {
        if (key.isEmpty())
            return 0;
        if (menu.player.level().isClientSide())
            return clientHandles.getOrDefault(key, 0L);
        Handle handle = handles.get(key);
        return handle == null ? 0 : handle.id;
    }

    // ---- Server collection ----

    private long retain(IStackKey<?> key)
    {
        Handle handle = handles.get(key);
        if (handle == null)
        {
            if (nextId == Long.MAX_VALUE)
                throw new IllegalStateException("Resource handle space exhausted");
            handle = new Handle(nextId++, key);
            handles.put(key, handle);
            handlesById.put(handle.id, handle);
            catalog = catalog.with(handle.id, new Definition(handle.id, key));
        }
        handle.references++;
        return handle.id;
    }

    private void release(long id)
    {
        if (id == 0)
            return;
        Handle handle = Objects.requireNonNull(handlesById.get(id));
        if (--handle.references < 0)
            throw new IllegalStateException("Resource reference underflow");
        if (handle.references == 0)
            retiredHandles.add(id);
    }

    private void capture()
    {
        if (closed || menu.player.level().isClientSide())
            return;
        if (initial)
        {
            for (DisorderedSlotGroupSync group : menu.slotGroupSyncs)
                fullGroups.add(group.getGroupId());
            initial = false;
        }
        if (!orderedDirty && fullGroups.isEmpty() && dirtyKeys.isEmpty())
            return;

        if (orderedDirty)
        {
            captureOrdered();
            orderedDirty = false;
        }
        for (int id : fullGroups)
        {
            DisorderedSlotGroupSync group = menu.slotGroupSyncs.get(id);
            Set<IStackKey<?>> removed = new HashSet<>(trackedKeys.getOrDefault(id, Set.of()));
            for (var value : group.getStorage().getStorage())
            {
                if (value.key().isEmpty())
                    continue;
                removed.remove(value.key());
                captureAmount(group, value.key());
            }
            for (IStackKey<?> key : removed)
                captureAmount(group, key);
        }
        fullGroups.clear();
        for (var entry : dirtyKeys.entrySet())
        {
            DisorderedSlotGroupSync group = menu.slotGroupSyncs.get(entry.getKey());
            for (IStackKey<?> key : entry.getValue())
                captureAmount(group, key);
        }
        dirtyKeys.clear();

        // Resources can move between slots or groups in one collection, so reclaim handles after recording all new references
        for (long id : retiredHandles)
        {
            Handle handle = handlesById.get(id);
            if (handle.references == 0)
            {
                handles.remove(handle.key);
                handlesById.remove(id);
                recentHandles.put(id, handle.key);
                if (recentHandles.size() > 1024)
                    recentHandles.pollFirstEntry();
                catalog = catalog.without(id);
            }
        }
        retiredHandles.clear();
    }

    private void captureOrdered()
    {
        Set<Integer> seen = new HashSet<>();
        for (AbstractStackTypedSlot slot : orderedSlots)
        {
            seen.add(slot.index);
            var value = slot.getStack();
            Ordered old = ordered.get(slot.index);
            long id;
            if (value.isEmpty())
                id = 0;
            else if (old != null && old.resource() != 0 && handlesById.get(old.resource()).key.equals(value.key()))
                id = old.resource();
            else
                id = retain(value.key());
            if (old != null && old.resource() != id)
                release(old.resource());
            long count = value.isEmpty() ? 0 : value.amount();
            ordered = ordered.with(slot.index, new Ordered(slot.index, slot.getSlotIndex(), id, count));
        }
        for (Ordered old : ordered.values())
        {
            if (!seen.contains(old.slot()))
            {
                release(old.resource());
                ordered = ordered.without(old.slot());
            }
        }
    }

    private void captureAmount(DisorderedSlotGroupSync group, IStackKey<?> key)
    {
        var storage = group.getStorage();
        int groupId = group.getGroupId();
        Handle known = handles.get(key);
        Amount old = known == null ? null : amounts.get(new Ref(groupId, known.id));
        Set<IStackKey<?>> tracked = trackedKeys.computeIfAbsent(groupId, ignored -> new HashSet<>());
        if (storage.hasStack(key))
        {
            long id = old == null ? retain(key) : old.ref().resource();
            tracked.add(key);
            Ref ref = new Ref(groupId, id);
            long modified = storage.getLastModifiedTimeMap().getOrDefault(key, 0L);
            long inserted = storage.getCreationTimeMap().getOrDefault(key, 0L);
            amounts = amounts.with(ref, new Amount(ref, storage.getStackByKey(key).amount(), modified, inserted));
        }
        else if (old != null)
        {
            amounts = amounts.without(old.ref());
            tracked.remove(key);
            release(old.ref().resource());
        }
    }

    // ---- Client application ----

    private static void countReference(Map<Long, Integer> changes, long previous, long current)
    {
        if (previous == current)
            return;
        if (previous != 0)
            changes.merge(previous, -1, Integer::sum);
        if (current != 0)
            changes.merge(current, 1, Integer::sum);
    }

    private void applyClient()
    {
        if (closed || !menu.player.level().isClientSide())
            return;

        // Validate all references and targets before changing any derived client storage
        Map<Long, Integer> references = new HashMap<>();
        ordered.forEachChange(appliedOrdered, (slot, previous, current) -> {
            if (current != null)
                validateOrdered(current);
            countReference(references, previous == null ? 0 : previous.resource(), current == null ? 0 : current.resource());
        });
        amounts.forEachChange(appliedAmounts, (ref, previous, current) -> {
            if (current != null && (current.count() < 0
                    || !catalog.containsKey(current.ref().resource())
                    || current.ref().group() < 0
                    || current.ref().group() >= menu.slotGroupSyncs.size()))
                throw new IllegalArgumentException("Invalid resource group");
            countReference(references, previous == null ? 0 : previous.ref().resource(), current == null ? 0 : current.ref().resource());
        });
        catalog.forEachChange(appliedCatalog, (id, previous, current) -> {
            if (current != null && (id <= 0 || current.key().isEmpty()
                    || previous != null && !previous.key().equals(current.key())))
                throw new IllegalArgumentException("Invalid or reused resource handle");
            if (current == null && clientReferences.getOrDefault(id, 0) + references.getOrDefault(id, 0) != 0)
                throw new IllegalArgumentException("Removed referenced resource");
        });

        ordered.forEachChange(appliedOrdered, (slot, previous, current) -> {
            Ordered row = current == null ? previous : current;
            var target = (AbstractStackTypedSlot) menu.slots.get(row.slot());
            if (current == null || row.resource() == 0)
                target.getStorage().setStackDirectly(row.index(), ItemStackKey.EMPTY, 0);
            else
                target.getStorage().setStackDirectly(row.index(), catalog.get(row.resource()).key(), row.count());
        });

        // Remove first, then update; keep only the last result for a resource in the same group
        Map<Integer, LinkedHashMap<IStackKey<?>, Amount>> deltas = new HashMap<>();
        amounts.forEachChange(appliedAmounts, (ref, previous, current) -> {
            if (current == null)
                deltas.computeIfAbsent(ref.group(), ignored -> new LinkedHashMap<>())
                        .put(appliedCatalog.get(ref.resource()).key(), new Amount(ref, 0, 0, 0));
        });
        amounts.forEachChange(appliedAmounts, (ref, previous, current) -> {
            if (current != null)
                deltas.computeIfAbsent(ref.group(), ignored -> new LinkedHashMap<>())
                        .put(catalog.get(ref.resource()).key(), current);
        });
        for (var entry : deltas.entrySet())
        {
            List<DisorderedSlotGroupSync.Change> changes = new ArrayList<>(entry.getValue().size());
            for (var change : entry.getValue().entrySet())
            {
                Amount amount = change.getValue();
                changes.add(new DisorderedSlotGroupSync.Change(change.getKey(), amount.count(), amount.modified(), amount.inserted()));
            }
            menu.slotGroupSyncs.get(entry.getKey()).loadChange(changes);
        }

        catalog.forEachChange(appliedCatalog, (id, previous, current) -> {
            if (previous != null && current == null)
                clientHandles.remove(previous.key());
        });
        catalog.forEachChange(appliedCatalog, (id, previous, current) -> {
            if (current != null)
                clientHandles.put(current.key(), id);
        });
        references.forEach((id, delta) -> {
            int count = clientReferences.getOrDefault(id, 0) + delta;
            if (count == 0)
                clientReferences.remove(id);
            else
                clientReferences.put(id, count);
        });
        appliedCatalog = catalog;
        appliedOrdered = ordered;
        appliedAmounts = amounts;
    }

    private void validateOrdered(Ordered value)
    {
        if (value.slot() < 0 || value.slot() >= menu.slots.size()
                || value.count() < 0 || value.resource() < 0
                || value.resource() == 0 && value.count() != 0
                || value.resource() != 0 && !catalog.containsKey(value.resource()))
            throw new IllegalArgumentException("Invalid ordered resource");
        if (!(menu.slots.get(value.slot()) instanceof AbstractStackTypedSlot slot)
                || !slot.isOrdered()
                || slot.getSlotIndex() != value.index())
            throw new IllegalArgumentException("Ordered slot mismatch");
    }

    @Override
    public void close()
    {
        closed = true;
        orderedSlots.clear();
        handles.clear();
        handlesById.clear();
        recentHandles.clear();
        retiredHandles.clear();
        trackedKeys.clear();
        fullGroups.clear();
        dirtyKeys.clear();
        clientHandles.clear();
        clientReferences.clear();
        catalog = appliedCatalog = SyncMap.empty();
        amounts = appliedAmounts = SyncMap.empty();
        ordered = appliedOrdered = SyncMap.empty();
    }
}
