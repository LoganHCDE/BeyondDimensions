package com.wintercogs.beyonddimensions.client.ui.component

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wintercogs.beyonddimensions.client.ui.base.BdSlotAdapter
import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu
import com.wintercogs.beyonddimensions.common.menu.widget.slot.AbstractStackTypedSlot
import dev.compixel.forge.item.ItemIcon
import dev.compixel.forge.item.MinecraftItemIcon
import dev.compixel.forge.slots.ComposeMenuSlots
import dev.compixel.forge.slots.MenuSlotState
import dev.compixel.ui.ore.inventory.OreSlot
import dev.compixel.ui.ore.inventory.OreSlotAmountSize
import dev.compixel.ui.ore.inventory.OreSlotGroup

const val SLOT_PITCH = 18

/** Duration of the fade between empty slot underlay images, matching the vanilla smithing table */
private const val UNDERLAY_FADE_MILLIS = 200

/**
 * A native slot using Ore UI's [OreSlot] (flat drawing, cross-session count text caching, flag slot background, and hover highlight).
 * Virtual resource slots use [OreSlotAmountSize.Compact] for compact large values by default; inventory and workstation slots use [OreSlotAmountSize.Normal].
 * Slots respond to clicks only on the current page ([LocalBdPageVisibility]). During fade-out the last frame remains but no hit area is registered.
 */
@Composable
fun BdSlot(
    slots: ComposeMenuSlots<*>,
    id: Int,
    modifier: Modifier = Modifier,
    underlay: ItemIcon? = null,
    amountSize: OreSlotAmountSize? = null,
) {
    val resolvedAmountSize =
        amountSize
            ?: if ((slots.adapter as? BdSlotAdapter<*>)?.isResource(id) == true) OreSlotAmountSize.Compact
            else OreSlotAmountSize.Normal
    val page = LocalBdPageVisibility.current
    val last = remember(id) { arrayOfNulls<MenuSlotState>(1) }
    if (!page.current) {
        Box(modifier.size(SLOT_PITCH.dp)) {
            if (page.visible) last[0]?.let { FrozenSlotLook(it.copy(hovered = false), underlay, resolvedAmountSize) }
        }
        return
    }
    if (underlay == null) {
        slots.Slot(
            slotId = id,
            modifier = modifier.size(SLOT_PITCH.dp),
            amountSize = resolvedAmountSize,
            overlay = { state -> last[0] = state },
        )
    } else {
        slots.Slot(id, modifier.size(SLOT_PITCH.dp)) { slot ->
            last[0] = slot
            FrozenSlotLook(slot, underlay, resolvedAmountSize)
        }
    }
}

@Composable
private fun FrozenSlotLook(
    slot: MenuSlotState,
    underlay: ItemIcon?,
    amountSize: OreSlotAmountSize,
) {
    OreSlot(
        modifier = Modifier.size(SLOT_PITCH.dp),
        marked = slot.marked,
        highlighted = slot.hovered,
        amount = slot.amount,
        amountSize = amountSize,
    ) {
        val icon = slot.icon
        if (icon != null) {
            MinecraftItemIcon(icon, Modifier.fillMaxSize())
        } else if (underlay != null) {
            Crossfade(
                underlay,
                animationSpec = tween(UNDERLAY_FADE_MILLIS),
                label = "slot underlay",
            ) {
                MinecraftItemIcon(it, Modifier.fillMaxSize())
            }
        }
    }
}

/** Slots arranged in columns. When [grouped] is true, wrap them in [OreSlotGroup] for a shared outer highlight and 2dp inner grid lines. */
@Composable
fun BdSlotGrid(
    slots: ComposeMenuSlots<*>,
    ids: List<Int>,
    columns: Int,
    modifier: Modifier = Modifier,
    grouped: Boolean = true,
) {
    val rows = remember(ids, columns) { ids.chunked(columns) }
    val grid: @Composable () -> Unit = {
        Column {
            for (row in rows) {
                Row {
                    for (id in row) BdSlot(slots, id)
                }
            }
        }
    }
    if (grouped) OreSlotGroup(modifier) { grid() } else Box(modifier) { grid() }
}

/** Player inventory: three main inventory rows and one hotbar row in separate groups, with a 3dp gap */
@Composable
fun BdPlayerInventory(slots: ComposeMenuSlots<*>, playerSlots: List<Int>, modifier: Modifier = Modifier) {
    val main = remember(playerSlots) { playerSlots.take(27) }
    val hotbar = remember(playerSlots) { playerSlots.drop(27) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        BdSlotGrid(slots, main, 9)
        BdSlotGrid(slots, hotbar, 9)
    }
}

/** Group of slots with a subheading */
@Composable
fun BdSlotSection(
    title: String,
    ids: List<Int>,
    slots: ComposeMenuSlots<*>,
    columns: Int = 9,
    hint: String? = null,
) {
    BdSectionLabel(title, hint = hint)
    Spacer(Modifier.height(3.dp))
    BdSlotGrid(slots, ids, columns)
}

/** Player inventory with a subheading */
@Composable
fun BdInventorySection(title: String, playerSlots: List<Int>, slots: ComposeMenuSlots<*>) {
    BdSectionLabel(title)
    Spacer(Modifier.height(3.dp))
    BdPlayerInventory(slots, playerSlots)
}

/** Player inventory slots: first 27 are the main inventory, last 9 are the hotbar */
fun BDBaseMenu.playerSlotIds(): List<Int> = (inventoryStartIndex until inventoryEndIndex).toList()

/** Flag slots: virtual slots representing only resource types */
fun BDBaseMenu.flagSlotIds(): List<Int> = slots.filter { it is AbstractStackTypedSlot && it.isFake }.map { it.index }

/** Slots holding virtual resources */
fun BDBaseMenu.resourceSlotIds(): List<Int> =
    slots.filter { it is AbstractStackTypedSlot && !it.isFake }.map { it.index }
