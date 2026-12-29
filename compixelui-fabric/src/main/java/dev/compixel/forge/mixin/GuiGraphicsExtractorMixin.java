package dev.compixel.forge.mixin;

import dev.compixel.forge.OverlayEvents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A tooltip of the screen stays hidden while a Compose overlay covers the pointer. */
@Mixin(GuiGraphicsExtractor.class)
abstract class GuiGraphicsExtractorMixin {
    @Inject(method = "tooltip", at = @At("HEAD"), cancellable = true)
    private void compixel$coveredTooltip(CallbackInfo callback) {
        if (OverlayEvents.coversTooltip((GuiGraphicsExtractor) (Object) this)) callback.cancel();
    }
}
