package dev.compixel.forge.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.compixel.forge.ClientBootstrap;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Compose screens prepare native images before the screen draws and add their overlay above everything on it. */
@Mixin(value = Gui.class, priority = 1500)
abstract class GuiMixin {
    @WrapOperation(
            method = "extractRenderState",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/screens/Screen;extractRenderStateWithTooltipAndSubtitles(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
    private void compixel$screen(Screen screen, GuiGraphicsExtractor graphics, Operation<Void> original) {
        ClientBootstrap.prepareScreen(screen, graphics);
        original.call(screen, graphics);
        ClientBootstrap.renderScreenOverlay(screen, graphics);
    }
}
