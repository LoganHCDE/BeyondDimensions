package dev.compixel.forge

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.PreeditEvent
import dev.compixel.forge.input.toMouseButton
import dev.compixel.host.internal.overlays
import net.minecraft.client.gui.screens.Screen

/** A recipe viewer can act before Screen receives input. Claim only events owned by a Compose overlay. */
object OverlayEvents {
    private val Screen.composeLayer: ComposeLayer?
        get() =
            when (this) {
                is ComposeScreen -> layer
                is ComposeInventoryScreen<*> -> layer
                else -> null
            }

    @JvmStatic
    fun press(screen: Screen, event: MouseButtonEvent): Boolean {
        val input = screen.composeLayer?.overlays ?: return false
        return input.press(event.x(), event.y(), event.button().toMouseButton())
    }

    @JvmStatic
    fun release(screen: Screen, event: MouseButtonEvent): Boolean {
        val input = screen.composeLayer?.overlays ?: return false
        return input.release(event.x(), event.y(), event.button().toMouseButton())
    }

    @JvmStatic
    fun drag(screen: Screen, event: MouseButtonEvent): Boolean {
        val input = screen.composeLayer?.overlays ?: return false
        return input.drag(event.x(), event.y())
    }

    @JvmStatic
    fun scroll(screen: Screen, x: Double, y: Double, deltaX: Double, deltaY: Double): Boolean {
        val input = screen.composeLayer?.overlays ?: return false
        return input.scroll(x, y, deltaX, deltaY)
    }

    /** Before every other handler of the key: a focused text field of a Compose inventory screen takes it first. */
    @JvmStatic
    fun keyDown(screen: Screen, event: KeyEvent): Boolean {
        val layer = screen.composeLayer ?: return false
        if (event.isEscape()) {
            // Keep the screen's native Escape fallback when the overlay declines Back.
            if (layer.ownsOverlayEscape || layer.overlays.keyboard) {
                screen.keyPressed(event)
                return true
            }
        } else if (layer.overlays.key(event.key(), true) { layer.keyPressed(event) }) return true
        return screen is ComposeInventoryScreen<*> && screen.hasTextInputFocus && screen.keyPressed(event)
    }

    @JvmStatic
    fun keyUp(screen: Screen, event: KeyEvent): Boolean {
        val layer = screen.composeLayer ?: return false
        return if (event.isEscape()) layer.releaseOverlayEscape()
        else layer.overlays.key(event.key(), false) { layer.keyReleased(event) }
    }

    @JvmStatic
    fun character(screen: Screen, event: CharacterEvent): Boolean {
        val layer = screen.composeLayer ?: return false
        return layer.overlays.text { layer.charTyped(event) }
    }

    @JvmStatic
    fun preedit(screen: Screen, event: PreeditEvent?): Boolean {
        val layer = screen.composeLayer ?: return false
        return layer.overlays.text { layer.preedit(event) }
    }

    private class Drawing(val screen: Screen, val graphics: GuiGraphicsExtractor)

    // Offscreen native images draw tooltips with their own graphics object.
    private var drawing: Drawing? = null

    fun begin(screen: Screen, graphics: GuiGraphicsExtractor) {
        drawing = if (screen.composeLayer != null) Drawing(screen, graphics) else null
    }

    fun end() {
        drawing = null
    }

    /** Whether an overlay under the pointer covers a tooltip that [graphics] is about to draw. */
    @JvmStatic
    fun coversTooltip(graphics: GuiGraphicsExtractor): Boolean {
        val frame = drawing ?: return false
        if (graphics !== frame.graphics) return false
        val input = frame.screen.composeLayer?.overlays ?: return false
        return input.covers(graphics.mouseX().toDouble(), graphics.mouseY().toDouble())
    }
}
