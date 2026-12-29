package com.wintercogs.beyonddimensions.api.ui.storage

import com.wintercogs.beyonddimensions.api.ids.BDConstants
import net.minecraft.client.gui.screens.Screen
import net.minecraft.resources.Identifier

/**
 * Registry and controls for side panels in the expandable area on the right of the storage screen.
 *
 * Register in the client mod constructor or initialization event:
 * ```
 * StorageSidePanels.register(Identifier.fromNamespaceAndPath("example", "bookmarks"), BookmarksSidePanel)
 * ```
 * Addons decide how to open and close panels, for example by calling [open] / [toggle] / [close] in a workstation, injected page, or custom button click callback.
 */
object StorageSidePanels {
    /** Minimum width of the side panel content area (dp) */
    const val MIN_WIDTH = 80

    /** Default width of the side panel content area (dp), matching the built-in category editor (7 columns of flag slots) */
    const val DEFAULT_WIDTH = 127

    /** Maximum width of the side panel content area (dp) */
    const val MAX_WIDTH = 220

    /** BD built-in category editor side panel */
    @JvmField
    val CATEGORY_EDITOR: Identifier =
        Identifier.fromNamespaceAndPath(BDConstants.MODID, "category_editor")

    @Volatile
    private var entries = emptyMap<Identifier, StorageSidePanel>()

    /** Register a right-side expandable panel [id] for the storage screen. */
    @JvmStatic
    @Synchronized
    fun register(id: Identifier, panel: StorageSidePanel) {
        check(id !in entries) { "Storage side panel $id is already registered" }
        entries = entries + (id to panel)
    }

    /** Registered side panel [id], or null if unregistered */
    @JvmStatic
    fun get(id: Identifier): StorageSidePanel? = entries[id]

    internal fun all(): List<Pair<Identifier, StorageSidePanel>> = entries.entries.map { it.key to it.value }

    /** Open side panel [id] on storage screen [screen] on the client thread. Returns false if [screen] is not a storage screen or the panel is not mounted. */
    @JvmStatic
    fun open(screen: Screen, id: Identifier): Boolean =
        (screen as? StorageSidePanelOwner)?.openSidePanel(id) ?: false

    /** Close the open side panel on storage screen [screen]. Call on the client thread. */
    @JvmStatic
    fun close(screen: Screen) {
        (screen as? StorageSidePanelOwner)?.closeSidePanel()
    }

    /** Toggle side panel [id] on the client thread. Returns whether the panel is open after toggling. */
    @JvmStatic
    fun toggle(screen: Screen, id: Identifier): Boolean {
        val owner = screen as? StorageSidePanelOwner ?: return false
        if (owner.currentSidePanel() == id) {
            owner.closeSidePanel()
            return false
        }
        return owner.openSidePanel(id)
    }

    /** ID of the open side panel on storage screen [screen], or null if none is open or it is not a storage screen */
    @JvmStatic
    fun current(screen: Screen): Identifier? = (screen as? StorageSidePanelOwner)?.currentSidePanel()
}
