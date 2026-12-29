package dev.compixel.forge.mixin;

import dev.compixel.forge.sync.MenuSyncNetworking;
import java.util.OptionalInt;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Starts the synchronization session of a menu right behind the packet that opens it. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
    @Inject(method = "openMenu", at = @At("RETURN"))
    private void compixel$opened(MenuProvider provider, CallbackInfoReturnable<OptionalInt> callback) {
        var player = (ServerPlayer) (Object) this;
        if (callback.getReturnValue().isPresent()) MenuSyncNetworking.opened(player, player.containerMenu);
    }
}
