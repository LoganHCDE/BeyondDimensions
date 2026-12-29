package com.wintercogs.beyonddimensions.client.ui.base

import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu
import dev.compixel.forge.ComposeInventoryScreen
import dev.compixel.forge.ComposeMenuScreen
import dev.compixel.forge.item.NativeItemOptions
import dev.compixel.forge.slots.ComposeMenuSlots
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.locale.Language
import net.minecraft.network.chat.Component
import net.minecraft.world.inventory.AbstractContainerMenu

/** Get translated UI text. */
fun tr(key: String, vararg args: Any): String = Component.translatable(key, *args).string

/** Rebuild translated labels and item descriptions on the game thread after a resource reload. */
internal class Localized<T>(private val create: () -> T) {
    private var language = Language.getInstance()
    private var value = create()

    fun current(): T {
        val current = Language.getInstance()
        if (language !== current) {
            value = create()
            language = current
        }
        return value
    }
}

// Draw all icons on a screen in one frame.
private const val ICONS_PER_FRAME = 512

/** Reduce integer scale when the window lacks vertical space, preserving pixel alignment and preventing the inventory at the bottom from being squashed. */
internal fun fitVerticalScale(framebufferHeight: Int, guiScale: Int, minFitHeightDp: Int): Float {
    val maxScale = guiScale.coerceAtLeast(1)
    val needed = minFitHeightDp + 6
    for (scale in maxScale downTo 1) {
        if (framebufferHeight / scale >= needed) {
            return if (scale == maxScale) 1f else scale.toFloat() / maxScale
        }
    }
    return 1f / maxScale
}

// Printable key codes are their output characters. Backspace and Enter are control characters; arrow and function key codes exceed all characters.
private val KeyEvent.isPrintable
    get() = keycode() in 0x20..Character.MAX_CODE_POINT && keycode() != 0x7F

/** BD menu screen with vanilla slots. Uses [BdSlotAdapter] to show virtual resources. JEI and EMI integrations identify BD screens by this class. */
abstract class BdInventoryScreen<M : BDBaseMenu> private constructor(menu: M, title: Component, private val narration: BdNarration) :
    ComposeInventoryScreen<M>(
        menu,
        title,
        ComposeMenuSlots(menu, BdSlotAdapter(menu)),
        NativeItemOptions(cacheCapacity = 512, preparationsPerFrame = ICONS_PER_FRAME),
        design = narration,
    ) {
    constructor(menu: M, title: Component) : this(menu, title, BdNarration())

    override fun updateNarratedWidget(output: NarrationElementOutput) {
        if (focusedSlotWidget != null || !narration.describe(output)) super.updateNarratedWidget(output)
    }

    /** Minimum height in dp for normal layout. Integer scale is reduced if height is insufficient. */
    protected open val minFitHeightDp: Int = 228

    @Suppress("UNCHECKED_CAST")
    protected val adapter = inventory.adapter as BdSlotAdapter<M>

    /** Pages injected into this screen by addons */
    protected val pages = BdPageHost(container, this, inventory, gameThread, ::requestClose)

    override fun guiUnitsPerDp(framebufferWidth: Int, framebufferHeight: Int, guiScale: Int): Float =
        fitVerticalScale(framebufferHeight, guiScale, minFitHeightDp)

    override fun inventoryTick() {
        adapter.tick()
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        val editing = hasTextInputFocus
        val handled = super.keyPressed(event)
        // Consume printable keys while editing text so recipe viewers do not treat R, U, and similar keys as shortcuts.
        return handled || (editing && event.isPrintable)
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean =
        adapter.release { super.mouseReleased(event) }

    override fun keyReleased(event: KeyEvent): Boolean =
        adapter.release { super.keyReleased(event) }

    override fun menuClosed() {
        adapter.close()
    }
}

/** BD menu screen without slots */
abstract class BdMenuScreen<M : AbstractContainerMenu> private constructor(menu: M, title: Component, private val narration: BdNarration) :
    ComposeMenuScreen<M>(
        menu,
        title,
        nativeItemOptions = NativeItemOptions(cacheCapacity = 256, preparationsPerFrame = ICONS_PER_FRAME),
        design = narration,
    ) {
    constructor(menu: M, title: Component) : this(menu, title, BdNarration())

    override fun updateNarratedWidget(output: NarrationElementOutput) {
        if (!narration.describe(output)) super.updateNarratedWidget(output)
    }

    /** Minimum height in dp for normal layout. Integer scale is reduced if height is insufficient. */
    protected open val minFitHeightDp: Int = 228

    /** Pages injected into this screen by addons */
    protected val pages = BdPageHost(container, this, null, gameThread, ::requestClose)

    override fun guiUnitsPerDp(framebufferWidth: Int, framebufferHeight: Int, guiScale: Int): Float =
        fitVerticalScale(framebufferHeight, guiScale, minFitHeightDp)
}
