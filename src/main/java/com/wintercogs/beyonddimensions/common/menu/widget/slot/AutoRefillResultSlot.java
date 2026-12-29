package com.wintercogs.beyonddimensions.common.menu.widget.slot;

import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.menu.widget.CraftingWidget;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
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
        // Generally, each call completes at most one craft
        int craftTimes = 1;

        for (int gridRow = 0; gridRow < craftingGrid.height(); gridRow++)
        {
            for (int gridCol = 0; gridCol < craftingGrid.width(); gridCol++)
            {
                int slotIndex = gridCol + gridStartX + (gridRow + gridStartY) * this.craftSlots.getWidth();
                ItemStack slotStack = this.craftSlots.getItem(slotIndex);
                ItemStack recipeRemainder = remainingItems.get(gridCol + gridRow * craftingGrid.width());

                if (!slotStack.isEmpty())
                {
                    int itemsToRemove = craftTimes;

                    // If this craft would exhaust a crafting slot, take ingredients from elsewhere first
                    if (slotStack.getCount() <= itemsToRemove)
                    {
                        ItemStackKey toRemoveKey = new ItemStackKey(slotStack);

                        // Try the storage system first
                        int extracted = (int) crafting.storage().extract(toRemoveKey, itemsToRemove, false, false).amount();
                        itemsToRemove -= extracted;

                        // Try the player inventory if storage is insufficient
                        // Search only the main inventory, not equipped items or the offhand
                        for (int i = 0; i < player.getInventory().getNonEquipmentItems().size() && itemsToRemove > 0; i++)
                        {
                            ItemStack invStack = player.getInventory().getItem(i);
                            if (ItemStack.isSameItemSameComponents(invStack, toRemoveKey.getReadOnlyStack()))
                            {
                                int shrinkAmount = Math.min(itemsToRemove, invStack.getCount());
                                invStack.shrink(shrinkAmount);
                                player.getInventory().setItem(i, invStack.isEmpty() ? ItemStack.EMPTY : invStack);
                                itemsToRemove -= shrinkAmount;
                            }
                        }
                    }

                    // If itemsToRemove is still greater than 0, consume items in the slot,
                    // which must cover the remainder because the result is shown only after checking the ingredients.
                    if (itemsToRemove > 0)
                    {
                        this.craftSlots.removeItem(slotIndex, itemsToRemove);
                    }
                    slotStack = this.craftSlots.getItem(slotIndex);
                }

                // Fill with remaining items, if any
                if (!recipeRemainder.isEmpty())
                {
                    // The remaining item count must equal the number of crafts (perhaps an item can return multiple products, but I have not seen that)
                    // Currently getRemainingItemsFor has limitations: its count depends on the input amount and cannot be used directly
                    // Change this if problems arise later
                    int remainderCount = craftTimes;
                    ItemStackKey remainderKey = new ItemStackKey(recipeRemainder);

                    // First put at most one in the slot
                    if (slotStack.isEmpty() && remainderCount > 0)
                    {
                        this.craftSlots.setItem(slotIndex, remainderKey.copyStackWithCount(1));
                        remainderCount--;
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
                        this.player.drop(remainderKey.copyStackWithCount(remainderCount), false, net.minecraft.util.Prediction.SERVER_ONLY);
                    }
                }
            }
        }
    }
}
