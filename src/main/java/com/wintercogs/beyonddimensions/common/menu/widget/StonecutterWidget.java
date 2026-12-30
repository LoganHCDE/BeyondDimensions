package com.wintercogs.beyonddimensions.common.menu.widget;

import com.wintercogs.beyonddimensions.api.menu.widget.BatchCraftWidget;
import com.wintercogs.beyonddimensions.api.menu.workbench.StorageWorkbenchTypes;
import com.wintercogs.beyonddimensions.api.storage.handler.IStackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu;
import dev.compixel.forge.sync.MenuAction;
import dev.compixel.forge.sync.MenuSync;
import dev.compixel.sync.state.SyncCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SelectableRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Stonecutter: an input and result slot; the result comes from the selected recipe available for the input. The selected recipe is synchronized to the client.
 * Before taking the last ingredient, replenish it from storage so crafting can continue as with a crafting table.
 */
public class StonecutterWidget extends WorkstationWidget<StonecutterWidget.Stonecutter> implements BatchCraftWidget
{
    /**
     * Index of the selected recipe
     */
    public static final MenuAction<BDBaseMenu, Integer> SELECT = MenuAction.of("bd_stonecutter_select", SyncCodecs.INT,
            (menu, player, index) -> {
                StonecutterWidget stonecutter = menu.widget(StonecutterWidget.class);
                if (stonecutter == null)
                    return false;
                stonecutter.select(player, index);
                return true;
            });

    private SelectableRecipe.SingleInputSet<StonecutterRecipe> recipes;

    public StonecutterWidget(BDBaseMenu menu, IStackHandler storage)
    {
        super(menu, StorageWorkbenchTypes.STONECUTTER, storage, new Stonecutter(menu.player.getInventory(), access(menu.player)), "stonecutter", 1);
        recipes = menu.player.level().recipeAccess().stonecutterRecipes();
        // The vanilla menu has only one data value: the selected recipe
        DataSlot selected = addData(new DataSlot()
        {
            @Override
            public int get()
            {
                return vanilla.getSelectedRecipeIndex();
            }

            @Override
            public void set(int value)
            {
                vanilla.setData(0, value);
            }
        });
        // Vanilla clears the selection when the server input changes; sync the cleared value immediately, and sync a same-tick selection at the same index (recipe viewer fill) after the input
        if (menu.player instanceof ServerPlayer)
        {
            int index = menu.dataSlots.indexOf(selected);
            vanilla.onSelectionReset(() -> menu.synchronizeDataSlotToRemote(index, -1));
        }
    }

    @Override
    public void recipesChanged()
    {
        var current = menu.player.level().recipeAccess().stonecutterRecipes();
        if (current == recipes)
            return;
        recipes = current;
        // Vanilla rebuilds its list and clears the result only when the input item changes.
        Slot input = vanilla.getSlot(0);
        ItemStack stack = input.getItem();
        if (!stack.isEmpty())
        {
            var entries = vanilla.getVisibleRecipes().entries();
            int index = selected();
            Identifier previous = index >= 0 && index < entries.size()
                    ? entries.get(index).recipe().recipe().map(holder -> holder.id().identifier()).orElse(null)
                    : null;
            ItemStack result = vanilla.getSlot(1).getItem();
            input.set(ItemStack.EMPTY);
            input.set(stack);
            if (menu.player.level().isClientSide())
            {
                // Clients only have recipe displays. Keep the server's selection and result while rebuilding the list.
                vanilla.setData(0, index);
                vanilla.getSlot(1).set(result);
            }
            else if (previous != null)
                filled(previous);
        }
    }

    /**
     * Results of recipes available for the current input, in vanilla order. The client receives only result display data, not the recipes.
     */
    public List<SlotDisplay> options()
    {
        recipesChanged();
        return vanilla.getVisibleRecipes().entries().stream().map(entry -> entry.recipe().optionDisplay()).toList();
    }

    /**
     * Position of the selected recipe in {@link #options()}, or -1 if none is selected
     */
    public int selected()
    {
        return vanilla.getSelectedRecipeIndex();
    }

