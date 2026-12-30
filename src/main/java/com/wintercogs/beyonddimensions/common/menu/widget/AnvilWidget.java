package com.wintercogs.beyonddimensions.common.menu.widget;

import com.wintercogs.beyonddimensions.api.menu.workbench.StorageWorkbenchTypes;
import com.wintercogs.beyonddimensions.api.storage.handler.IStackHandler;
import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu;
import dev.compixel.forge.sync.MenuAction;
import dev.compixel.forge.sync.MenuSync;
import dev.compixel.sync.state.SyncCodecs;
import net.minecraft.util.StringUtil;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * Anvil: slots for the item to repair, material and result, plus renaming. XP cost is synchronized to the client.
 */
public class AnvilWidget extends WorkstationWidget<AnvilWidget.Anvil>
{
    /**
     * Rename; vanilla limits the name length
     */
    public static final MenuAction<BDBaseMenu, String> RENAME = MenuAction.of("bd_anvil_rename", SyncCodecs.STRING,
            (menu, player, name) -> {
                AnvilWidget anvil = menu.widget(AnvilWidget.class);
                if (anvil == null)
                    return false;
                anvil.rename(name);
                return true;
            });

    public AnvilWidget(BDBaseMenu menu, IStackHandler storage)
    {
        super(menu, StorageWorkbenchTypes.ANVIL, storage, new Anvil(menu.player.getInventory(), access(menu.player)), "anvil", 2);
        // The vanilla menu has only one data value: XP cost
        addData(new DataSlot()
        {
            @Override
            public int get()
            {
                return vanilla.getCost();
            }

            @Override
            public void set(int value)
            {
                vanilla.setData(0, value);
            }
        });
    }

    /**
     * XP cost; 0 means crafting is unavailable
     */
    public int cost()
    {
        return vanilla.getCost();
    }

    /**
     * Current name; resets to the item name when the item to repair changes
     */
    public String name()
    {
        return vanilla.name;
    }

    /**
     * Rename and update the result; the client changes it locally first, then sends {@link #RENAME} to the server
     */
    public void rename(String name)
    {
        vanilla.setItemName(name);
    }

    @Override
    public <M extends BDBaseMenu> void addActions(MenuSync<M> sync)
    {
        sync.action(RENAME);
    }

    @Override
    public void recipesChanged()
    {
        vanilla.createResult();
    }

    /**
     * Vanilla anvil that resets the name when the item changes, like the vanilla screen refilling the name box, and notifies the widget when inputs change
     */
    public static final class Anvil extends AnvilMenu implements Inputs
    {
        private ItemStack input = ItemStack.EMPTY;
        private String name = "";
        private Runnable inputsChanged = () -> {
        };

        Anvil(Inventory inventory, ContainerLevelAccess access)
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
            ItemStack current = getSlot(INPUT_SLOT).getItem();
            if (!ItemStack.isSameItemSameComponents(current, input))
            {
                input = current.copy();
                setItemName(current.isEmpty() ? "" : current.getHoverName().getString());
            }
            super.slotsChanged(container);
            if (container == inputSlots)
                inputsChanged.run();
        }

        @Override
        public boolean setItemName(@NotNull String itemName)
        {
            boolean changed = super.setItemName(itemName);
            if (changed)
                name = StringUtil.filterText(itemName);
            return changed;
        }
    }
}
