package com.wintercogs.beyonddimensions.api.menu.interaction;

import com.mojang.logging.LogUtils;
import com.wintercogs.beyonddimensions.common.menu.interaction.BuiltinSlotInteractions;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Registry of slot interactions. A click is tried against each interaction in order; the first to handle it takes effect.
 * <p>
 * Integration mods use {@link #register} to add interactions and position them relative to an existing interaction
 */
public final class SlotInteractions
{
    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * A slot interaction
     */
    public interface Interaction
    {
        /**
         * Whether to handle this click. Only read the context; do not modify anything.
         */
        boolean applies(SlotClick click);

        /**
         * Perform the interaction; false means nothing was done and the next interaction may try
         */
        boolean perform(SlotClick click);
    }

    /**
     * Position of a new interaction in the registry
     */
    public sealed interface Placement
    {
    }

    private record First() implements Placement
    {
    }

    private record Last() implements Placement
    {
    }

    private record Before(Identifier id) implements Placement
    {
    }

    private record After(Identifier id) implements Placement
    {
    }

    public static Placement first()
    {
        return new First();
    }

    public static Placement last()
    {
        return new Last();
    }

    public static Placement before(Identifier id)
    {
        return new Before(Objects.requireNonNull(id));
    }

    public static Placement after(Identifier id)
    {
        return new After(Objects.requireNonNull(id));
    }

    private record Entry(Identifier id, Interaction interaction)
    {
    }

    // Clicks read on the server thread; registration may come from mod loading threads, so each registration replaces the list
    private static volatile List<Entry> entries = List.of();

    static
    {
        BuiltinSlotInteractions.register();
    }

    private SlotInteractions()
    {
    }

    /**
     * Register an interaction.
     *
     * @throws IllegalStateException if id is already registered or the interaction referenced by {@code placement} does not exist
     */
    public static synchronized void register(Identifier id, Interaction interaction, Placement placement)
    {
        Objects.requireNonNull(id);
        Objects.requireNonNull(interaction);
        List<Entry> next = new ArrayList<>(entries);
        if (indexOf(next, id) >= 0)
            throw new IllegalStateException("Slot interaction " + id + " is already registered");
        int index = switch (placement)
        {
            case First first -> 0;
            case Last last -> next.size();
            case Before before -> require(next, id, before.id(), "before");
            case After after -> require(next, id, after.id(), "after") + 1;
        };
        next.add(index, new Entry(id, interaction));
        entries = List.copyOf(next);
    }

    private static int require(List<Entry> list, Identifier id, Identifier anchor, String relation)
    {
        int index = indexOf(list, anchor);
        if (index < 0)
            throw new IllegalStateException("Cannot register slot interaction " + id + " " + relation + " " + anchor
                    + ": no interaction " + anchor + " is registered. Registered, in order: " + ids());
        return index;
    }

    private static int indexOf(List<Entry> list, Identifier id)
    {
        for (int i = 0; i < list.size(); i++)
            if (list.get(i).id().equals(id)) return i;
        return -1;
    }

    /**
     * IDs of all current interactions, in order of attempt
     */
    public static List<Identifier> ids()
    {
        return entries.stream().map(Entry::id).toList();
    }

    /**
     * Handle a click in order and return whether an interaction handled it
     */
    public static boolean dispatch(SlotClick click)
    {
        for (Entry entry : entries)
        {
            if (entry.interaction().applies(click) && entry.interaction().perform(click))
            {
                if (LOGGER.isDebugEnabled())
                    LOGGER.debug("Slot click {} {} button {} modifiers {} handled by {}", click.kind(), click.slot().index,
                            click.button(), click.modifiers(), entry.id());
                return true;
            }
        }
        return false;
    }
}
