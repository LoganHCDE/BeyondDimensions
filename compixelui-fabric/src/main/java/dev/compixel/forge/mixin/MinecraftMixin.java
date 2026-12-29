package dev.compixel.forge.mixin;

import dev.compixel.forge.ClientBootstrap;
import dev.compixel.forge.render.FrameRetirement;
import dev.compixel.forge.resources.BuiltinResources;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.packs.repository.RepositorySource;
import org.apache.commons.lang3.ArrayUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Client moments that Fabric API has no event for: the end of a frame, leaving a world and the resource packs. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Shadow
    public ClientLevel level;

    @ModifyArg(
            method = "<init>",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/server/packs/repository/PackRepository;<init>([Lnet/minecraft/server/packs/repository/RepositorySource;)V"))
    private RepositorySource[] compixel$builtinResources(RepositorySource[] sources) {
        return ArrayUtils.add(sources, BuiltinResources.INSTANCE.source());
    }

    @Inject(
            method = "renderFrame",
            at =
                    @At(
                            value = "INVOKE",
                            target = "Lnet/minecraft/client/renderer/GameRenderer;render()V",
                            shift = At.Shift.AFTER))
    private void compixel$finishFrame(CallbackInfo callback) {
        FrameRetirement.INSTANCE.finish();
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At("HEAD"))
    private void compixel$leaveWorld(CallbackInfo callback) {
        if (level != null) ClientBootstrap.leaveWorld();
    }

    @Inject(method = "clearClientLevel", at = @At("HEAD"))
    private void compixel$reconfigure(CallbackInfo callback) {
        if (level != null) ClientBootstrap.leaveWorld();
    }
}
