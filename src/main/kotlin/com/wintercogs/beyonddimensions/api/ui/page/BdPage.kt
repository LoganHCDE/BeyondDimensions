package com.wintercogs.beyonddimensions.api.ui.page

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import dev.compixel.forge.slots.ComposeMenuSlots
import dev.compixel.forge.sync.MenuAction
import dev.compixel.forge.sync.MenuSync
import dev.compixel.forge.sync.SyncedMenu
import dev.compixel.host.GameThread
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.player.LocalPlayer
import net.minecraft.network.chat.Component
import net.minecraft.world.inventory.AbstractContainerMenu

/**
 * An addon page injected into a BD screen, registered with [BdPages.register].
 *
 * The page and host screen run on the game thread. Read changing game data in [Content] through `gameState { ... }`
 * (return immutable values, not game objects such as menus or item stacks); submit operations that modify game state
 * or send server requests through [BdPageScope.gameThread].
 *
 * @param M menu type of the screen; pages registered for a parent also appear on subclass menu screens
 */
interface BdPage<M : AbstractContainerMenu> {
    /** Icon on the side navigation bar; use `OreIcon(OreGlyph.*)`, `OreIcon(OrePixelArt(...))` or a custom SVG path */
    @Composable
    fun Icon()

    /** Tab hover tooltip; retrieved once when the screen opens */
    fun title(context: BdPageContext<M>): Component

    /** Whether this screen shows the page; checked once when the screen opens */
    fun appliesTo(context: BdPageContext<M>): Boolean = true

    /** Page size, defaulting to the main page size; retrieved once when the screen opens */
    fun size(context: BdPageContext<M>): BdPageSize = BdPageSize.Main

    /** Page content; use Ore UI and BD screen components, read game data through `gameState` and submit operations through [BdPageScope.gameThread] */
    @Composable
    fun ColumnScope.Content(context: BdPageContext<M>, scope: BdPageScope)
}

/** Context for page access to the host screen and menu */
class BdPageContext<out M : AbstractContainerMenu> internal constructor(
    /** Screen menu (client side) */
    val menu: M,
    /** The screen itself */
    val screen: Screen,
    private val close: () -> Unit,
) {
    val minecraft: Minecraft
        get() = Minecraft.getInstance()

    val player: LocalPlayer
        get() = checkNotNull(minecraft.player)

    /** Close the screen */
    fun requestClose() = close()

    /** Send an action registered in [com.wintercogs.beyonddimensions.api.menu.BdMenuActions] to the server; false means it was not sent */
    fun <V> request(action: MenuAction<in M, V>, value: V): Boolean {
        val synced = menu as? SyncedMenu ?: return false
        @Suppress("UNCHECKED_CAST") val sync = synced.menuSync() as MenuSync<M>
        return sync.hasSnapshot() && sync.request(action, value).queued()
    }
}

/** Host capabilities available to injected pages in [BdPage.Content] */
interface BdPageScope {
    /** Whether this page is visible; controls should stop responding when false */
    val shown: Boolean

    /**
     * Screen slots, or null for a screen without slots. Draw menu slots with `BdSlot(slots, id)`;
     * id is the index into the menu `slots` list.
     */
    val slots: ComposeMenuSlots<*>?

    /** Host screen game thread task entry point for UI callbacks to submit game state changes or server requests */
    val gameThread: GameThread

    /** Switch to another page: [BdPages.MAIN], [BdPages.SETTINGS] or an injected page id */
    fun open(page: String)

    /** Close the screen */
    fun requestClose()
}
