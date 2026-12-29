package com.wintercogs.beyonddimensions.client.ui.storage

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wintercogs.beyonddimensions.client.ui.base.BdInventoryScreen
import com.wintercogs.beyonddimensions.client.ui.base.Localized
import com.wintercogs.beyonddimensions.client.ui.base.tr
import com.wintercogs.beyonddimensions.client.ui.component.*
import com.wintercogs.beyonddimensions.common.block.entity.NetInterfaceBlockEntity
import com.wintercogs.beyonddimensions.common.init.BDBlocks
import com.wintercogs.beyonddimensions.common.menu.NetInterfaceBaseMenu
import dev.compixel.forge.item.ItemIcon
import dev.compixel.forge.slots.ComposeMenuSlots
import dev.compixel.host.gameState
import dev.compixel.ui.ore.inventory.OreSlotGroup
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.item.ItemStack

/** Network Interface: each row of flag slots has corresponding buffer slots below it; flags determine which resources to keep from the network. */
class InterfaceScreen(menu: NetInterfaceBaseMenu, inventory: Inventory, title: Component) :
    BdInventoryScreen<NetInterfaceBaseMenu>(menu, title) {
    override val minFitHeightDp: Int = 260
    private val flagRows = menu.flagSlotIds().chunked(9)
    private val storedRows = menu.resourceSlotIds().chunked(9)
    private val playerSlots = menu.playerSlotIds()
    private val labels = Localized { InterfaceText(title.string) }
    private val settingsCache = Localized { MachineSettingsCache(machineSidesView(menu.access as? NetInterfaceBlockEntity)) }

    @Composable
    override fun Content(slots: ComposeMenuSlots<NetInterfaceBaseMenu>) {
        val text by gameState { labels.current() }
        BdMachineWindow(
            title = text.title,
            icon = text.icon,
            pages = pages,
            modifier = slots.areaModifier(),
            settingsLabel = text.settings,
            settingsContent = { shown ->
                val settings by gameState { settingsCache.current().rows(container.machineSettings().snapshot()) }
                if (settings.firstOrNull()?.section == null) BdSettingsHeading(text.settings)
                BdMachineSettings(settings, shown) { pick ->
                    gameThread.post { container.requestSetting(pick.setting, pick.value) }
                }
            },
        ) {
            val compact = LocalCompactMachine.current
            BdSectionLabel(text.slots)
            Spacer(Modifier.height(if (compact) 1.dp else 3.dp))
            for (row in flagRows.indices) {
                OreSlotGroup {
                    Column {
                        BdSlotGrid(slots, flagRows[row], 9, grouped = false)
                        BdSlotGrid(slots, storedRows[row], 9, grouped = false)
                    }
                }
                if (row < flagRows.lastIndex) Spacer(Modifier.height(if (compact) 1.dp else 3.dp))
            }
            Spacer(Modifier.height(if (compact) 2.dp else 6.dp))
            if (compact) BdPlayerInventory(slots, playerSlots)
            else BdInventorySection(text.inventory, playerSlots, slots)
        }
    }
}

private class InterfaceText(val title: String) {
    val icon = ItemIcon.snapshot(ItemStack(BDBlocks.NET_INTERFACE.get()))
    val settings = tr("ui.beyonddimensions.machine.settings")
    val inventory = tr("ui.beyonddimensions.inventory")
    val slots = tr("ui.beyonddimensions.interface.slots")
}
