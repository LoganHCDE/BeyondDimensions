package com.wintercogs.beyonddimensions.client.ui;

import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu;
import dev.compixel.forge.ComposeInventoryScreen;
import dev.compixel.forge.slots.MenuSlotBounds;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.inventory.Slot;

/**
 * Screen geometry for optional integrations such as JEI and EMI, including the actual clipped regions of Compose slots.
 */
public final class InventoryScreenAccess
{
    private InventoryScreenAccess()
    {
    }

    /**
     * The BD menu corresponding to the screen; null while the screen does not accept slot operations
     */
    public static BDBaseMenu menu(Screen screen)
    {
        if (screen instanceof ComposeInventoryScreen<?> compose && !compose.getInventory().getInteractionsEnabled())
            return null;
        return screen instanceof MenuAccess<?> access && access.getMenu() instanceof BDBaseMenu menu ? menu : null;
    }

    /**
     * Currently visible region of a slot; null when the slot is not displayed
     */
    public static Rect2i slot(Screen screen, Slot slot)
    {
        if (screen instanceof ComposeInventoryScreen<?> compose)
            return rectangle(compose.getInventory().bounds(slot.index));
        return null;
    }

    /**
     * Region occupied by the main screen, for recipe viewer avoidance
     */
    public static Rect2i area(Screen screen)
    {
        if (screen instanceof ComposeInventoryScreen<?> compose)
            return rectangle(compose.getInventory().areaBounds());
        return null;
    }

    private static Rect2i rectangle(MenuSlotBounds bounds)
    {
        if (bounds == null)
            return null;
        int left = (int) Math.floor(bounds.getLeft());
        int top = (int) Math.floor(bounds.getTop());
        int right = (int) Math.ceil(bounds.getRight());
        int bottom = (int) Math.ceil(bounds.getBottom());
        return new Rect2i(left, top, right - left, bottom - top);
    }
}
