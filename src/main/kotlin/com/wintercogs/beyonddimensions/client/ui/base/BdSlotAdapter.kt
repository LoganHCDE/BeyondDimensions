package com.wintercogs.beyonddimensions.client.ui.base

import com.mojang.blaze3d.platform.InputConstants
import com.wintercogs.beyonddimensions.api.menu.interaction.SlotClick
import com.wintercogs.beyonddimensions.api.menu.widget.BatchCraftWidget
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey
import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu
import com.wintercogs.beyonddimensions.common.menu.widget.slot.AbstractStackTypedSlot
import com.wintercogs.beyonddimensions.common.menu.widget.slot.DisorderedStackTypedSlot
import com.wintercogs.beyonddimensions.config.ClientConfigRuntime
import dev.compixel.forge.item.ItemIcon
import dev.compixel.forge.slots.MenuSlotVisual
import dev.compixel.forge.slots.VanillaMenuSlotAdapter
import net.minecraft.util.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.locale.Language
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.inventory.Slot
import java.util.BitSet

/**
 * Slot adapter for BD menus: displays virtual resources in native container screens and converts slot operations into menu commands.
 * All methods except [isResource] are called on the game thread.
 */
class BdSlotAdapter<M : BDBaseMenu>(private val menu: M) : VanillaMenuSlotAdapter(menu), AutoCloseable {
    // Slots do not change after menu creation and can be read on any thread.
    private val resourceSlots: Set<Int> =
        menu.slots.filter { it is AbstractStackTypedSlot }.mapTo(HashSet()) { it.index }
    private var language = Language.getInstance()
    private val staleIcons = BitSet()
    private val resourceValues = HashMap<Int, KeyAmount>()

