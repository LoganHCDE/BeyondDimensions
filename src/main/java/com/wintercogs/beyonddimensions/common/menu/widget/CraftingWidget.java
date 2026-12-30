package com.wintercogs.beyonddimensions.common.menu.widget;

import com.wintercogs.beyonddimensions.api.menu.widget.BatchCraftWidget;
import com.wintercogs.beyonddimensions.api.menu.widget.MenuWidget;
import com.wintercogs.beyonddimensions.api.menu.widget.RecipeFillWidget;
import com.wintercogs.beyonddimensions.api.menu.workbench.PlayerWorkbenches;
import com.wintercogs.beyonddimensions.api.menu.workbench.StorageWorkbenchTypes;
import com.wintercogs.beyonddimensions.api.storage.handler.IStackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.init.BDDataComponents;
import com.wintercogs.beyonddimensions.common.init.BDItems;
import com.wintercogs.beyonddimensions.common.item.MatterCompressionBall;
import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu;
import com.wintercogs.beyonddimensions.common.menu.widget.slot.AutoRefillResultSlot;
import com.wintercogs.beyonddimensions.util.InventoryHelper;
import dev.compixel.slots.SlotTransferRoutes;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Crafting area: one result slot and a 3x3 crafting grid. The server grid is the player's own grid in {@link PlayerWorkbenches},
 * so previously retained items appear; items return to {@code storage} or the inventory.
 */
public class CraftingWidget extends MenuWidget implements BatchCraftWidget, RecipeFillWidget
{
    private static final int MAX_MATTER_BALL_BYTES = 1536 * 1024;

    private final Player player;
    private final IStackHandler storage;
    private final TransientCraftingContainer craftSlots;
    private final ResultContainer resultSlots = new ResultContainer();

    // The crafting grid changes slot by slot while consuming ingredients, so rematch the recipe after consumption
    private boolean consumingIngredients;
    private boolean closeAfterCraft;
    // Recipe reused for consecutive crafts: try it after each craft and synchronize the result after the batch
    private @Nullable RecipeHolder<CraftingRecipe> batchRecipe;

    public CraftingWidget(BDBaseMenu menu, IStackHandler storage)
    {
        super(menu);
        this.player = menu.player;
        this.storage = storage;
        craftSlots = player.level().isClientSide()
                ? new TransientCraftingContainer(menu, 3, 3)
                : new TransientCraftingContainer(menu, 3, 3, PlayerWorkbenches.of(player).items(StorageWorkbenchTypes.CRAFTING, 9));
        addSlot(new AutoRefillResultSlot(this, player, craftSlots, resultSlots, 0));
        for (int i = 0; i < 9; ++i)
            addSlot(new Slot(craftSlots, i, 0, 0, Slot.Section.INPUT));
        // Retained items may already form a recipe
        updateResult(null, true);
    }

    /**
     * Storage used to return items and replenish ingredients
     */
    public IStackHandler storage()
    {
        return storage;
    }

    /**
     * Whether ingredients may come from storage. A storage rule can end access during a craft, so ask before each one.
     */
    public boolean mayTakeFromStorage()
    {
        return menu.stillValid(menu.player);
    }

    /**
     * Whether leftovers may go into storage
     */
    public boolean mayReturnToStorage()
    {
        return menu.mayReturnToStorage(menu.player);
    }

    /**
     * Result slot index
     */
    public int resultSlot()
    {
        return start();
    }

    /**
     * Index of the first crafting grid slot
     */
    public int gridStart()
    {
        return start() + 1;
    }

    /**
     * Index after the last crafting grid slot
     */
    public int gridEnd()
    {
        return end();
    }

    @Override
    public boolean isResultSlot(int index)
    {
        return index == resultSlot();
    }

    @Override
    public void addQuickMoveRoutes(SlotTransferRoutes.Builder routes)
    {
        routes.group("crafting", start(), end()).route("crafting", "storage");
    }

    @Override
    public void recipesChanged()
    {
        updateResult(null, true);
    }

    @Override
    public boolean ownsContainer(@NotNull Container container)
    {
        return container == craftSlots;
    }

