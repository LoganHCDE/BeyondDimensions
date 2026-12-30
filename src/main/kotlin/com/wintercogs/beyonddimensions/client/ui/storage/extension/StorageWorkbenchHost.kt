package com.wintercogs.beyonddimensions.client.ui.storage.extension

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import com.mojang.logging.LogUtils
import com.wintercogs.beyonddimensions.api.menu.widget.ClearableWidget
import com.wintercogs.beyonddimensions.api.ui.storage.StorageWorkbench
import com.wintercogs.beyonddimensions.api.ui.storage.StorageWorkbenchContext
import com.wintercogs.beyonddimensions.api.ui.storage.StorageWorkbenchScope
import com.wintercogs.beyonddimensions.api.ui.storage.StorageWorkbenches
import com.wintercogs.beyonddimensions.common.menu.DimensionsNetMenu
import dev.compixel.forge.slots.ComposeMenuSlots
import dev.compixel.host.GameThread
import net.minecraft.client.gui.screens.Screen

/** A workstation in the dropdown, in the current language. If [holdsItems], its menu widget holds player items and shows a return direction button. */
@Immutable
data class WorkbenchInfo(val id: String, val title: String, val holdsItems: Boolean)

/**
 * Workstations available on a storage screen in registration order: the server determines availability when opening the menu, and the screen mounts only those available.
 * Workstations share the storage screen's `gameState` and [gameThread]; use [Actions] and [Content] to draw one.
 */
class StorageWorkbenchHost(
    menu: DimensionsNetMenu,
    screen: Screen,
    private val slots: ComposeMenuSlots<*>,
    private val gameThread: GameThread,
    private val requestClose: () -> Unit,
) {
    private val mounted = LinkedHashMap<String, Mounted>()

    private val scope = object : StorageWorkbenchScope {
        override val slots
            get() = this@StorageWorkbenchHost.slots

        override val gameThread
            get() = this@StorageWorkbenchHost.gameThread

        override fun requestClose() = this@StorageWorkbenchHost.requestClose()
    }

    /** Workstations on this screen in dropdown order */
    val info: List<WorkbenchInfo>
        get() = mounted.map { (id, entry) ->
            WorkbenchInfo(id, entry.workbench.title(entry.context).string, entry.holdsItems)
        }

    /** Workstation content width and height: the largest of all workstations, keeping the work area size unchanged when switching. */
    val contentWidth: Int
    val contentHeight: Int

    init {
        var width = 0
        var height = 0
        for (workbenchId in menu.workbenches()) {
            val workbench = StorageWorkbenches.get(workbenchId)
            if (workbench == null) {
                logger.warn("Storage workbench {} has no UI registered on the client; it is left out", workbenchId)
                continue
            }
            // Each workstation has its own context; their remember values are independent.
            val context = StorageWorkbenchContext(workbenchId, menu, screen, requestClose)
            val id = workbenchId.toString()
            val size = workbench.size(context)
            if (size.width > StorageWorkbenches.MAX_WIDTH || size.height > StorageWorkbenches.MAX_HEIGHT)
                logger.warn(
                    "Storage workbench {} is {}x{}, larger than {}x{}; it is clipped", id, size.width, size.height,
                    StorageWorkbenches.MAX_WIDTH, StorageWorkbenches.MAX_HEIGHT,
                )
            width = maxOf(width, size.width.coerceAtMost(StorageWorkbenches.MAX_WIDTH))
            height = maxOf(height, size.height.coerceAtMost(StorageWorkbenches.MAX_HEIGHT))
            mounted[id] = Mounted(
                workbench,
                context,
                menu.workbenchWidget(workbenchId) is ClearableWidget,
            )
        }
        contentWidth = width
        contentHeight = height
    }

    val isEmpty
        get() = mounted.isEmpty()

    /** Workstation to display: the player's selection, or the first if it is not on this screen */
    fun resolve(id: String): String = if (id in mounted) id else mounted.keys.firstOrNull().orEmpty()

    /** Buttons placed at the right end of the dropdown row by workstation [id] */
    @Composable
    fun Actions(id: String) {
        key(id) { mounted[id]?.let { it.workbench.Actions(it.context, scope) } }
    }

    /** Content of workstation [id] */
    @Composable
    fun Content(id: String) {
        key(id) { mounted[id]?.let { it.workbench.Content(it.context, scope) } }
    }

    private class Mounted(val workbench: StorageWorkbench, val context: StorageWorkbenchContext, val holdsItems: Boolean)

    private companion object {
        val logger = LogUtils.getLogger()
    }
}
