package com.wintercogs.beyonddimensions.api.menu.workbench;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Workstations in the storage screen work area, listed in registration order in the dropdown. BD registers its crafting table, anvil, smithing table and stonecutter first.
 * Register on both client and server during common initialization:
 * <pre>{@code
 * StorageWorkbenchTypes.register(Identifier.fromNamespaceAndPath("example", "loom"), new StorageWorkbenchType()
 * {
 *     public MenuWidget createWidget(DimensionsNetMenu menu)
 *     {
 *         return new LoomWidget(menu);
 *     }
 * });
 * }</pre>
 */
public final class StorageWorkbenchTypes
{
    public static final Identifier CRAFTING = Identifier.fromNamespaceAndPath("beyonddimensions", "crafting");
    public static final Identifier ANVIL = Identifier.fromNamespaceAndPath("beyonddimensions", "anvil");
    public static final Identifier SMITHING = Identifier.fromNamespaceAndPath("beyonddimensions", "smithing");
    public static final Identifier STONECUTTER = Identifier.fromNamespaceAndPath("beyonddimensions", "stonecutter");

    private record Entry(Identifier id, StorageWorkbenchType type)
    {
    }

    private static volatile List<Entry> entries = List.of();

    private StorageWorkbenchTypes()
    {
    }

    /**
     * Register a workstation after those already registered
     */
    public static synchronized void register(Identifier id, StorageWorkbenchType type)
    {
        if (get(id) != null)
            throw new IllegalStateException("Storage workbench " + id + " is already registered. Registered, in order: " + ids());
        List<Entry> next = new ArrayList<>(entries);
        next.add(new Entry(id, type));
        entries = List.copyOf(next);
    }

    /**
     * Registered workstations in dropdown order
     */
    public static List<Identifier> ids()
    {
        return entries.stream().map(Entry::id).toList();
    }

    public static @Nullable StorageWorkbenchType get(Identifier id)
    {
        for (Entry entry : entries)
        {
            if (entry.id().equals(id))
                return entry.type();
        }
        return null;
    }

    /**
     * Workstations available to this player in registration order; called once on the server when the storage screen opens
     */
    @ApiStatus.Internal
    public static List<Identifier> availableFor(ServerPlayer player)
    {
        List<Identifier> available = new ArrayList<>();
        for (Entry entry : entries)
        {
            if (entry.type().isAvailable(player))
                available.add(entry.id());
        }
        return List.copyOf(available);
    }
}