    @Override
    public void slotsChanged(@NotNull Container container)
    {
        if (consumingIngredients)
            return;
        menu.broadcastChanges();
        updateResult(batchRecipe, batchRecipe == null);
    }

    @Override
    public boolean canTakeForPickAll(@NotNull Slot slot)
    {
        return slot.container != resultSlots;
    }

    /**
     * Rematch the recipe against the crafting grid and put the result in the result slot.
     *
     * @param hint recipe to try first; skip searching if the grid still matches it
     * @param send whether to send the result to the client immediately; otherwise a later synchronization sends it
     */
    private void updateResult(@Nullable RecipeHolder<CraftingRecipe> hint, boolean send)
    {
        Level level = player.level();
        if (level.isClientSide())
            return;
        CraftingInput input = craftSlots.asCraftInput();
        ServerPlayer serverPlayer = (ServerPlayer) player;
        ItemStack result = ItemStack.EMPTY;
        Optional<RecipeHolder<CraftingRecipe>> recipe = hint != null && !input.isEmpty() && hint.value().matches(input, level)
                ? Optional.of(hint) : getRecipe(input, level);
        if (recipe.isPresent() && resultSlots.setRecipeUsed(serverPlayer, recipe.get()))
        {
            ItemStack assembled = recipe.get().value().assemble(input);
            if (assembled.isItemEnabled(level.enabledFeatures()))
                result = assembled;
        }
        resultSlots.setItem(0, result);
        if (send)
        {
            menu.setRemoteSlot(resultSlot(), result);
            serverPlayer.connection.send(new ClientboundContainerSetSlotPacket(menu.containerId, menu.incrementStateId(), resultSlot(), result));
        }
    }

