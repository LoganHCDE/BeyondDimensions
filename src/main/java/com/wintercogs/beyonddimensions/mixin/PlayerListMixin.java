package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.api.dimensionnet.PlayerMoves;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerList.class)
abstract class PlayerListMixin
{
    @Inject(method = "saveAll", at = @At("TAIL"))
    private void beyonddimensions$onAllPlayersSaved(CallbackInfo ci)
    {
        PlayerMoves.onAllPlayersSaved();
    }
}
