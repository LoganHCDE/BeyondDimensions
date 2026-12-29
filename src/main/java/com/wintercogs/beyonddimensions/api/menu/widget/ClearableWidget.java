package com.wintercogs.beyonddimensions.api.menu.widget;

/**
 * A widget holding player items, such as a crafting grid or workstation input slots. The screen can ask the server to return them to storage or inventory.
 * The workstation screen sends the request using {@code StorageWorkbenchContext.clearItems}.
 */
public interface ClearableWidget
{
    /**
     * Return items to the player on the server: {@code toStorageFirst} returns to storage first, otherwise to inventory first
     */
    void clearItems(boolean toStorageFirst);
}