    /**
     * The same resource uses the same icon handle in every slot, so rendered images can be reused after scrolling or sorting.
     * Discard the least recently used handle when the limit is exceeded.
     */
    private val icons =
        object : LinkedHashMap<IStackKey<*>, ItemIcon>(256, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<IStackKey<*>, ItemIcon>) =
                size > ICON_HANDLES
        }

    /** Called when a resource in a storage slot is right-clicked with an empty hand. True means the screen opened its own menu and no right-click is sent. */
    var resourceMenu: ((slotId: Int) -> Boolean)? = null

    // Last click sent to the server, used to detect double-clicks.
    private var lastSlot = -1
    private var lastButton = -1
    private var lastTime = 0L
    private var lastStack: KeyAmount? = null

    fun tick() {
        if (language !== Language.getInstance()) {
            language = Language.getInstance()
            icons.clear()
            resourceValues.clear()
            // Vanilla slots reuse the previous icon, including its translated name.
            staleIcons.set(0, menu.slots.size)
        }
        menu.commands().flushPreference()
    }

    /** Whether this slot displays a virtual resource */
    fun isResource(slotId: Int) = slotId in resourceSlots

    override fun visual(slot: Slot, previous: MenuSlotVisual?): MenuSlotVisual {
        if (slot !is AbstractStackTypedSlot) {
            if (!staleIcons[slot.index]) return super.visual(slot, previous)
            staleIcons.clear(slot.index)
            return super.visual(slot, null)
        }
        val resource = slot.stack
        val key = resource.key()
        // Flag slots represent only the resource type. Holding Shift prevents storage slots from reordering, leaving emptied resources in place shown as 0.
        val shown = !key.isEmpty && (slot.isFake || slot is DisorderedStackTypedSlot || resource.amount() > 0)

        if (previous != null && resourceValues[slot.index] == resource) return previous
        resourceValues[slot.index] = resource
        if (!shown) return MenuSlotVisual(icon = emptyIcon(slot), marked = slot.isFake)
        val label = if (slot.isFake) "" else key.render.getCountText(resource.amount())
        return MenuSlotVisual(iconOf(key), amount = label, marked = slot.isFake)
    }

    private fun iconOf(key: IStackKey<*>): ItemIcon = icons.getOrPut(key) { resourceIcon(key) }

    /** Virtual resources do not participate in vanilla drag distribution. */
    override fun canDragTo(slot: Slot) = slot !is AbstractStackTypedSlot

    override fun tooltip(graphics: GuiGraphicsExtractor, slot: Slot, x: Int, y: Int) {
        if (slot !is AbstractStackTypedSlot) return super.tooltip(graphics, slot, x, y)
        val resource = slot.stack
        if (!resource.isEmpty || slot is DisorderedStackTypedSlot && !resource.key().isEmpty) {
            resource.key().render.renderTooltip(
                graphics,
                Minecraft.getInstance().font,
                resource.key(),
                if (slot.isFake) -1L else resource.amount(),
                x,
                y
            )
        }
    }

    private var sentShiftDouble = false
    private var releasing = false
    private var releaseSlot: Slot? = null
    private var releaseBatch = false

    // With a carried item vanilla sends the entire Shift double-click loop on release.
    // Wait until the loop ends to distinguish it from one ordinary Shift-click.
    internal fun release(action: () -> Boolean): Boolean {
        releasing = true
        return try {
            val handled = action()
            releaseSlot?.let { clickVanilla(it.index, it, 0, ContainerInput.QUICK_MOVE, releaseBatch) }
            handled
        } finally {
            releaseSlot = null
            releaseBatch = false
            releasing = false
            sentShiftDouble = false
        }
    }

    override fun execute(slotId: Int, button: Int, type: ContainerInput) {
        val slot = menu.slots.getOrNull(slotId)
        if (releasing && type == ContainerInput.QUICK_MOVE) {
            if (sentShiftDouble) return
            if (button == 0 && slot != null && slotId in menu.inventoryStartIndex until menu.inventoryEndIndex) {
                if (releaseSlot == null) releaseSlot = slot else releaseBatch = true
                return
            }
        }
        when {
            slot is AbstractStackTypedSlot -> clickResource(slotId, slot, button, type)
            slot != null && (type == ContainerInput.QUICK_MOVE || isSpaceClick(slotId, button, type)) ->
                clickVanilla(slotId, slot, button, type)
            // Other vanilla gestures (drag, swap, drop, collect) still run natively, but must follow submitted menu actions.
            !menu.menuSync().isSendingAction() -> super.execute(slotId, button, type)
        }
    }

    private fun clickResource(slotId: Int, slot: AbstractStackTypedSlot, button: Int, type: ContainerInput) {
        val emptyHand = menu.carried.isEmpty
        if (type == ContainerInput.PICKUP && button == 1 && slot is DisorderedStackTypedSlot && emptyHand &&
            !slot.stack.isEmpty && resourceMenu?.invoke(slotId) == true
        ) return
        when (type) {
            ContainerInput.PICKUP, ContainerInput.CLONE, ContainerInput.QUICK_MOVE -> {
                val sentButton = if (type == ContainerInput.CLONE) 2 else button
                val current = slot.vanillaActualStack
                val first = firstOfDoubleClick(slotId, sentButton, current)
                // The second click on an ordered slot includes the resource from the first click: the slot may now be empty.
                val ordered = !slot.isFake && slot !is DisorderedStackTypedSlot
                menu.commands().click(
                    slotId,
                    if (first != null && ordered) first else current,
                    sentButton,
                    heldModifiers(type == ContainerInput.QUICK_MOVE, first != null),
                )
            }

            ContainerInput.THROW -> dropResource(slotId, slot, button)
            // Virtual resources do not participate in vanilla dragging, swapping, or collecting.
            else -> {}
        }
    }

    private fun dropResource(slotId: Int, slot: AbstractStackTypedSlot, button: Int) {
        if (slot !is DisorderedStackTypedSlot || slot.isFake || !ClientConfigRuntime.storageDropKey ||
            !menu.carried.isEmpty || button !in 0..1
        ) return
        val stack = slot.stack
        val key = stack.key() as? ItemStackKey ?: return
        if (stack.isEmpty) return
        val amount = if (button == 1) minOf(stack.amount(), key.vanillaMaxStackSize) else 1L
        val modifiers = SlotClick.DROP or if (button == 1) SlotClick.CTRL else 0
        menu.commands().click(slotId, KeyAmount(key, amount), SlotClick.NO_BUTTON, modifiers)
    }

    /**
     * Space and left-click transfers a batch from the inventory or hotbar, crafts repeatedly from a workstation output that supports it,
     * or clears ingredients from its ingredient slot. Server-side BD commands handle these actions instead of vanilla pickup.
     */
    private fun isSpaceClick(slotId: Int, button: Int, type: ContainerInput) =
        type == ContainerInput.PICKUP && button == 0 && spaceHeld() &&
                (slotId >= menu.inventoryStartIndex && slotId < menu.inventoryEndIndex || isCraftSlot(slotId))

    private fun isCraftSlot(slotId: Int) = menu.widgets().any { widget ->
        widget is BatchCraftWidget && (widget.isResultSlot(slotId) || widget.inputSlots().any { it.index == slotId })
    }

    /** Shift-click and Space plus left-click on ordinary slots use server-side BD commands without an additional vanilla click. */
    private fun clickVanilla(slotId: Int, slot: Slot, button: Int, type: ContainerInput, batch: Boolean = false) {
        val stack = slot.item.copy()
        val current = KeyAmount(ItemStackKey(stack), stack.count.toLong())
        // The second double-click includes the item from the first click: the first click usually emptied the slot.
        val first = if (batch) current.also { lastStack = null } else firstOfDoubleClick(slotId, button, current)
        sentShiftDouble = type == ContainerInput.QUICK_MOVE && button == 0 && first != null &&
                slotId in menu.inventoryStartIndex until menu.inventoryEndIndex
        menu.commands()
            .click(slotId, first ?: current, button, heldModifiers(type == ContainerInput.QUICK_MOVE, first != null))
    }

    /**
     * Detect double-clicks using vanilla criteria: the same slot and button, with less than 250 milliseconds between presses.
     * Return the resource from the first click on the second click, or null otherwise.
     */
    private fun firstOfDoubleClick(slotId: Int, button: Int, clicked: KeyAmount): KeyAmount? {
        val now = Util.getMillis()
        val first = lastStack
        if (first != null && slotId == lastSlot && button == lastButton && now - lastTime < DOUBLE_CLICK_MILLIS) {
            lastStack = null
            return first
        }
        lastSlot = slotId
        lastButton = button
        lastTime = now
        lastStack = clicked
        return null
    }

    /** Modifiers and flags sent to the server with a click */
    private fun heldModifiers(quickMove: Boolean, doubleClick: Boolean): Int {
        var held = if (quickMove) SlotClick.SHIFT else 0
        if (Minecraft.getInstance().hasControlDown()) held = held or SlotClick.CTRL
        if (Minecraft.getInstance().hasAltDown()) held = held or SlotClick.ALT
        if (spaceHeld()) held = held or SlotClick.SPACE
        if (doubleClick) held = held or SlotClick.DOUBLE
        return held
    }

    private fun spaceHeld() = InputConstants.isKeyDown(InputConstants.KEY_SPACE)

    override fun close() {
        icons.clear()
        resourceValues.clear()
    }

    private companion object {
        const val DOUBLE_CLICK_MILLIS = 250L

        // Matches the CompixelUI icon cache limit.
        const val ICON_HANDLES = 1024
    }
}

/** Resource icon. Call on the game thread. */
fun resourceIcon(key: IStackKey<*>): ItemIcon =
    if (key is ItemStackKey) ItemIcon.snapshot(key.copyStack().copyWithCount(1))
    else ItemIcon.drawn(key.toString(), { graphics -> key.render.render(graphics, key, 0, 0) })
