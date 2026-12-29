package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.client.init.BDShortKeys;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class KeyboardHandlerMixin
{
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void beyonddimensions$ignoreBindingRepeat(long window, int action, KeyEvent event, CallbackInfo ci)
    {
        var client = Minecraft.getInstance();
        if (window == client.getWindow().handle() && BDShortKeys.ignoreBindingRepeat(event))
            ci.cancel();
    }
}
