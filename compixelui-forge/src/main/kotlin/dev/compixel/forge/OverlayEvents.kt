package dev.compixel.forge

import dev.compixel.forge.input.toMouseButton
import dev.compixel.host.internal.overlays
import java.util.function.Consumer
import java.util.function.Predicate
import net.minecraft.client.gui.screens.Screen
import net.minecraftforge.client.event.RenderTooltipEvent
import net.minecraftforge.client.event.ScreenEvent
import net.minecraftforge.eventbus.api.listener.Priority

/** A recipe viewer can act before Screen receives input. Claim only events owned by a Compose overlay. */
internal object OverlayEvents {
    fun register() {
        ScreenEvent.MouseButtonPressed.Pre.BUS.addListener(Priority.HIGHEST, Predicate(::press))
        ScreenEvent.MouseButtonReleased.Pre.BUS.addListener(Priority.HIGHEST, Predicate(::release))
        ScreenEvent.MouseDragged.Pre.BUS.addListener(Priority.HIGHEST, Predicate(::drag))
        ScreenEvent.MouseScrolled.Pre.BUS.addListener(Priority.HIGHEST, Predicate(::scroll))
        ScreenEvent.KeyPressed.Pre.BUS.addListener(Priority.HIGHEST, Predicate(::keyDown))
        ScreenEvent.KeyReleased.Pre.BUS.addListener(Priority.HIGHEST, Predicate(::keyUp))
        ScreenEvent.CharacterTyped.Pre.BUS.addListener(Priority.HIGHEST, Predicate(::character))
        RenderTooltipEvent.Pre.BUS.addListener(Priority.HIGHEST, Predicate(::tooltip))
    }

    private val Screen.composeLayer: ComposeLayer?
        get() =
            when (this) {
                is ComposeScreen -> layer
                is ComposeInventoryScreen<*> -> layer
                else -> null
            }

    // Listeners return whether the event is cancelled. Forge has no preedit event; the screens handle that input.
    private fun press(event: ScreenEvent.MouseButtonPressed.Pre): Boolean {
        val input = event.screen.composeLayer?.overlays ?: return false
        return input.press(event.mouseX, event.mouseY, event.info.button().toMouseButton())
    }

    private fun release(event: ScreenEvent.MouseButtonReleased.Pre): Boolean {
        val input = event.screen.composeLayer?.overlays ?: return false
        return input.release(event.mouseX, event.mouseY, event.button.toMouseButton())
    }

    private fun drag(event: ScreenEvent.MouseDragged.Pre): Boolean {
        val input = event.screen.composeLayer?.overlays ?: return false
        return input.drag(event.mouseX, event.mouseY)
    }

    private fun scroll(event: ScreenEvent.MouseScrolled.Pre): Boolean {
        val input = event.screen.composeLayer?.overlays ?: return false
        return input.scroll(event.mouseX, event.mouseY, event.deltaX, event.deltaY)
    }

    private fun keyDown(event: ScreenEvent.KeyPressed.Pre): Boolean {
        val layer = event.screen.composeLayer ?: return false
        if (event.info.isEscape()) {
            // Keep the screen's native Escape fallback when the overlay declines Back.
            if (!layer.ownsOverlayEscape && !layer.overlays.keyboard) return false
            event.screen.keyPressed(event.info)
            return true
        }
        return layer.overlays.key(event.info.key(), true) { layer.keyPressed(event.info) }
    }

    private fun keyUp(event: ScreenEvent.KeyReleased.Pre): Boolean {
        val layer = event.screen.composeLayer ?: return false
        if (event.info.isEscape()) return layer.releaseOverlayEscape()
        return layer.overlays.key(event.info.key(), false) { layer.keyReleased(event.info) }
    }

    private fun character(event: ScreenEvent.CharacterTyped.Pre): Boolean {
        val layer = event.screen.composeLayer ?: return false
        return layer.overlays.text { layer.charTyped(event.info) }
    }

    // The offscreen native tooltip renderer fires the same hook with its own graphics object.
    private var drawing: ScreenEvent.Render.Pre? = null

    fun begin(event: ScreenEvent.Render.Pre) {
        drawing = event.takeIf { it.screen.composeLayer != null }
    }

    fun end() {
        drawing = null
    }

    private fun tooltip(event: RenderTooltipEvent.Pre): Boolean {
        val frame = drawing ?: return false
        if (event.graphics !== frame.guiGraphics) return false
        val input = frame.screen.composeLayer?.overlays ?: return false
        return input.covers(frame.guiGraphics.mouseX().toDouble(), frame.guiGraphics.mouseY().toDouble())
    }
}
