package com.wintercogs.beyonddimensions.client.ui.machine

import com.wintercogs.beyonddimensions.client.ui.base.narrate
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wintercogs.beyonddimensions.api.registry.BDRegistries
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey
import com.wintercogs.beyonddimensions.client.ui.base.BdInventoryScreen
import com.wintercogs.beyonddimensions.client.ui.base.Localized
import com.wintercogs.beyonddimensions.client.ui.base.tr
import com.wintercogs.beyonddimensions.client.ui.component.*
import com.wintercogs.beyonddimensions.common.init.BDBlocks
import com.wintercogs.beyonddimensions.common.init.BDMachineSettings
import com.wintercogs.beyonddimensions.common.menu.NetStockEmitterMenu
import com.wintercogs.beyonddimensions.common.menu.widget.slot.AbstractStackTypedSlot
import dev.compixel.forge.item.ItemIcon
import dev.compixel.forge.slots.ComposeMenuSlots
import dev.compixel.host.gameState
import dev.compixel.ui.ore.display.OreBadge
import dev.compixel.ui.ore.display.OreText
import dev.compixel.ui.ore.display.OreTone
import dev.compixel.ui.ore.input.OreLongField
import dev.compixel.ui.ore.layout.OreSurface
import dev.compixel.ui.ore.overlay.OreTooltip
import dev.compixel.ui.ore.overlay.OreTooltipMode
import dev.compixel.ui.ore.layout.OreSurfaceStyle
import dev.compixel.ui.ore.theme.OreColors
import dev.compixel.ui.ore.theme.OreTheme
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.item.ItemStack

/** Stock emitter: flag resources to monitor and set signal conditions and thresholds, with player inventory below; settings cover fuzzy matching. */
class StockEmitterScreen(menu: NetStockEmitterMenu, inventory: Inventory, title: Component) :
    BdInventoryScreen<NetStockEmitterMenu>(menu, title) {
    override val minFitHeightDp = 254
    private val markSlot = menu.flagSlotIds().single()
    private val playerSlots = menu.playerSlotIds()
    private val labels = Localized { StockEmitterText(title.string) }
    private val emitSetting = BDRegistries.MACHINE_SETTINGS.get().getKey(BDMachineSettings.EMIT.get())
    private val editable = !inventory.player.isSpectator
    private val settingsCache = Localized { MachineSettingsCache() }

    private fun readMark(): String? {
        val key = (container.getSlot(markSlot) as AbstractStackTypedSlot).stack.key()
        return when {
            key.isEmpty -> null
            key is ItemStackKey -> key.readOnlyStack.hoverName.string
            else -> key.render.getDisplayName(key).string
        }
    }

    @Composable
    override fun Content(slots: ComposeMenuSlots<NetStockEmitterMenu>) {
        val text by gameState { labels.current() }
        val colors = OreTheme.colors
        BdMachineWindow(
            title = text.title,
            icon = text.icon,
            pages = pages,
            modifier = slots.areaModifier(),
            settingsLabel = text.settings,
            settingsContent = { shown ->
                val settings by gameState {
                    settingsCache.current().rows(container.machineSettings().snapshot()).filter { it.setting != emitSetting }
                }
                if (settings.firstOrNull()?.section == null) BdSettingsHeading(text.settings)
                BdMachineSettings(settings, shown) { pick ->
                    gameThread.post { container.requestSetting(pick.setting, pick.value) }
                }
            },
        ) { shown ->
            val mark by gameState { readMark() }
            val amount by gameState { container.amount() }
            val threshold by gameState { container.threshold() }
            val emitting by gameState { container.emitting() }
            val condition by gameState {
                settingsCache.current().rows(container.machineSettings().snapshot()).firstOrNull { it.setting == emitSetting }
            }

            BdSectionLabel(
                title = text.watched,
                trailing = {
                    val status = if (emitting) text.on else text.off
                    OreTooltip(status, mode = OreTooltipMode.Immediate) {
                        OreBadge(status, tone = if (emitting) OreTone.Success else OreTone.Neutral)
                    }
                },
            )
            Spacer(Modifier.height(3.dp))
            OreSurface(Modifier.fillMaxWidth(), style = OreSurfaceStyle.Recessed) {
                Column(Modifier.fillMaxWidth().padding(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        BdSlot(slots, markSlot)
                        OreText(
                            mark ?: text.unmarked,
                            color = colors[if (mark != null) OreColors.text else OreColors.disabledText],
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OreText(
                        tr("ui.beyonddimensions.emitter.amount", formatExact(amount)),
                        color = colors[OreColors.mutedText],
                        style = OreTheme.typography.caption,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            condition?.let {
                BdMachineSettings(listOf(it), shown) { pick ->
                    gameThread.post { container.requestSetting(pick.setting, pick.value) }
                }
            }
            Spacer(Modifier.height(4.dp))
            BdSectionLabel(title = text.threshold)
            OreTooltip(formatExact(threshold), mode = OreTooltipMode.Immediate) {
                OreLongField(
                    value = threshold,
                    onValueChange = { value -> gameThread.post { container.requestThreshold(value) } },
                    modifier = Modifier.fillMaxWidth().narrate(text.threshold, threshold),
                    range = 0L..Long.MAX_VALUE,
                    enabled = editable,
                )
            }
            Spacer(Modifier.height(6.dp))
            BdInventorySection(text.inventory, playerSlots, slots)
        }
    }
}

private class StockEmitterText(val title: String) {
    val icon = ItemIcon.snapshot(ItemStack(BDBlocks.NET_STOCK_EMITTER.get()))
    val settings = tr("ui.beyonddimensions.machine.settings")
    val inventory = tr("ui.beyonddimensions.inventory")
    val watched = tr("ui.beyonddimensions.emitter.watched")
    val unmarked = tr("ui.beyonddimensions.emitter.unmarked")
    val on = tr("ui.beyonddimensions.emitter.on")
    val off = tr("ui.beyonddimensions.emitter.off")
    val threshold = tr("ui.beyonddimensions.emitter.threshold")
}