    public static Optional<RecipeHolder<CraftingRecipe>> getRecipe(CraftingInput input, Level level)
    {
        return level instanceof ServerLevel serverLevel
                ? serverLevel.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level) : Optional.empty();
    }

    // Return this crafting recipe if the grid still matches it, otherwise null
    private @Nullable RecipeHolder<CraftingRecipe> matching(@Nullable RecipeHolder<?> recipe, CraftingInput input)
    {
        return recipe != null && recipe.value() instanceof CraftingRecipe crafting && crafting.matches(input, player.level())
                ? new RecipeHolder<>(recipe.id(), crafting) : null;
    }

    /**
     * Items remaining in each crafting grid position after one craft, calculated from the result recipe; search again if it no longer matches
     */
    public NonNullList<ItemStack> remainingItems(@Nullable RecipeHolder<?> recipe, CraftingInput input)
    {
        RecipeHolder<CraftingRecipe> crafting = matching(recipe, input);
        if (crafting == null)
            crafting = getRecipe(input, player.level()).orElse(null);
        if (crafting != null)
            return crafting.value().getRemainingItems(input);
        // Without a recipe, the one item taken from each position goes back
        NonNullList<ItemStack> items = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int i = 0; i < items.size(); i++)
            items.set(i, input.getItem(i).copyWithCount(1));
        return items;
    }

    /**
     * Consume ingredients for one craft: the grid changes slot by slot, and the recipe is rematched once after consumption
     */
    public void consumeIngredients(Runnable consume)
    {
        consumingIngredients = true;
        try
        {
            consume.run();
        }
        finally
        {
            consumingIngredients = false;
            if (closeAfterCraft)
            {
                closeAfterCraft = false;
                removed(player);
            }
        }
        updateResult(batchRecipe, batchRecipe == null);
    }

    /**
     * Craft repeatedly: each result slot extraction crafts one item, tries the batch recipe first, and synchronizes the result once at the end
     */
    @Override
    public void craftBatch(Runnable crafts)
    {
        batchRecipe = matching(resultSlots.getRecipeUsed(), craftSlots.asCraftInput());
        try
        {
            crafts.run();
        }
        finally
        {
            batchRecipe = null;
            updateResult(null, true);
        }
    }

    @Override
    public void clearItems(boolean toStorageFirst)
    {
        cleanGrid(toStorageFirst);
    }

    @Override
    public List<Slot> inputSlots()
    {
        return menu.slots.subList(gridStart(), gridEnd());
    }

    /**
     * Clear the crafting grid: return items to storage first if {@code toStorageFirst}, otherwise to the inventory first
     */
    public void cleanGrid(boolean toStorageFirst)
    {
        if (!(player instanceof ServerPlayer))
            return;
        // Empty the grid first: returning an item may run a storage rule that closes the menu, which clears the grid again
        for (ItemStack stack : takeGrid())
            returnStack(menu, storage, stack, toStorageFirst);
    }

    private List<ItemStack> takeGrid()
    {
        List<ItemStack> taken = new ArrayList<>(craftSlots.getItems().stream().filter(stack -> !stack.isEmpty()).map(ItemStack::copy).toList());
        craftSlots.clearContent();
        resultSlots.clearContent();
        return taken;
    }

    /**
     * Return a stack from the work area of this menu as {@link #returnStack(Player, IStackHandler, ItemStack, boolean)} does, but keep it out of storage once the player has lost access.
     * A storage rule can end access while a stack is moving, so ask again for each stack.
     */
    static void returnStack(BDBaseMenu menu, IStackHandler storage, ItemStack stack, boolean toStorageFirst)
    {
        if (menu.mayReturnToStorage(menu.player))
            returnStack(menu.player, storage, stack, toStorageFirst);
        else
            giveTo(menu.player, stack);
    }

    /**
     * Return a stack to the player: send it to storage and inventory in the preferred order, then drop the remainder at the player's feet;
     * skip the inventory if it is unavailable, dropping directly when inventory is preferred. Modifies the supplied stack.
     */
    public static void returnStack(Player player, IStackHandler storage, ItemStack stack, boolean toStorageFirst)
    {
        if (toStorageFirst)
        {
            stack.setCount((int) storage.insert(new ItemStackKey(stack), stack.getCount(), false).amount());
            if (!stack.isEmpty() && canReceive(player))
                InventoryHelper.transferToPlayerInventory(player, stack);
        }
        else if (canReceive(player))
        {
            InventoryHelper.transferToPlayerInventory(player, stack);
            if (!stack.isEmpty())
            {
                long remaining = storage.insert(new ItemStackKey(stack), stack.getCount(), false).amount();
                stack.setCount((int) remaining);
            }
        }
        if (!stack.isEmpty())
            player.drop(stack, false, Prediction.SERVER_ONLY);
    }

    /**
     * Put a stack into the player's inventory, or drop it if the inventory is full or no longer kept
     */
    public static void giveTo(Player player, ItemStack stack)
    {
        if (canReceive(player))
            player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
        else
            player.drop(stack, false, Prediction.SERVER_ONLY);
    }

    /**
     * Whether items placed in the inventory remain there: on disconnect it is already saved; on death it is dropped unless inventory is kept or the player is a spectator.
     * When changing dimensions the player leaves the old dimension before the menu closes, but keeps the inventory, so return items as with a vanilla crafting table.
     */
    public static boolean canReceive(Player player)
    {
        if (!(player instanceof ServerPlayer serverPlayer))
            return player.isAlive();
        if (serverPlayer.hasDisconnected())
            return false;
        if (serverPlayer.isDeadOrDying() || serverPlayer.getRemovalReason() == Entity.RemovalReason.KILLED)
            return serverPlayer.isSpectator() || serverPlayer.level().getGameRules().get(GameRules.KEEP_INVENTORY);
        return !serverPlayer.isRemoved() || serverPlayer.getRemovalReason() == Entity.RemovalReason.CHANGED_DIMENSION;
    }

    /**
     * Close the menu: retained grid items stay in {@link PlayerWorkbenches}; otherwise clear them in the return direction.
     * Items also stay on disconnect: player data was saved before the menu closed and already contains them, so returning them would duplicate them.
     */
    @Override
    public void removed(@NotNull Player player)
    {
        // A crafting listener can close the screen before the ingredients have been consumed.
        if (consumingIngredients)
        {
            closeAfterCraft = true;
            return;
        }
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        PlayerWorkbenches workbenches = PlayerWorkbenches.of(player);
        if (workbenches.keep() || serverPlayer.hasDisconnected())
            resultSlots.clearContent();
        else
            cleanGrid(workbenches.returnToStorage());
    }

    /**
     * Fill the crafting grid with recipe viewer ingredients: clear the grid first, then take ingredients from inventory before storage.
     * If ingredients exceed nine slots and packing is allowed, pack them all into one compressed matter orb.
     */
    @Override
    public boolean fillRecipe(List<IStackKey<?>> inputKeys, List<Long> amount, boolean compressOverflow, @Nullable Identifier recipe)
    {
        // The request comes from the client; validate it fully before touching any items
        if (player.level().isClientSide() || player.containerMenu != menu || !player.isAlive() || player.isSpectator() || !menu.stillValid(player))
            return false;
        if (inputKeys == null || amount == null || inputKeys.size() != amount.size() || inputKeys.size() > 4096)
            return false;
        boolean packed = compressOverflow && inputKeys.size() > craftSlots.getContainerSize();
        if (!packed && inputKeys.size() > craftSlots.getContainerSize())
            return false;
        for (int i = 0; i < inputKeys.size(); i++)
        {
            IStackKey<?> key = inputKeys.get(i);
            Long need = amount.get(i);
            if (key == null || need == null || need < 0)
                return false;
            // Only items can enter the crafting grid; other resources are allowed only when packing into a compressed matter orb
            if (!packed && need > 0 && !key.isEmpty() && !(key instanceof ItemStackKey))
                return false;
            // A matter orb at the nesting limit cannot be packed into a new matter orb
            if (packed && need > 0 && !MatterCompressionBall.canBePacked(key))
                return false;
        }
        if (packed && !fitsInMatterBall(inputKeys, amount))
        {
            // The request is valid but cannot be fulfilled: tell the player why and treat it as handled
            player.sendSystemMessage(Component.translatable("msg.beyonddimensions.matter_compress_ball.too_large"));
            return true;
        }

        // Use what is in the grid before anything else: with a full inventory and network it could only be dropped
        List<ItemStack> previous = takeGrid();
        try
        {
            if (packed)
                transferRecipeToMatterBall(inputKeys, amount, previous);
            else
                fillGrid(inputKeys, amount, previous);
        }
        finally
        {
            for (ItemStack stack : previous)
            {
                if (!stack.isEmpty())
                    returnStack(menu, storage, stack, PlayerWorkbenches.of(player).returnToStorage());
            }
        }
        return true;
    }

    private void fillGrid(List<IStackKey<?>> inputKeys, List<Long> amount, List<ItemStack> previous)
    {

        final int limit = Math.min(craftSlots.getContainerSize(), inputKeys.size());
        for (int i = 0; i < limit; i++)
        {
            long needL = amount.get(i);
            IStackKey<?> key = inputKeys.get(i);

            if (!(key instanceof ItemStackKey itemStackKey) || needL <= 0) continue;

            int need = (int) Math.min(itemStackKey.getVanillaMaxStackSize(), needL);

            // Copy stacks only for actual transfers; the number of slots is limited, so overall performance is manageable
            int remaining = extractFromStacks(previous, itemStackKey.copyStack(), need);
            remaining = extractFromInventory(player.getInventory(), itemStackKey.copyStack(), remaining);
            if (remaining > 0) remaining = extractFromStorage(menu, storage, itemStackKey, remaining);

            int got = need - remaining;
            if (got <= 0) continue;
            // A storage rule may have closed the screen or filled the slot in the meantime
            if (player.containerMenu == menu && craftSlots.getItem(i).isEmpty())
                craftSlots.setItem(i, itemStackKey.copyStackWithCount(got));
            else
                previous.add(itemStackKey.copyStackWithCount(got));
        }
    }

    // Oversized compressed matter orbs disconnect their holder and nearby players; do not pack contents whose encoding exceeds the limit
    private boolean fitsInMatterBall(List<IStackKey<?>> inputKeys, List<Long> amount)
    {
        List<KeyAmount> contents = new ArrayList<>(inputKeys.size());
        for (int i = 0; i < inputKeys.size(); i++)
        {
            contents.add(new KeyAmount(inputKeys.get(i), amount.get(i)));
        }
        ItemStack preview = new ItemStack(BDItems.MATTER_COMPRESS_BALL.get());
        preview.set(BDDataComponents.ISTACK_SLOTS, contents);
        ByteBuf bytes = Unpooled.buffer(256, MAX_MATTER_BALL_BYTES);
        try
        {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(new RegistryFriendlyByteBuf(bytes, player.registryAccess(), ConnectionType.NEOFORGE), preview);
            return true;
        }
        catch (RuntimeException tooLarge)
        {
            return false;
        }
        finally
        {
            bytes.release();
        }
    }

    private void transferRecipeToMatterBall(List<IStackKey<?>> inputKeys, List<Long> amount, List<ItemStack> previous)
    {
        List<KeyAmount> packedContents = new ArrayList<>();
        for (int i = 0; i < inputKeys.size(); i++)
        {
            long needL = i < amount.size() ? amount.get(i) : 0L;
            IStackKey<?> key = inputKeys.get(i);
            if (key == null || key.isEmpty() || needL <= 0L) continue;

            if (key instanceof ItemStackKey itemStackKey)
            {
                int need = (int) Math.min(Integer.MAX_VALUE, needL);
                int remaining = extractFromStacks(previous, itemStackKey.copyStack(), need);
                remaining = extractFromInventory(player.getInventory(), itemStackKey.copyStack(), remaining);
                if (remaining > 0) remaining = extractFromStorage(menu, storage, itemStackKey, remaining);

                int extracted = need - remaining;
                if (extracted > 0)
                {
                    packedContents.add(new KeyAmount(itemStackKey, extracted));
                }
            }
            else if (menu.stillValid(player))
            {
                KeyAmount extracted = storage.extract(key, needL, false, false);
                if (!extracted.isEmpty())
                {
                    packedContents.add(extracted);
                }
            }
        }

        if (!packedContents.isEmpty())
        {
            ItemStack matterBall = new ItemStack(BDItems.MATTER_COMPRESS_BALL.get());
            matterBall.set(BDDataComponents.ISTACK_SLOTS, packedContents);
            if (player.containerMenu == menu && craftSlots.getItem(0).isEmpty())
                craftSlots.setItem(0, matterBall);
            else
                previous.add(matterBall);
        }
    }

    // Take items from these stacks and return the amount still needed
    static int extractFromStacks(List<ItemStack> stacks, ItemStack template, int amount)
    {
        int remaining = amount;
        for (ItemStack stack : stacks)
        {
            if (remaining > 0 && ItemStack.isSameItemSameComponents(stack, template))
            {
                int taken = Math.min(remaining, stack.getCount());
                stack.shrink(taken);
                remaining -= taken;
            }
        }
        return remaining;
    }

    // Take items from the main inventory slots and return the amount still needed
    static int extractFromInventory(Inventory inventory, ItemStack template, int amount)
    {
        int remaining = amount;
        for (int i = 0; i < 36 && remaining > 0; i++)
        {
            ItemStack stack = inventory.getItem(i);
            if (ItemStack.isSameItemSameComponents(stack, template))
            {
                int extract = Math.min(remaining, stack.getCount());
                stack.shrink(extract);
                remaining -= extract;
                inventory.setItem(i, stack.isEmpty() ? ItemStack.EMPTY : stack);
            }
        }
        return remaining;
    }

    // Take items from storage and return the amount still needed. A storage rule can end access after an earlier ingredient.
    static int extractFromStorage(BDBaseMenu menu, IStackHandler storage, IStackKey<?> type, int amount)
    {
        if (!menu.stillValid(menu.player))
            return amount;
        KeyAmount extraction = storage.extract(type, amount, false, false);
        return extraction.amount() > 0 ? amount - (int) extraction.amount() : amount;
    }
}
