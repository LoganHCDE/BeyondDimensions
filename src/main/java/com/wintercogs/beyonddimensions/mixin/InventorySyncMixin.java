package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.client.PendingDrops;
import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(AbstractContainerMenu.class)
abstract class InventorySyncMixin implements PendingDrops
{
    @Unique
    private List<ItemStack> beyonddimensions$atClose;

    @Unique
    private int[] beyonddimensions$drops;

    // Unlike a container click, Q carries no state ID. Vanilla assumes the client has
    // already applied it. Replay those drops on a correction that predates the key press.
    @Override
    public void beyonddimensions$predictDrop(Inventory inventory, boolean all)
    {
        if (beyonddimensions$drops == null) return;
        var slot = ((InventoryMenu) (Object) this).findSlot(inventory, inventory.getSelectedSlot());
        if (slot.isEmpty()) return;
        int index = slot.getAsInt();
        if (all) beyonddimensions$drops[index] = Integer.MAX_VALUE;
        else if (beyonddimensions$drops[index] < Integer.MAX_VALUE) beyonddimensions$drops[index]++;
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void beyonddimensions$rememberInventory(Player player, CallbackInfo ci)
    {
        if (player.level().isClientSide() && (Object) this instanceof BDBaseMenu)
        {
            // The server sends one full inventory update on close. A click sent before it
            // arrives must use that revision or vanilla sends another snapshot over later drops.
            player.inventoryMenu.incrementStateId();
            var inventory = (InventorySyncMixin) (Object) player.inventoryMenu;
            inventory.beyonddimensions$atClose = player.inventoryMenu.getItems().stream().map(ItemStack::copy).toList();
            inventory.beyonddimensions$drops = new int[inventory.beyonddimensions$atClose.size()];
        }
    }

    // The close snapshot confirms the state before later predictions such as Q. Apply corrections
    // for missed transfers, but do not undo a newer change to a slot the server already agreed on.
    @ModifyVariable(method = "initializeContents", at = @At("HEAD"), argsOnly = true)
    private List<ItemStack> beyonddimensions$mergeCloseSnapshot(List<ItemStack> items)
    {
        List<ItemStack> before = beyonddimensions$atClose;
        int[] drops = beyonddimensions$drops;
        beyonddimensions$atClose = null;
        beyonddimensions$drops = null;
        if (before == null || before.size() != items.size() || !((Object) this instanceof InventoryMenu menu))
            return items;
        List<ItemStack> merged = new ArrayList<>(items);
        for (int i = 0; i < items.size(); i++)
        {
            ItemStack current = menu.getSlot(i).getItem();
            ItemStack confirmed = items.get(i);
            if (ItemStack.matches(before.get(i), confirmed) && !ItemStack.matches(current, confirmed))
                merged.set(i, current.copy());
            else if (drops[i] > 0)
                merged.set(i, confirmed.copyWithCount(Math.max(0, confirmed.getCount() - drops[i])));
        }
        return merged;
    }
}
