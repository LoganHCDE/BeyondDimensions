package com.wintercogs.beyonddimensions.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.wintercogs.beyonddimensions.common.item.NetedItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractContainerMenu.class)
abstract class QuickCraftMixin
{
    @WrapOperation(method = "doClick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;quickMoveStack(Lnet/minecraft/world/entity/player/Player;I)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack beyonddimensions$bindResult(AbstractContainerMenu menu, Player player, int index, Operation<ItemStack> move)
    {
        Slot slot = menu.getSlot(index);
        if (!player.level().isClientSide() && slot.getItem().getItem() instanceof NetedItem item
                && (slot instanceof ResultSlot || slot instanceof MerchantResultSlot
                || menu instanceof SmithingMenu smithing && index == smithing.getResultSlot()))
            return item.quickCraft(slot, player, () -> move.call(menu, player, index));
        return move.call(menu, player, index);
    }
}
