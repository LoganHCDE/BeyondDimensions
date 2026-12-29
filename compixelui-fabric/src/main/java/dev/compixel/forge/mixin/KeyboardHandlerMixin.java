package dev.compixel.forge.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.compixel.forge.OverlayEvents;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.PreeditEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Compose overlays and focused text fields take keys before other mods, as recipe viewers bind plain letters. */
@Mixin(value = KeyboardHandler.class, priority = 1500)
abstract class KeyboardHandlerMixin {
    @WrapOperation(
            method = "keyPress",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/screens/Screen;keyPressed(Lnet/minecraft/client/input/KeyEvent;)Z"))
    private boolean compixel$keyDown(Screen screen, KeyEvent event, Operation<Boolean> original) {
        return OverlayEvents.keyDown(screen, event) || original.call(screen, event);
    }

    @WrapOperation(
            method = "keyPress",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/screens/Screen;keyReleased(Lnet/minecraft/client/input/KeyEvent;)Z"))
    private boolean compixel$keyUp(Screen screen, KeyEvent event, Operation<Boolean> original) {
        return OverlayEvents.keyUp(screen, event) || original.call(screen, event);
    }

    @WrapOperation(
            method = "charTyped",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/screens/Screen;charTyped(Lnet/minecraft/client/input/CharacterEvent;)Z"))
    private boolean compixel$character(Screen screen, CharacterEvent event, Operation<Boolean> original) {
        return OverlayEvents.character(screen, event) || original.call(screen, event);
    }

    @WrapOperation(
            method = "textEditing",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/KeyboardHandler;submitPreeditEvent(Lnet/minecraft/client/gui/components/events/GuiEventListener;Lnet/minecraft/client/input/PreeditEvent;)V"))
    private void compixel$preedit(GuiEventListener element, PreeditEvent event, Operation<Void> original) {
        if (element instanceof Screen screen && OverlayEvents.preedit(screen, event)) return;
        original.call(element, event);
    }
}
