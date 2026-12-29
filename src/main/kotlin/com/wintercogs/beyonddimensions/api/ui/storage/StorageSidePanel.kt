package com.wintercogs.beyonddimensions.api.ui.storage

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import com.wintercogs.beyonddimensions.common.menu.DimensionsNetMenu
import dev.compixel.forge.slots.ComposeMenuSlots
import dev.compixel.forge.sync.MenuAction
import dev.compixel.host.GameThread
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.player.LocalPlayer
import net.minecraft.resources.Identifier

/**
 * A side panel in the expandable area on the right of the storage screen, registered with [StorageSidePanels.register].
 * Addons decide how to open and close it, using [StorageSidePanels.open], [StorageSidePanels.close] or
 * [StorageSidePanels.toggle] as needed. At most one panel is open at once; opening expands the window right and reduces storage grid columns.
 *
 * The side panel runs on the game thread with the storage screen. Read changing game data in [Content] using `gameState { ... }`
 * (return immutable values, not game objects such as menus or item stacks). Submit operations that change game state
 * or send server requests through [StorageSidePanelScope.gameThread]. Content is in a host-provided vertical scroll container and can use BD UI components.
 */
interface StorageSidePanel {
    /** Whether this storage screen mounts this panel. Checked once when the screen opens. */
    fun appliesTo(context: StorageSidePanelContext): Boolean = true

    /**
     * Width of the panel content in dp, excluding the separator and spacing on the left. Read once when the screen opens.
     * Values outside [StorageSidePanels.MIN_WIDTH]..[StorageSidePanels.MAX_WIDTH] are clamped to that range.
     */
    fun width(context: StorageSidePanelContext): Int = StorageSidePanels.DEFAULT_WIDTH

    /** Called when the panel opens (on the game thread). */
    fun onOpen(context: StorageSidePanelContext) {}

    /** Called when the panel closes, another panel is selected, or the storage screen closes (on the game thread). */
    fun onClose(context: StorageSidePanelContext) {}

    /** Panel content in a scrollable [ColumnScope]. Read game data with `gameState` and submit actions through [StorageSidePanelScope.gameThread]. */
    @Composable
    fun ColumnScope.Content(context: StorageSidePanelContext, scope: StorageSidePanelScope)
}

/** Context for a side panel to access the storage screen and menu. Each panel has its own context in a screen. */
class StorageSidePanelContext internal constructor(
    /** Panel ID */
    val id: Identifier,
    /** Storage screen menu (client side) */
    val menu: DimensionsNetMenu,
    /** The screen itself */
    val screen: Screen,
    private val close: () -> Unit,
) {
    private val values = HashMap<Any, Any?>()

    val minecraft: Minecraft
        get() = Minecraft.getInstance()

    val player: LocalPlayer
        get() = checkNotNull(minecraft.player)

    /** Close the entire storage screen. */
    fun requestClose() = close()

    /** Value saved by this panel under [key] in this screen, created by [create] on first access and discarded when the screen closes. */
    @Suppress("UNCHECKED_CAST")
    fun <T> remember(key: Any, create: () -> T): T = values.getOrPut(key, create) as T

    /** Send an action registered in [com.wintercogs.beyonddimensions.api.menu.BdMenuActions] or a menu widget to the server. Returns false if not sent. */
    fun <V> request(action: MenuAction<in DimensionsNetMenu, V>, value: V): Boolean {
        val sync = menu.menuSync()
        return sync.hasSnapshot() && sync.request(action, value).queued()
    }
}

/** Host capabilities available to a side panel in [StorageSidePanel.Content] */
interface StorageSidePanelScope {
    /** Whether the panel is open on the main page. Controls should stop responding when false, such as during the closing animation or on the settings page. */
    val shown: Boolean

    /** Screen slots. Use `BdSlot(slots, id)` to draw a menu slot. */
    val slots: ComposeMenuSlots<*>

    /** Host screen game thread task entry point for UI callbacks to submit game state changes or server requests */
    val gameThread: GameThread

    /** Switch to another registered side panel through [gameThread]. Has no effect if it is not mounted on this screen. */
    fun openPanel(id: Identifier)

    /** Close the current side panel through [gameThread]. */
    fun closePanel()

    /** Close the entire storage screen. */
    fun requestClose()
}

/** Internal host interface implemented by the storage screen for [StorageSidePanels] to control the open side panel */
internal interface StorageSidePanelOwner {
    fun openSidePanel(id: Identifier): Boolean

    fun closeSidePanel()

    fun currentSidePanel(): Identifier?
}
