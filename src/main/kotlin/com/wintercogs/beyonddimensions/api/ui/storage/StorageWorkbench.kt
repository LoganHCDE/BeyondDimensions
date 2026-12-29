package com.wintercogs.beyonddimensions.api.ui.storage

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wintercogs.beyonddimensions.client.ui.base.tr
import com.wintercogs.beyonddimensions.common.menu.DimensionsNetMenu
import dev.compixel.forge.slots.ComposeMenuSlots
import dev.compixel.forge.sync.MenuAction
import dev.compixel.host.GameThread
import dev.compixel.ui.ore.button.OreButtonStyle
import dev.compixel.ui.ore.button.OreIconButton
import dev.compixel.ui.ore.display.OreGlyph
import dev.compixel.ui.ore.display.OreIcon
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.player.LocalPlayer
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier

/**
 * Workstation content size in dp, excluding the dropdown row at the top of the work area.
 * Width and height beyond [StorageWorkbenches.MAX_WIDTH] and [StorageWorkbenches.MAX_HEIGHT] are clipped.
 */
data class StorageWorkbenchSize(val width: Int, val height: Int)

/**
 * UI for a workstation in the storage screen work area, registered with [StorageWorkbenches.register]. The work area shows one workstation at a time,
 * selected by the player in the dropdown at the top left. A workstation is centered when the work area is larger.
 * The dropdown lists only workstations available to the player when opened, as determined on the server by
 * [com.wintercogs.beyonddimensions.api.menu.workbench.StorageWorkbenchType] on the menu side.
 *
 * The workstation runs on the game thread with the storage screen. Read changing game data in [Actions] and [Content] using `gameState { ... }`
 * (return immutable values, not game objects such as menus or item stacks). Submit operations that change game state or send server requests
 * through [StorageWorkbenchScope.gameThread].
 * Workstation slots come from widgets on the menu side, and the screen draws them with `BdSlot`. When a widget holds player items
 * ([com.wintercogs.beyonddimensions.api.menu.widget.ClearableWidget]), a return direction button appears at the end of the dropdown row.
 * All workstations share this setting.
 */
interface StorageWorkbench {
    /** Name in the dropdown, read once when the screen opens */
    fun title(context: StorageWorkbenchContext): Component

    /** Content size, read once when the screen opens. The work area takes the largest width and height of all workstations and stays the same size when switching. */
    fun size(context: StorageWorkbenchContext): StorageWorkbenchSize

    /** Buttons at the right end of the dropdown row, 14 dp high, such as [WorkbenchClearButtons]. The return direction button is to their right. */
    @Composable
    fun Actions(context: StorageWorkbenchContext, scope: StorageWorkbenchScope) {
    }

    /** Workstation content, composed at [size]. Ore UI and BD UI components can be used directly. */
    @Composable
    fun Content(context: StorageWorkbenchContext, scope: StorageWorkbenchScope)
}

/** Context for a workstation to access the storage screen and menu, one per workstation */
class StorageWorkbenchContext internal constructor(
    /** Workstation ID */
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

    /** Close the screen */
    fun requestClose() = close()

    /** Value saved by this workstation under [key] in this screen, created by [create] on first access and discarded when the screen closes. */
    @Suppress("UNCHECKED_CAST")
    fun <T> remember(key: Any, create: () -> T): T = values.getOrPut(key, create) as T

    /** Send an action registered in [com.wintercogs.beyonddimensions.api.menu.BdMenuActions] or a menu widget to the server. Returns false if not sent. */
    fun <V> request(action: MenuAction<in DimensionsNetMenu, V>, value: V): Boolean {
        val sync = menu.menuSync()
        return sync.hasSnapshot() && sync.request(action, value).queued()
    }

    /**
     * Ask the server to clear this workstation's items into storage ([toStorage]) or the inventory.
     * Its widget must implement [com.wintercogs.beyonddimensions.api.menu.widget.ClearableWidget].
     */
    fun clearItems(toStorage: Boolean) = menu.commands().clearWorkbench(id, toStorage)
}

/** Host capabilities available to a workstation in [StorageWorkbench.Actions] and [StorageWorkbench.Content] */
interface StorageWorkbenchScope {
    /** Screen slots. Use `BdSlot(slots, id)` to draw a menu slot. */
    val slots: ComposeMenuSlots<*>

    /** Host screen game thread task entry point for UI callbacks to submit game state changes or server requests */
    val gameThread: GameThread

    /** Close the screen */
    fun requestClose()
}

/** Tooltip text for [WorkbenchClearButtons] */
class WorkbenchClearText {
    val toStorage = tr("ui.beyonddimensions.storage.workbench.clear_to_storage")
    val toInventory = tr("ui.beyonddimensions.storage.workbench.clear_to_inventory")
}

/**
 * Two buttons for [StorageWorkbench.Actions] that clear workstation items into storage or the inventory.
 * [onClear] receives true to clear into storage, normally calling
 * [StorageWorkbenchContext.clearItems]
 */
@Composable
fun WorkbenchClearButtons(text: WorkbenchClearText, onClear: (toStorage: Boolean) -> Unit) {
    OreIconButton(
        contentDescription = text.toStorage,
        onClick = { onClear(true) },
        modifier = Modifier.size(14.dp),
        style = OreButtonStyle.Ghost,
    ) {
        OreIcon(OreGlyph.Upload, Modifier.size(8.dp))
    }
    Spacer(Modifier.width(2.dp))
    OreIconButton(
        contentDescription = text.toInventory,
        onClick = { onClear(false) },
        modifier = Modifier.size(14.dp),
        style = OreButtonStyle.Ghost,
    ) {
        OreIcon(OreGlyph.Download, Modifier.size(8.dp))
    }
}
