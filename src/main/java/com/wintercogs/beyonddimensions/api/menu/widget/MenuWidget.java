package com.wintercogs.beyonddimensions.api.menu.widget;

import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu;
import dev.compixel.forge.sync.MenuSync;
import dev.compixel.slots.SlotTransferRoutes;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import org.jetbrains.annotations.NotNull;

/**
 * A contiguous group of menu slots and their logic. During construction, add slots with {@link #addSlot} and record the range.
 * Other code finds the widget with {@link BDBaseMenu#widget(Class)} without tracking slot numbers.
 * Client and server must construct the same widgets in the same order.
 */
public abstract class MenuWidget
{
    protected final BDBaseMenu menu;
    private final int start;
    private int end;

    protected MenuWidget(BDBaseMenu menu)
    {
        this.menu = menu;
        this.start = menu.slots.size();
        this.end = start;
    }

    /**
     * Add a slot to the menu immediately after this widget's existing slots
     */
    protected final <S extends Slot> S addSlot(S slot)
    {
        if (menu.slots.size() != end)
            throw new IllegalStateException(getClass().getSimpleName() + " must add its slots one after another");
        menu.addWidgetSlot(slot);
        end = menu.slots.size();
        return slot;
    }

    /**
     * Sync an integer to the client after existing menu data; client and server add data in the same order
     */
    protected final DataSlot addData(DataSlot data)
    {
        menu.addWidgetData(data);
        return data;
    }

    /**
     * Index of the first slot
     */
    public final int start()
    {
        return start;
    }

    /**
     * Index after the last slot
     */
    public final int end()
    {
        return end;
    }

    public final boolean owns(int slotIndex)
    {
        return slotIndex >= start && slotIndex < end;
    }

    /**
     * Declare Shift-transfer groups and routes. The menu already has {@code player} (inventory and hotbar) and {@code storage} groups.
     */
    public void addQuickMoveRoutes(SlotTransferRoutes.Builder routes)
    {
    }

    /**
     * Add actions sent to the server by this widget's screen
     */
    public <M extends BDBaseMenu> void addActions(MenuSync<M> sync)
    {
    }

    /**
     * This widget handles changes to this container, so the menu does not broadcast them in the vanilla manner
     */
    public boolean ownsContainer(@NotNull Container container)
    {
        return false;
    }

    /**
     * Contents of a container claimed by {@link #ownsContainer} changed
     */
    public void slotsChanged(@NotNull Container container)
    {
    }

    /**
     * Whether vanilla double-click collection can take items from this slot
     */
    public boolean canTakeForPickAll(@NotNull Slot slot)
    {
        return true;
    }

    /** Refresh results after a server data pack reload. */
    public void recipesChanged()
    {
    }

    /**
     * The menu closed
     */
    public void removed(@NotNull Player player)
    {
    }
}
