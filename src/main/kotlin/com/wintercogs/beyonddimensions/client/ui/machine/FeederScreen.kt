package com.wintercogs.beyonddimensions.client.ui.machine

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
import com.wintercogs.beyonddimensions.common.init.BDItems
import com.wintercogs.beyonddimensions.common.menu.NetFeederMenu
import dev.compixel.forge.item.ItemIcon
import dev.compixel.forge.slots.ComposeMenuSlots
import dev.compixel.host.gameState
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.item.ItemStack

/** Network feeder: eligible food and player inventory; the settings page has the master switch and feeding method. */
class FeederScreen(menu: NetFeederMenu, inventory: Inventory, title: Component) :
    BdInventoryScreen<NetFeederMenu>(menu, title) {
    private val foodSlots = menu.flagSlotIds()
    private val playerSlots = menu.playerSlotIds()
    private val labels = Localized { FeederText(title.string) }
    private val settingsCache = Localized { MachineSettingsCache() }

    @Composable
    override fun Content(slots: ComposeMenuSlots<NetFeederMenu>) {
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
            BdSlotSection(text.foods, foodSlots, slots, hint = text.foodsHint)
            Spacer(Modifier.height(6.dp))
            BdInventorySection(text.inventory, playerSlots, slots)
        }
    }
}

private class FeederText(val title: String) {
    val icon = ItemIcon.snapshot(ItemStack(BDItems.NET_FEEDER_ITEM.get()))
    val settings = tr("ui.beyonddimensions.machine.settings")
    val inventory = tr("ui.beyonddimensions.inventory")
    val foods = tr("ui.beyonddimensions.feeder.foods")
    val foodsHint = tr("ui.beyonddimensions.feeder.foods_hint")
}
