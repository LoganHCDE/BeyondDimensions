package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.client.PendingDrops;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
abstract class MultiPlayerGameModeMixin
{
    @Inject(method = "dropItem", at = @At("HEAD"))
    private void beyonddimensions$predictDrop(LocalPlayer player, boolean all, CallbackInfo ci)
    {
        ((PendingDrops) player.inventoryMenu).beyonddimensions$predictDrop(player.getInventory(), all);
    }
}
