package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.api.dimensionnet.PlayerMoves;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(HopperBlockEntity.class)
abstract class HopperPickupMixin
{
    @Inject(method = "addItem(Lnet/minecraft/world/Container;Lnet/minecraft/world/entity/item/ItemEntity;)Z", at = @At("RETURN"))
    private static void beyonddimensions$onPickup(Container container, ItemEntity drop, CallbackInfoReturnable<Boolean> cir)
    {
        if (cir.getReturnValueZ() && container instanceof HopperBlockEntity)
            PlayerMoves.onHopperPickup(drop);
    }
}
