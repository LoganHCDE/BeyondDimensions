package com.wintercogs.beyonddimensions.api.ui.storage

import com.wintercogs.beyonddimensions.api.menu.workbench.StorageWorkbenchTypes
import net.minecraft.resources.Identifier

/**
 * Workstation UIs in the storage screen work area, matched by the IDs registered on the menu side in
 * [StorageWorkbenchTypes]. The menu side decides availability and slots; this side decides how to draw them.
 * The dropdown lists available workstations in menu registration order. Register in the client mod constructor or initialization event:
 * ```
 * StorageWorkbenches.register(Identifier.fromNamespaceAndPath("example", "loom"), LoomWorkbench)
 * ```
 */
object StorageWorkbenches {
    /** Maximum workstation content width, equal to the content area of 9 columns of storage slots */
    const val MAX_WIDTH = 173

    /** Maximum workstation content height, slightly taller than 4 rows of slots */
    const val MAX_HEIGHT = 76

    @JvmField
    val CRAFTING: Identifier = StorageWorkbenchTypes.CRAFTING

    @JvmField
    val ANVIL: Identifier = StorageWorkbenchTypes.ANVIL

    @JvmField
    val SMITHING: Identifier = StorageWorkbenchTypes.SMITHING

    @JvmField
    val STONECUTTER: Identifier = StorageWorkbenchTypes.STONECUTTER

    @Volatile
    private var entries = emptyMap<Identifier, StorageWorkbench>()

    /** Register the UI for workstation [id]. */
    @JvmStatic
    @Synchronized
    fun register(id: Identifier, workbench: StorageWorkbench) {
        check(id !in entries) { "Storage workbench UI $id is already registered" }
        entries = entries + (id to workbench)
    }

    /** UI for workstation [id], or null if unregistered */
    @JvmStatic
    fun get(id: Identifier): StorageWorkbench? = entries[id]
}
