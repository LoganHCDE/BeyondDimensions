package com.wintercogs.beyonddimensions.common.menu;

import com.google.common.base.Suppliers;
import com.wintercogs.beyonddimensions.api.dimensionnet.NetSaves;
import com.wintercogs.beyonddimensions.api.menu.interaction.SlotClick;
import com.wintercogs.beyonddimensions.api.menu.interaction.SlotInteractions;
import com.wintercogs.beyonddimensions.api.menu.widget.BatchCraftWidget;
import com.wintercogs.beyonddimensions.api.menu.widget.MenuWidget;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.common.menu.sync.BDMenuCommands;
import com.wintercogs.beyonddimensions.common.menu.sync.BDMenuResources;
import com.wintercogs.beyonddimensions.common.menu.widget.CraftingWidget;
import com.wintercogs.beyonddimensions.common.menu.widget.slot.AbstractStackTypedSlot;
import com.wintercogs.beyonddimensions.common.menu.widget.slot.DisorderedSlotGroupSync;
import dev.compixel.slots.SlotTransferRoutes;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeAccess;
import org.anti_ad.mc.ipn.api.IPNIgnore;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

// Basic methods for Beyond Dimensions mod UI menus.
// Primarily overrides network synchronization and click events so the parent does not handle StoredStackSlot contents.
@IPNIgnore
public abstract class BDBaseMenu extends AbstractContainerMenu implements dev.compixel.forge.sync.SyncedMenu
{

    public final Player player;
    private BDMenuResources resources;
    private BDMenuCommands commands;

    public final BDMenuCommands commands()
    {
        if (commands == null) commands = new BDMenuCommands(this);
        return commands;
    }

    private boolean vanillaSnapshot;

    public final boolean isVanillaSnapshot()
    {
        return vanillaSnapshot;
    }

    public final BDMenuResources resources()
    {
        if (resources == null) resources = new BDMenuResources(this);
        return resources;
    }

    @Override
    public abstract dev.compixel.forge.sync.MenuSync<? extends BDBaseMenu> menuSync();

    // Slot indices for the player inventory during quick move. For example, with zero-based indices the inventory spans 54 to 89.
    public int inventoryStartIndex = -1; // Start index is 54.
    public int inventoryEndIndex = -1;   // End index plus 1 is 90.

    // Target slot range for quick transfers from vanilla slots.
    protected int vanillaQuickMoveStartIndex = -1;
    protected int vanillaQuickMoveEndIndex = -1;

    private SlotTransferRoutes quickMoveRoutes;

    /**
     * Build after all slots have been added; subclasses can declare named groups and routes.
     */
    protected SlotTransferRoutes createQuickMoveRoutes()
    {
        var builder = SlotTransferRoutes.builder(slots.size());
        int start = vanillaQuickMoveStartIndex, end = vanillaQuickMoveEndIndex;
        // Settings menus with only the player's slots have no machine inventory to move into.
        if (start < 0 && inventoryStartIndex == 0 && inventoryEndIndex == 36 && slots.size() == inventoryEndIndex)
            return builder.group("inventory", 0, 27).group("hotbar", 27, 36)
                    .route("inventory", "hotbar").route("hotbar", "inventory").build();
        if (start < 0 || start >= end || end > slots.size()) return builder.build();
        builder.group("storage", start, end);
        if (start > 0) builder.group("before_storage", 0, start).route("before_storage", "storage");
        if (end < slots.size()) builder.group("after_storage", end, slots.size()).route("after_storage", "storage");
        return builder.build();
    }

    public final SlotTransferRoutes quickMoveRoutes()
    {
        if (quickMoveRoutes == null) quickMoveRoutes = createQuickMoveRoutes();
        return quickMoveRoutes;
    }

    public List<DisorderedSlotGroupSync> slotGroupSyncs = new ArrayList<>();

    private final List<MenuWidget> widgets = new ArrayList<>();
    private RecipeAccess recipes;

    protected BDBaseMenu(@Nullable MenuType<?> menuType, int containerId, Inventory playerInventory)
    {
        super(menuType, containerId);
        this.player = playerInventory.player;
        recipes = player.level().recipeAccess();
    }

    // A result can be taken by a packet before the next broadcast.
    private void refreshRecipes()
    {
        if (player.level().isClientSide() || recipes == player.level().recipeAccess())
            return;
        recipes = player.level().recipeAccess();
        for (MenuWidget widget : widgets)
            widget.recipesChanged();
    }

    protected void addSlotGroupSync(DisorderedSlotGroupSync slotGroupSync)
    {
        slotGroupSyncs.add(slotGroupSync);
    }

    /**
     * Menu widgets in insertion order
     */
    public final List<MenuWidget> widgets()
    {
        return Collections.unmodifiableList(widgets);
    }

