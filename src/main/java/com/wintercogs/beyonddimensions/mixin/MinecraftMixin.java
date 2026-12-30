package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.client.event.listener.ConfigCardListener;
import com.wintercogs.beyonddimensions.client.init.BDShortKeys;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftMixin
{
    @Shadow
    public @Nullable LocalPlayer player;

    @Inject(method = "pickBlockOrEntity", at = @At("HEAD"), cancellable = true)
    private void beyonddimensions$storeBeforePick(CallbackInfo ci)
    {
        if (BDShortKeys.consumeSneakStore())
            ci.cancel();
    }

    @Inject(method = "startUseItem", cancellable = true,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/InteractionHand;values()[Lnet/minecraft/world/InteractionHand;"))
    private void beyonddimensions$useConfigCard(CallbackInfo ci)
    {
        if (!ConfigCardListener.onUse())
            return;
        player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getInteractAnimation(), false);
        ci.cancel();
    }
}
