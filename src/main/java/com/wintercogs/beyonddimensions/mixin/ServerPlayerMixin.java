package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.common.init.BDCapabilities;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin
{
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void beyonddimensions$readOtherLoaders(ValueInput input, CallbackInfo ci)
    {
        BDCapabilities.readOtherLoaders((ServerPlayer) (Object) this, input);
    }
}