    /**
     * Widget of this type, or null if absent from the menu
     */
    public final <W extends MenuWidget> @Nullable W widget(Class<W> type)
    {
        for (MenuWidget widget : widgets)
        {
            if (type.isInstance(widget))
                return type.cast(widget);
        }
        return null;
    }

    /**
     * Register a widget whose slots have already been added
     */
    protected final <W extends MenuWidget> W addWidget(W widget)
    {
        widgets.add(widget);
        quickMoveRoutes = null;
        return widget;
    }

    /**
     * For {@link MenuWidget} to add its own slots only
     */
    @ApiStatus.Internal
    public final void addWidgetSlot(Slot slot)
    {
        addSlot(slot);
    }

    /**
     * For {@link MenuWidget} to add integers to synchronize only
     */
    @ApiStatus.Internal
    public final void addWidgetData(DataSlot data)
    {
        addDataSlot(data);
    }

    @Override
    public void slotsChanged(@NotNull Container container)
    {
        for (MenuWidget widget : widgets)
        {
            if (widget.ownsContainer(container))
            {
                widget.slotsChanged(container);
                return;
            }
        }
        super.slotsChanged(container);
    }

    @Override
    protected @NotNull Slot addSlot(@NotNull Slot slot)
    {
        quickMoveRoutes = null;
        if (slot instanceof AbstractStackTypedSlot resource && resource.isOrdered()) resources().slotAdded(resource);
        return super.addSlot(slot);
    }

    @Override
    public void broadcastChanges()
    {
        refreshRecipes();
        // Vanilla method with AbstractStackTypedSlot handling removed.
        for (int i = 0; i < this.slots.size(); ++i)
        {
            Slot slot = this.slots.get(i);
            if (slot instanceof AbstractStackTypedSlot)
                continue; // Prevent broadcastChanges from automatically syncing StoredItemStackSlot so it can be handled separately.
            ItemStack itemstack = slot.getItem();
            Objects.requireNonNull(itemstack);
            Supplier<ItemStack> supplier = Suppliers.memoize(itemstack::copy);
            this.triggerSlotListeners(i, itemstack, supplier);
            this.synchronizeSlotToRemote(i, itemstack, supplier);
        }

        this.synchronizeCarriedToRemote();

        for (int j = 0; j < this.dataSlots.size(); ++j)
        {
            DataSlot dataslot = this.dataSlots.get(j);
            int k = dataslot.get();
            if (dataslot.checkAndClearUpdateFlag())
            {
                this.updateDataSlotListeners(j, k);
            }

            this.synchronizeDataSlotToRemote(j, k);
        }

        // Ordered slots (flag slots and interface and furnace resource slots) have no change subscription; the server compares them during each broadcast before syncing.
        if (!player.level().isClientSide() && resources != null) resources.pollOrdered();
    }

    protected final boolean canUseSlotActions()
    {
        refreshRecipes();
        return !player.level().isClientSide() && player.containerMenu == this && player.isAlive()
                && !player.isSpectator() && stillValid(player);
    }

    // Custom clicks are handled by interactions registered in SlotInteractions.
    public void customClickHandler(int slotIndex, KeyAmount clickedStack, int button, int modifiers)
    {
        customClickHandler(slotIndex, clickedStack, button, modifiers, -1);
    }

    /**
     * @param modifiers held modifier keys, see {@link SlotClick#SHIFT} and others
     * @param requested requested extraction amount ("take x" in the right-click menu), or -1 if absent
     */
    public void customClickHandler(int slotIndex, KeyAmount clickedStack, int button, int modifiers, long requested)
    {
        // Packet contents are requests only: validate before indexing or changing server items; clamp amounts to the server stack limit.
        if (!canUseSlotActions() || slotIndex < 0 || slotIndex >= slots.size()
                || !SlotClick.isValidInput(button, modifiers)
                || clickedStack == null || clickedStack.amount() < 0) return;
        long maxStack = Math.max(0L, clickedStack.key().getVanillaMaxStackSize());
        KeyAmount clamped = clickedStack.amount() > maxStack
                ? new KeyAmount(clickedStack.key(), maxStack)
                : clickedStack;
        long clampedRequested = requested > maxStack ? maxStack : requested;
        ItemStack before = getCarried().copy();
        SlotInteractions.dispatch(SlotClick.of(this, player, slots.get(slotIndex), clamped, button, modifiers, clampedRequested));
        // Slot updates advance the state ID, but vanilla cursor packets do not. A click sent
        // before this cursor arrived must trigger vanilla's full resync, even on a matching prediction.
        if (!ItemStack.matches(before, getCarried()))
            incrementStateId();
    }

    // Marker only; override as needed.
    @Override
    public void broadcastFullState()
    {
        boolean previous = vanillaSnapshot;
        vanillaSnapshot = true;
        try
        {
            super.broadcastFullState();
        }
        finally
        {
            vanillaSnapshot = previous;
        }
    }

