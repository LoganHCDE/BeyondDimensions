package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.api.dimensionnet.PlayerMoves;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class PlayerMixin
{
    @Unique private ItemStack beyonddimensions$heldBefore = ItemStack.EMPTY;

    @Inject(method = "interactOn", at = @At("HEAD"))
    private void beyonddimensions$rememberHeld(Entity entity, InteractionHand hand, Vec3 location, CallbackInfoReturnable<InteractionResult> cir)
    {
        if ((Object) this instanceof ServerPlayer player)
            beyonddimensions$heldBefore = player.getItemInHand(hand).copy();
    }

    // The item may be in an item frame or on an armor stand now
    @Inject(method = "interactOn", at = @At("RETURN"))
    private void beyonddimensions$onHeldItemGiven(Entity entity, InteractionHand hand, Vec3 location, CallbackInfoReturnable<InteractionResult> cir)
    {
        if ((Object) this instanceof ServerPlayer player && !ItemStack.matches(beyonddimensions$heldBefore, player.getItemInHand(hand)))
            PlayerMoves.onItemGivenAway(player);
        beyonddimensions$heldBefore = ItemStack.EMPTY;
    }
}
