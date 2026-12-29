package com.wintercogs.beyonddimensions.common.menu;

import com.wintercogs.beyonddimensions.api.menu.workbench.PlayerWorkbenches;
import com.wintercogs.beyonddimensions.api.storage.handler.IStackHandler;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.AbstractUnorderedStackHandler;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.UnorderedStackHandlerRemoveZero;
import com.wintercogs.beyonddimensions.common.menu.widget.CraftingWidget;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import static com.wintercogs.beyonddimensions.common.init.BDMenus.Dimensions_Net_Terminal_Menu;

/**
 * Storage menu opened by a storage terminal (block or item); workstation items belong to the player's {@link PlayerWorkbenches}
 */
public class DimensionsNetTerminalMenu extends DimensionsNetMenu
{
    private ItemStack terminalStack = null;
    private BlockPos entityPos = null;

    public DimensionsNetTerminalMenu(int id, Inventory playerInventory, @Nullable FriendlyByteBuf data)
    {
        this(id, playerInventory, new UnorderedStackHandlerRemoveZero(AbstractUnorderedStackHandler.UiTimestampPolicy.NONE), null, null, readWorkbenches(data));
    }

    public DimensionsNetTerminalMenu(int id, Inventory playerInventory, AbstractUnorderedStackHandler data, @Nullable ItemStack terminalItem, @Nullable BlockPos entityPos)
    {
        this(id, playerInventory, data, terminalItem, entityPos, null);
    }

    private DimensionsNetTerminalMenu(int id, Inventory playerInventory, AbstractUnorderedStackHandler data, @Nullable ItemStack terminalItem,
                                      @Nullable BlockPos entityPos, @Nullable List<Identifier> workbenches)
    {
        super(Dimensions_Net_Terminal_Menu.get(), id, playerInventory, data, workbenches);
        if (!player.level().isClientSide())
        {
            this.terminalStack = terminalItem;
            this.entityPos = entityPos;
        }
    }

    /**
     * Older terminals stored crafting grid items on themselves; return those items to the player when opening one
     */
    public static void returnLegacyCraftItems(Player player, IStackHandler storage, Iterable<ItemStack> items)
    {
        for (ItemStack stack : items)
        {
            if (!stack.isEmpty())
                CraftingWidget.returnStack(player, storage, stack.copy(), true);
        }
    }

    /**
     * Anyone holding a terminal can use it regardless of network membership; deletion of the network, removal of the terminal, or absence of the item invalidates it
     */
    @Override
    public boolean stillValid(@NotNull Player player)
    {
        if (player.level().isClientSide())
            return true;
        if (!networkExists())
            return false;
        if (entityPos != null)
        {
            BlockEntity be = player.level().getBlockEntity(entityPos);
            return be != null && !be.isRemoved();
        }
        else
        {
            return terminalStack != null && !terminalStack.isEmpty();
        }
    }
}
