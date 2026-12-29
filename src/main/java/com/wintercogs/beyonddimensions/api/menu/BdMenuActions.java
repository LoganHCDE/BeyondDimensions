package com.wintercogs.beyonddimensions.api.menu;

import dev.compixel.forge.sync.MenuAction;
import dev.compixel.forge.sync.MenuSync;
import dev.compixel.sync.session.SyncAction;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;

/**
 * Server actions added to BD menus by addons. The client sends them using {@code request} injected into the page context.
 * The handler runs on the server thread with the menu and player and must validate received values.
 * <p>
 * Both sides must register the same actions during mod initialization; actions registered for a parent menu also apply to subclasses
 */
public final class BdMenuActions
{
    private record Entry(Class<?> menuClass, MenuAction<?, ?> action)
    {
    }

    private static volatile List<Entry> entries = List.of();

    private BdMenuActions()
    {
    }

    public static synchronized <M extends AbstractContainerMenu> void register(Class<M> menuClass, MenuAction<? super M, ?> action)
    {
        for (Entry entry : entries)
        {
            if (entry.action().id().equals(action.id()))
                throw new IllegalStateException("Menu action " + action.id() + " is already registered for " + entry.menuClass().getName());
        }
        List<Entry> next = new ArrayList<>(entries);
        next.add(new Entry(menuClass, action));
        entries = List.copyOf(next);
    }

    /**
     * Called by BD menus when establishing the synchronization channel to add matching actions
     */
    @ApiStatus.Internal
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <M extends AbstractContainerMenu> MenuSync<M> attach(M menu, MenuSync<M> sync)
    {
        for (Entry entry : entries)
        {
            if (entry.menuClass().isInstance(menu))
                sync.action((SyncAction) entry.action());
        }
        return sync;
    }
}
