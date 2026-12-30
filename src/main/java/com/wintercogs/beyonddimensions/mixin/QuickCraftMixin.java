package com.wintercogs.beyonddimensions.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.wintercogs.beyonddimensions.common.item.NetedItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin({CraftingMenu.class, InventoryMenu.class, MerchantMenu.class, ItemCombinerMenu.class})
abstract class QuickCraftMixin
{
    @WrapMethod(method = "quickMoveStack")
    private ItemStack beyonddimensions$bindResult(Player player, int index, Operation<ItemStack> move)
    {
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        Slot slot = menu.getSlot(index);
        if (!player.level().isClientSide() && slot.getItem().getItem() instanceof NetedItem item
                && (slot instanceof ResultSlot || slot instanceof MerchantResultSlot
                || menu instanceof SmithingMenu smithing && index == smithing.getResultSlot()))
            return item.quickCraft(slot, player, () -> move.call(player, index));
        return move.call(player, index);
    }
}
