package com.wintercogs.beyonddimensions.api.ui.page

import net.minecraft.resources.Identifier
import net.minecraft.world.inventory.AbstractContainerMenu

/**
 * Pages injected into BD screens by addons. Register each by menu class; it appears on screens for that menu and its subclasses.
 * Tabs follow the built-in screen tabs and precede the settings tab. Register during client initialization.
 * ```
 * BdPages.register<NetFurnaceMenu>(
 *     Identifier.fromNamespaceAndPath("example", "fuel_stats"),
 *     FuelStatsPage,
 *     BdPages.after(Identifier.fromNamespaceAndPath("example", "overview")),
 * )
 * ```
 */
object BdPages {
    /** Built-in main page of the screen */
    const val MAIN = "main"

    /** Built-in settings page; screens without settings do not have this page */
    const val SETTINGS = "settings"

    sealed interface Placement

    private data object First : Placement

    private data object Last : Placement

    private data class Before(val id: Identifier) : Placement

    private data class After(val id: Identifier) : Placement

    /** Place before all registered injected pages */
    fun first(): Placement = First

    /** Place after all registered injected pages */
    fun last(): Placement = Last

    /** Place immediately before [id] */
    fun before(id: Identifier): Placement = Before(id)

    /** Place immediately after [id] */
    fun after(id: Identifier): Placement = After(id)

    internal class Entry(val id: Identifier, val menuClass: Class<*>, val page: BdPage<*>)

    @Volatile
    private var entries = emptyList<Entry>()

    @JvmStatic
    @JvmOverloads
    @Synchronized
    fun <M : AbstractContainerMenu> register(
        id: Identifier,
        menuClass: Class<M>,
        page: BdPage<M>,
        placement: Placement = last(),
    ) {
        check(entries.none { it.id == id }) { "BD page $id is already registered. Registered, in order: ${ids()}" }
        val next = entries.toMutableList()
        val entry = Entry(id, menuClass, page)
        when (placement) {
            First -> next.add(0, entry)
            Last -> next.add(entry)
            is Before -> next.add(anchor(next, id, placement.id, "before"), entry)
            is After -> next.add(anchor(next, id, placement.id, "after") + 1, entry)
        }
        entries = next.toList()
    }

    inline fun <reified M : AbstractContainerMenu> register(
        id: Identifier,
        page: BdPage<M>,
        placement: Placement = last(),
    ) = register(id, M::class.java, page, placement)

    /** Registered pages in order */
    fun ids(): List<Identifier> = entries.map { it.id }

    /** Pages shown on the [menu] screen, in order */
    internal fun pagesFor(menu: AbstractContainerMenu): List<Entry> = entries.filter { it.menuClass.isInstance(menu) }

    private fun anchor(list: List<Entry>, id: Identifier, anchor: Identifier, relation: String): Int {
        val index = list.indexOfFirst { it.id == anchor }
        check(index >= 0) {
            "Cannot register BD page $id $relation $anchor: no page $anchor is registered. " +
                    "Registered, in order: ${list.map { it.id }}"
        }
        return index
    }
}
