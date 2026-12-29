package com.wintercogs.beyonddimensions.api.menu.workbench;

import com.wintercogs.beyonddimensions.api.menu.widget.MenuWidget;
import com.wintercogs.beyonddimensions.common.menu.DimensionsNetMenu;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * The menu side of a workstation in the storage screen work area: player access and its menu widget (slots and logic).
 * Register with {@link StorageWorkbenchTypes#register} during common initialization; register its screen on the client in
 * {@code com.wintercogs.beyonddimensions.api.ui.storage.StorageWorkbenches} under the same ID.
 */
public interface StorageWorkbenchType
{
    /**
     * A workstation that is always available and has one menu widget
     */
    static StorageWorkbenchType of(Function<DimensionsNetMenu, ? extends MenuWidget> widget)
    {
        return new StorageWorkbenchType()
        {
            @Override
            public MenuWidget createWidget(DimensionsNetMenu menu)
            {
                return widget.apply(menu);
            }
        };
    }

    /**
     * Checked once on the server when the storage screen opens: whether this player can use the workstation, for example after using an item.
     * Unavailable workstations do not appear in the work area dropdown and have no widget in the menu.
     */
    default boolean isAvailable(ServerPlayer player)
    {
        return true;
    }

    /**
     * The workstation's menu widget, constructed once on each side; return null for a workstation without slots
     */
    default @Nullable MenuWidget createWidget(DimensionsNetMenu menu)
    {
        return null;
    }
}
