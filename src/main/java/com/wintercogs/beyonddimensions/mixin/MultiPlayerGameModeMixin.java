package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.client.CreativeEdits;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
abstract class MultiPlayerGameModeMixin
{
    @Inject(method = "handleCreativeModeItemAdd", at = @At("HEAD"))
    private void beyonddimensions$editSlot(ItemStack stack, int slot, CallbackInfo ci)
    {
        if (slot >= 0 && Minecraft.getInstance().gui.screen() instanceof CreativeEdits screen)
            screen.beyonddimensions$editedSlots().set(slot);
    }
}
