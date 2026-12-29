package com.wintercogs.beyonddimensions.common.menu.widget.slot;

import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.menu.widget.CraftingWidget;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.common.CommonHooks;
import org.jetbrains.annotations.NotNull;

public class AutoRefillResultSlot extends ResultSlot
{

    private final CraftingContainer craftSlots;
    private final ResultContainer resultSlots;
    private final Player player;
    private final CraftingWidget crafting;

    public AutoRefillResultSlot(CraftingWidget crafting, Player player, CraftingContainer craftSlots, ResultContainer resultSlots, int slot, int xPosition, int yPosition)
    {
        super(player, craftSlots, resultSlots, slot, xPosition, yPosition);
        this.crafting = crafting;
        this.player = player;
        this.craftSlots = craftSlots;
        this.resultSlots = resultSlots;
    }

    public AutoRefillResultSlot(CraftingWidget crafting, Player player, CraftingContainer craftSlots, ResultContainer resultSlots, int slot)
    {
        this(crafting, player, craftSlots, resultSlots, slot, 0, 0);
    }

    @Override
    public void onTake(@NotNull Player player, @NotNull ItemStack craftedStack)
    {
        if (player.level().isClientSide()) return;

        // Vanilla clears the recipe recorded in the result slot when awarding advancements; save it first to calculate remaining items
        RecipeHolder<?> recipe = resultSlots.getRecipeUsed();
        this.checkTakeAchievements(craftedStack);
        CraftingInput.Positioned positionedInput = this.craftSlots.asPositionedCraftInput();
        CraftingInput craftingGrid = positionedInput.input();
        int gridStartX = positionedInput.left();
        int gridStartY = positionedInput.top();

        CommonHooks.setCraftingPlayer(player);
        NonNullList<ItemStack> remainingItems = crafting.remainingItems(recipe, craftingGrid);
        CommonHooks.setCraftingPlayer(null);

        crafting.consumeIngredients(() -> consumeIngredients(player, craftingGrid, gridStartX, gridStartY, remainingItems));
    }

    // Consume ingredients for one craft and return remaining items
    private void consumeIngredients(Player player, CraftingInput craftingGrid, int gridStartX, int gridStartY, NonNullList<ItemStack> remainingItems)
    {
        // Take the ingredients of the whole craft first: a storage rule may close the screen while they are being replaced.
        ItemStackKey[] emptied = new ItemStackKey[craftingGrid.size()];
        for (int cell = 0; cell < emptied.length; cell++)
        {
            int slotIndex = slotIndex(craftingGrid, gridStartX, gridStartY, cell);
            ItemStack slotStack = this.craftSlots.getItem(slotIndex);
            if (slotStack.isEmpty())
                continue;
            if (slotStack.getCount() <= 1)
                emptied[cell] = new ItemStackKey(slotStack);
            this.craftSlots.removeItem(slotIndex, 1);
        }

        // Fill the slots this emptied again, for the next craft
        for (int cell = 0; cell < emptied.length; cell++)
        {
            if (emptied[cell] == null || !isOpen(player))
                continue;
            ItemStack replacement = takeReplacement(player, emptied[cell]);
            if (replacement.isEmpty())
                continue;
            int slotIndex = slotIndex(craftingGrid, gridStartX, gridStartY, cell);
            if (isOpen(player) && this.craftSlots.getItem(slotIndex).isEmpty())
                this.craftSlots.setItem(slotIndex, replacement);
            else
                player.getInventory().placeItemBackInInventory(replacement, Prediction.SERVER_ONLY);
        }

        for (int gridRow = 0; gridRow < craftingGrid.height(); gridRow++)
        {
            for (int gridCol = 0; gridCol < craftingGrid.width(); gridCol++)
            {
                int slotIndex = slotIndex(craftingGrid, gridStartX, gridStartY, gridCol + gridRow * craftingGrid.width());
                ItemStack slotStack = this.craftSlots.getItem(slotIndex);
                ItemStack recipeRemainder = remainingItems.get(gridCol + gridRow * craftingGrid.width());

                // Fill with remaining items, if any
                if (!recipeRemainder.isEmpty())
                {
                    int remainderCount = recipeRemainder.getCount();
                    ItemStackKey remainderKey = new ItemStackKey(recipeRemainder);

                    // As in vanilla, an empty slot takes the whole stack
                    if (slotStack.isEmpty() && isOpen(player))
                    {
                        this.craftSlots.setItem(slotIndex, recipeRemainder.copy());
                        remainderCount = 0;
                    }
                    // Continue filling storage
                    if (remainderCount > 0)
                    {
                        remainderCount = (int) crafting.storage().insert(remainderKey, remainderCount, false).amount();
                    }
                    // Then fill the player inventory
                    if (remainderCount > 0)
                    {
                        ItemStack insertStack = remainderKey.copyStackWithCount(remainderCount);
                        this.player.getInventory().add(insertStack);
                        remainderCount = insertStack.getCount();
                    }
                    // Drop any remainder
                    if (remainderCount > 0)
                    {
                        this.player.drop(remainderKey.copyStackWithCount(remainderCount), false, Prediction.SERVER_ONLY);
                    }
                }
            }
        }
    }

    private int slotIndex(CraftingInput craftingGrid, int gridStartX, int gridStartY, int cell)
    {
        return cell % craftingGrid.width() + gridStartX + (cell / craftingGrid.width() + gridStartY) * this.craftSlots.getWidth();
    }

    // After the screen has closed, nobody collects what is put into the grid
    private boolean isOpen(Player player)
    {
        return this.index < player.containerMenu.slots.size() && player.containerMenu.slots.get(this.index) == this;
    }

    // One such item from the network, or from the main inventory if the network has none
    private ItemStack takeReplacement(Player player, ItemStackKey key)
    {
        if (!crafting.storage().extract(key, 1, false, false).isEmpty())
            return key.copyStackWithCount(1);
        for (int i = 0; i < player.getInventory().getNonEquipmentItems().size(); i++)
        {
            ItemStack invStack = player.getInventory().getItem(i);
            if (ItemStack.isSameItemSameComponents(invStack, key.getReadOnlyStack()))
            {
                invStack.shrink(1);
                player.getInventory().setItem(i, invStack.isEmpty() ? ItemStack.EMPTY : invStack);
                return key.copyStackWithCount(1);
            }
        }
        return ItemStack.EMPTY;
    }
}
