package com.wintercogs.beyonddimensions.common.menu.widget;

import com.wintercogs.beyonddimensions.api.menu.workbench.StorageWorkbenchTypes;
import com.wintercogs.beyonddimensions.api.storage.handler.IStackHandler;
import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SmithingMenu;
import org.jetbrains.annotations.NotNull;

/**
 * Smithing table: three input slots for template, base item and material, plus a result slot
 */
public class SmithingWidget extends WorkstationWidget<SmithingWidget.Smithing>
{
    public SmithingWidget(BDBaseMenu menu, IStackHandler storage)
    {
        super(menu, StorageWorkbenchTypes.SMITHING, storage, new Smithing(menu.player.getInventory(), access(menu.player)), "smithing", 3);
    }

    @Override
    public void recipesChanged()
    {
        vanilla.createResult();
    }

    /**
     * Vanilla smithing table that notifies the widget when inputs change
     */
    public static final class Smithing extends SmithingMenu implements Inputs
    {
        private Runnable inputsChanged = () -> {
        };

        Smithing(Inventory inventory, ContainerLevelAccess access)
        {
            super(-1, inventory, access);
        }

        @Override
        public void onInputsChanged(Runnable listener)
        {
            inputsChanged = listener;
        }

        @Override
        public void slotsChanged(@NotNull Container container)
        {
            super.slotsChanged(container);
            if (container == inputSlots)
                inputsChanged.run();
        }
    }
}
