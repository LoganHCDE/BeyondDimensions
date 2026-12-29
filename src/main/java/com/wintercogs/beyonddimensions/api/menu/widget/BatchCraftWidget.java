package com.wintercogs.beyonddimensions.api.menu.widget;

import net.minecraft.world.inventory.Slot;

import java.util.List;

/**
 * A workstation that crafts repeatedly, replenishing inputs from storage after extraction from the result slot. The storage screen offers gestures:
 * Space-left-click the result until inventory is full or inputs run out, Shift-click it to craft a stack, or Space-left-click an input to clear inputs.
 */
public interface BatchCraftWidget extends ClearableWidget
{
    /**
     * Whether the slot numbered {@code index} in the menu is a result slot
     */
    boolean isResultSlot(int index);

    /**
     * Slots holding inputs
     */
    List<Slot> inputSlots();

    /**
     * Batch crafting: each extraction from the result slot in {@code crafts} crafts one item
     */
    default void craftBatch(Runnable crafts)
    {
        crafts.run();
    }
}