    @Override
    public void sendAllDataToRemote()
    {
        boolean previous = vanillaSnapshot;
        vanillaSnapshot = true;
        try
        {
            super.sendAllDataToRemote();
        }
        finally
        {
            vanillaSnapshot = previous;
        }
    }

    // The slot of the double-click in progress, or -1
    private int pickAllFrom = -1;

    /**
     * Vanilla container clicks do not affect BD slots; {@link #customClickHandler} handles their clicks.
     * Vanilla clicks give the player the item and clear the slot, but BD slot contents are in storage and would not be cleared.
     */
    @Override
    public void clicked(int slotId, int button, @NotNull ContainerInput clickType, @NotNull Player player)
    {
        refreshRecipes();
        if (slotId >= 0 && slotId < slots.size() && slots.get(slotId) instanceof AbstractStackTypedSlot)
            return;
        if (clickType == ContainerInput.THROW && button == 1 && isRefillingResult(slotId))
        {
            throwResults(slotId, player);
            return;
        }
        pickAllFrom = clickType == ContainerInput.PICKUP_ALL ? slotId : -1;
        super.clicked(slotId, button, clickType, player);
    }

    private boolean isRefillingResult(int slotId)
    {
        for (MenuWidget widget : widgets)
        {
            if (widget instanceof BatchCraftWidget batch && batch.isResultSlot(slotId))
                return true;
        }
        return false;
    }

    // Vanilla throws results until the inputs run out, but these inputs refill from the network. Stop after one stack.
    private void throwResults(int slotId, Player player)
    {
        ItemStack first = slots.get(slotId).getItem().copy();
        int times = first.isEmpty() ? 0 : Math.max(1, first.getMaxStackSize() / first.getCount());
        for (int i = 0; i < times && ItemStack.isSameItem(slots.get(slotId).getItem(), first); i++)
            super.clicked(slotId, 0, ContainerInput.THROW, player);
    }

    // Fully override quick move behavior.
    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int slotIndex)
    {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean moveItemStackTo(@NotNull ItemStack stack, int startIndex, int endIndex, boolean reverseDirection)
    {
        return false;
    }

    // Override
    @Override
    public abstract boolean stillValid(@NotNull Player player);

    /** Whether the player still has access to storage when the menu closes. */
    public boolean mayReturnToStorage(@NotNull Player player)
    {
        return stillValid(player);
    }

    /**
     * Whether the block of this screen still exists and the player is near enough, with the same tolerance as vanilla containers
     */
    protected static boolean canReach(Player player, @Nullable BlockEntity be)
    {
        if (be == null || be.isRemoved())
            return false;
        return player.level().isClientSide() || be.getLevel() == player.level() && player.isWithinBlockInteractionRange(be.getBlockPos(), 4.0);
    }

    @Override
    public boolean canTakeItemForPickAll(@NotNull ItemStack stack, @NotNull Slot slot)
    {
        if (slot instanceof AbstractStackTypedSlot)
            return false;
        for (MenuWidget widget : widgets)
        {
            // The screen shows one workstation at a time, so a double-click outside a widget leaves its slots alone
            if (widget.owns(slot.index) && (!widget.owns(pickAllFrom) || !widget.canTakeForPickAll(slot)))
                return false;
        }
        return super.canTakeItemForPickAll(stack, slot);
    }

    @Override
    public void removed(@NotNull Player player)
    {
        // A device screen closes as soon as the device drops at death. Vanilla would then put the cursor stack into the inventory that the respawn discards.
        if (!player.level().isClientSide() && !getCarried().isEmpty() && !CraftingWidget.canReceive(player))
        {
            ItemStack carried = getCarried();
            setCarried(ItemStack.EMPTY);
            player.drop(carried, false, Prediction.SERVER_ONLY);
        }
        // The full inventory below already includes the returned stack. In creative
        // a separate slot packet could undo an edit the player made in the picker.
        if (!player.level().isClientSide() && player.hasInfiniteMaterials() && !getCarried().isEmpty())
        {
            player.getInventory().placeItemBackInInventory(getCarried(), false, Prediction.SERVER_ONLY);
            setCarried(ItemStack.EMPTY);
        }
        super.removed(player);
        NetSaves.onNetUsed(player);
        for (var group : slotGroupSyncs) group.dispose();
        if (resources != null) resources.close();
        for (MenuWidget widget : widgets) widget.removed(player);
        // The client ignores late slot updates for this menu. Even a slot back at its opening
        // value may have looked empty at close. Start a new inventory revision including the cursor.
        if (!player.level().isClientSide())
        {
            // Vanilla copies our remote slots into the inventory menu after removed(). Keep
            // them in sync so it won't resend returned items over a later drop.
            for (var slot : slots)
                if (slot.container == player.getInventory())
                    setRemoteSlot(slot.index, slot.getItem());
            player.inventoryMenu.sendAllDataToRemote();
        }
    }
}
