package dev.compixel.forge.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.compixel.forge.OverlayEvents;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Compose overlays take pointer input before the screen and before the listeners of Fabric's screen events. */
@Mixin(value = MouseHandler.class, priority = 1500)
abstract class MouseHandlerMixin {
    @WrapOperation(
            method = "onButton",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/screens/Screen;mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z"))
    private boolean compixel$press(
            Screen screen, MouseButtonEvent event, boolean doubleClick, Operation<Boolean> original) {
        return OverlayEvents.press(screen, event) || original.call(screen, event, doubleClick);
    }

    @WrapOperation(
            method = "onButton",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/screens/Screen;mouseReleased(Lnet/minecraft/client/input/MouseButtonEvent;)Z"))
    private boolean compixel$release(Screen screen, MouseButtonEvent event, Operation<Boolean> original) {
        return OverlayEvents.release(screen, event) || original.call(screen, event);
    }

    @WrapOperation(
            method = "handleAccumulatedMovement",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/screens/Screen;mouseDragged(Lnet/minecraft/client/input/MouseButtonEvent;DD)Z"))
    private boolean compixel$drag(
            Screen screen, MouseButtonEvent event, double dx, double dy, Operation<Boolean> original) {
        return OverlayEvents.drag(screen, event) || original.call(screen, event, dx, dy);
    }

    @WrapOperation(
            method = "onScroll",
            at =
                    @At(
                            value = "INVOKE",
                            target = "Lnet/minecraft/client/gui/screens/Screen;mouseScrolled(DDDD)Z"))
    private boolean compixel$scroll(
            Screen screen, double x, double y, double deltaX, double deltaY, Operation<Boolean> original) {
        return OverlayEvents.scroll(screen, x, y, deltaX, deltaY) || original.call(screen, x, y, deltaX, deltaY);
    }
}
