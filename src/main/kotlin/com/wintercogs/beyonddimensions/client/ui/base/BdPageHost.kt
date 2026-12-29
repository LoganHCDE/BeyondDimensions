package com.wintercogs.beyonddimensions.client.ui.base

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.*
import com.wintercogs.beyonddimensions.api.ui.page.*
import com.wintercogs.beyonddimensions.client.ui.component.BdRailTab
import com.wintercogs.beyonddimensions.client.ui.component.BdTabPage
import dev.compixel.forge.slots.ComposeMenuSlots
import dev.compixel.host.GameThread
import net.minecraft.client.gui.screens.Screen
import net.minecraft.world.inventory.AbstractContainerMenu

/** Currently open page: [BdPages.MAIN], [BdPages.SETTINGS], or an injected page ID */
@Stable
class BdPageSelection {
    var current by mutableStateOf(BdPages.MAIN)
        private set

    val main
        get() = current == BdPages.MAIN

    val settings
        get() = current == BdPages.SETTINGS

    fun open(page: String) {
        current = page
    }
}

@Composable
fun rememberPageSelection() = remember { BdPageSelection() }

/**
 * Pages injected into a screen by addons. Use [InjectedTabs] to draw tabs and [InjectedPages] to draw pages.
 */
class BdPageHost<M : AbstractContainerMenu>(
    menu: M,
    screen: Screen,
    private val slots: ComposeMenuSlots<*>?,
    private val gameThread: GameThread,
    private val requestClose: () -> Unit,
) {
    private val context = BdPageContext(menu, screen, requestClose)
    private val mounted: List<Mounted> = BdPages.pagesFor(menu).mapNotNull { mount(it) }

    val isEmpty
        get() = mounted.isEmpty()

    @Suppress("UNCHECKED_CAST")
    private fun mount(entry: BdPages.Entry): Mounted? {
        val page = entry.page as BdPage<M>
        if (!page.appliesTo(context)) return null
        return Mounted(
            entry.id.toString(),
            page,
            page.title(context).string,
            page.size(context),
        )
    }

    @Composable
    internal fun Tabs(selection: BdPageSelection) {
        for (page in mounted) {
            BdRailTab(
                label = page.title,
                selected = selection.current == page.id,
                onClick = { selection.open(page.id) },
            ) {
                page.page.Icon()
            }
        }
    }

    @Composable
    internal fun BoxScope.Pages(selection: BdPageSelection) {
        for (page in mounted) page.Show(this, selection)
    }

    private inner class Mounted(
        val id: String,
        val page: BdPage<M>,
        val title: String,
        val size: BdPageSize,
    ) {
        @Composable
        fun Show(box: BoxScope, selection: BdPageSelection) {
            val shown = selection.current == id
            with(box) {
                BdTabPage(shown, size = size) {
                    val scope = remember(shown, selection) { Scope(shown, selection) }
                    with(page) { Content(context, scope) }
                }
            }
        }

        private inner class Scope(override val shown: Boolean, private val selection: BdPageSelection) : BdPageScope {
            override val slots
                get() = this@BdPageHost.slots

            override val gameThread
                get() = this@BdPageHost.gameThread

            override fun open(page: String) = selection.open(page)

            override fun requestClose() = this@BdPageHost.requestClose()
        }
    }
}

/** Tabs for injected pages, placed after the screen's own tabs */
@Composable
fun InjectedTabs(host: BdPageHost<*>, selection: BdPageSelection) = host.Tabs(selection)

/** Injected pages */
@Composable
fun BoxScope.InjectedPages(host: BdPageHost<*>, selection: BdPageSelection) = with(host) { Pages(selection) }