    /**
     * Select a recipe and update the result slot; the client selects locally first, then sends {@link #SELECT} to the server
     */
    public void select(Player player, int index)
    {
        recipesChanged();
        vanilla.clickMenuButton(player, index);
    }

    // Select the recipe transferred by the recipe viewer after filling the input
    @Override
    protected void filled(@Nullable Identifier recipe)
    {
        List<SelectableRecipe.SingleInputEntry<StonecutterRecipe>> recipes = vanilla.getVisibleRecipes().entries();
        for (int i = 0; i < recipes.size(); i++)
        {
            if (recipes.get(i).recipe().recipe().filter(holder -> holder.id().identifier().equals(recipe)).isPresent())
            {
                select(menu.player, i);
                return;
            }
        }
    }

    @Override
    public <M extends BDBaseMenu> void addActions(MenuSync<M> sync)
    {
        sync.action(SELECT);
    }

    @Override
    protected Slot menuResultSlot(Slot vanillaResult)
    {
        return new RefillingResultSlot(vanillaResult);
    }

    // Pay for the ingredient lent for the last craft from storage, then inventory. Take it back if neither has one.
    private void payForInput(Player player, ItemStackKey key)
    {
        int missing = CraftingWidget.extractFromStorage(menu, storage, key, 1);
        if (missing > 0)
            missing = CraftingWidget.extractFromInventory(player.getInventory(), key.getReadOnlyStack(), missing);
        if (missing > 0)
            menu.slots.get(inputStart()).set(ItemStack.EMPTY);
    }

    /**
     * Result slot: replenish the last ingredient, keeping the input and the selected recipe. The client waits for server synchronization instead of predicting consumption.
     */
    private final class RefillingResultSlot extends Slot
    {
        private final Slot vanillaResult;

        RefillingResultSlot(Slot vanillaResult)
        {
            super(vanillaResult.container, vanillaResult.getContainerSlot(), vanillaResult.x, vanillaResult.y, vanillaResult.getSection());
            this.vanillaResult = vanillaResult;
        }

        @Override
        public boolean mayPickup(@NotNull Player player)
        {
            recipesChanged();
            return hasItem() && vanillaResult.mayPickup(player);
        }

        @Override
        public boolean mayPlace(@NotNull ItemStack stack)
        {
            return false;
        }

        @Override
        public void onTake(@NotNull Player player, @NotNull ItemStack stack)
        {
            if (player.level().isClientSide())
                return;
            Slot input = menu.slots.get(inputStart());
            ItemStack last = input.getItem();
            if (last.getCount() != 1 || last.getMaxStackSize() < 2)
            {
                vanillaResult.onTake(player, stack);
                return;
            }
            // The vanilla slot forgets the recipe when the input runs out, so lend it one more. Pay after it has consumed one: a storage rule may close the screen then.
            ItemStackKey key = new ItemStackKey(last);
            input.set(last.copyWithCount(2));
            vanillaResult.onTake(player, stack);
            payForInput(player, key);
        }
    }

    /**
     * Vanilla stonecutter that notifies the widget when an input change clears the selected recipe
     */
    public static final class Stonecutter extends StonecutterMenu implements Inputs
    {
        private Runnable inputsChanged = () -> {
        };
        private Runnable selectionReset = () -> {
        };

        Stonecutter(Inventory inventory, ContainerLevelAccess access)
        {
            super(-1, inventory, access);
        }

        @Override
        public void onInputsChanged(Runnable listener)
        {
            inputsChanged = listener;
        }

        /**
         * Call {@code listener} when a changed input item causes vanilla to clear the selected recipe
         */
        void onSelectionReset(Runnable listener)
        {
            selectionReset = listener;
        }

        @Override
        public void slotsChanged(@NotNull Container container)
        {
            boolean picked = getSelectedRecipeIndex() >= 0;
            super.slotsChanged(container);
            if (picked && getSelectedRecipeIndex() < 0)
                selectionReset.run();
            if (container == this.container)
                inputsChanged.run();
        }
    }
}
