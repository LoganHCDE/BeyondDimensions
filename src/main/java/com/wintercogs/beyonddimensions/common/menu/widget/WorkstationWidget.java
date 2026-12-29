package com.wintercogs.beyonddimensions.common.menu.widget;

import com.wintercogs.beyonddimensions.api.menu.widget.ClearableWidget;
import com.wintercogs.beyonddimensions.api.menu.widget.MenuWidget;
import com.wintercogs.beyonddimensions.api.menu.widget.RecipeFillWidget;
import com.wintercogs.beyonddimensions.api.menu.workbench.PlayerWorkbenches;
import com.wintercogs.beyonddimensions.api.storage.handler.IStackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu;
import dev.compixel.slots.SlotTransferRoutes;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Widget embedding a vanilla workstation menu: input and result slots come directly from it, and recipes, consumption, XP and sounds follow vanilla.
 * The vanilla menu is used only for its logic and is not opened as the player's menu.
 * Input items are saved to the player's {@link PlayerWorkbenches} as they change: restore retained items on reopening, or return them in the chosen direction.
 *
 * @param <V> vanilla menu type
 */
public abstract class WorkstationWidget<V extends AbstractContainerMenu & WorkstationWidget.Inputs> extends MenuWidget
        implements ClearableWidget, RecipeFillWidget
{
    /**
     * Implemented by a vanilla menu subclass: call {@code listener} when input slot contents change
     */
    public interface Inputs
    {
        void onInputsChanged(Runnable listener);
    }

    protected final V vanilla;
    private final Identifier workbench;
    protected final IStackHandler storage;
    private final String group;
    private final int inputs;

    /**
     * @param workbench workstation ID used to store retained items
     * @param group     Shift transfer group name; the result slot group adds {@code _result}
     * @param inputs    number of input slots at the start of the vanilla menu, followed by the result slot
     */
    protected WorkstationWidget(BDBaseMenu menu, Identifier workbench, IStackHandler storage, V vanilla, String group, int inputs)
    {
        super(menu);
        this.vanilla = vanilla;
        this.workbench = workbench;
        this.storage = storage;
        this.group = group;
        this.inputs = inputs;
        for (int i = 0; i < inputs; i++)
            addSlot(vanilla.slots.get(i));
        addSlot(menuResultSlot(vanilla.slots.get(inputs)));
        // The server restores previously retained items and records each change, so disconnects or crashes do not lose them
        if (menu.player instanceof ServerPlayer)
        {
            NonNullList<ItemStack> kept = kept();
            for (int i = 0; i < inputs; i++)
            {
                if (!kept.get(i).isEmpty())
                    vanilla.slots.get(i).set(kept.get(i).copy());
            }
            vanilla.onInputsChanged(this::keepInputs);
        }
    }

    /**
     * Vanilla menu position: the server plays sounds at the player's position when opened; the client does not need it
     */
    protected static ContainerLevelAccess access(Player player)
    {
        return player.level().isClientSide() ? ContainerLevelAccess.NULL : ContainerLevelAccess.create(player.level(), player.blockPosition());
    }

    /**
     * Result slot added to the menu, by default the vanilla menu slot. Called during widget construction; implementations cannot use subclass fields.
     */
    protected Slot menuResultSlot(Slot vanillaResult)
    {
        return vanillaResult;
    }

    /**
     * First input slot index
     */
    public int inputStart()
    {
        return start();
    }

    /**
     * Result slot index
     */
    public int resultSlot()
    {
        return start() + inputs;
    }

    public boolean isResultSlot(int index)
    {
        return index == resultSlot();
    }

    @Override
    public void addQuickMoveRoutes(SlotTransferRoutes.Builder routes)
    {
        // Send input items back to storage; send the result to inventory first, then storage if it does not fit
        routes.group(group, inputStart(), resultSlot()).route(group, "storage");
        routes.group(group + "_result", resultSlot(), end()).route(group + "_result", "player", "storage");
    }

    @Override
    public boolean canTakeForPickAll(@NotNull Slot slot)
    {
        return !isResultSlot(slot.index);
    }

    @Override
    public void clearItems(boolean toStorageFirst)
    {
        returnInputs(toStorageFirst);
    }

    @Override
    public List<Slot> inputSlots()
    {
        return menu.slots.subList(inputStart(), resultSlot());
    }

    /**
     * Fill input slots from ingredients: clear existing items in the return direction, then take each ingredient from inventory before storage; skip ingredients that cannot fit
     */
    @Override
    public boolean fillRecipe(List<IStackKey<?>> keys, List<Long> amounts, boolean compress, @Nullable Identifier recipe)
    {
        Player player = menu.player;
        // The request comes from the client; validate it fully before touching any items
        if (player.level().isClientSide() || player.containerMenu != menu || !player.isAlive() || player.isSpectator() || !menu.stillValid(player))
            return false;
        if (keys.size() != amounts.size() || keys.size() > inputs)
            return false;
        for (int i = 0; i < keys.size(); i++)
        {
            IStackKey<?> key = keys.get(i);
            Long need = amounts.get(i);
            if (key == null || need == null || need < 0 || need > 0 && !key.isEmpty() && !(key instanceof ItemStackKey))
                return false;
        }
        returnInputs(PlayerWorkbenches.of(player).returnToStorage());
        for (int i = 0; i < keys.size(); i++)
        {
            if (!(keys.get(i) instanceof ItemStackKey key) || amounts.get(i) <= 0)
                continue;
            Slot slot = menu.slots.get(inputStart() + i);
            ItemStack template = key.copyStack();
            if (!slot.mayPlace(template))
                continue;
            int need = (int) Math.min(slot.getMaxStackSize(template), amounts.get(i));
            int remaining = CraftingWidget.extractFromInventory(player.getInventory(), template, need);
            if (remaining > 0)
                remaining = CraftingWidget.extractFromStorage(storage, key, remaining);
            if (need > remaining)
                slot.set(key.copyStackWithCount(need - remaining));
        }
        filled(recipe);
        return true;
    }

    /**
     * Called after filling a recipe, for example to select it in the stonecutter
     */
    protected void filled(@Nullable Identifier recipe)
    {
    }

    @Override
    public void removed(@NotNull Player player)
    {
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        // Retained or disconnected items are already saved in player data and are restored on reopening
        PlayerWorkbenches workbenches = PlayerWorkbenches.of(player);
        if (!workbenches.keep() && !serverPlayer.hasDisconnected())
            returnInputs(workbenches.returnToStorage());
    }

    private NonNullList<ItemStack> kept()
    {
        return PlayerWorkbenches.of(menu.player).items(workbench, inputs);
    }

    private void keepInputs()
    {
        NonNullList<ItemStack> kept = kept();
        for (int i = 0; i < inputs; i++)
            kept.set(i, vanilla.slots.get(i).getItem().copy());
    }

    // Return input items to the player: storage first if toStorageFirst, otherwise inventory first
    private void returnInputs(boolean toStorageFirst)
    {
        if (!(menu.player instanceof ServerPlayer))
            return;
        for (int i = 0; i < inputs; i++)
        {
            Slot slot = menu.slots.get(inputStart() + i);
            ItemStack stack = slot.getItem();
            if (stack.isEmpty())
                continue;
            slot.set(ItemStack.EMPTY);
            CraftingWidget.returnStack(menu.player, storage, stack.copy(), toStorageFirst);
        }
    }
}
