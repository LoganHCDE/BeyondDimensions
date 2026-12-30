package com.wintercogs.beyonddimensions.client.ui.machine

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wintercogs.beyonddimensions.client.ui.base.BdInventoryScreen
import com.wintercogs.beyonddimensions.client.ui.base.narrateOptions
import com.wintercogs.beyonddimensions.client.ui.base.Localized
import com.wintercogs.beyonddimensions.client.ui.base.tr
import com.wintercogs.beyonddimensions.client.ui.component.*
import com.wintercogs.beyonddimensions.common.init.BDBlocks
import com.wintercogs.beyonddimensions.common.menu.NetEnergyMenu
import com.wintercogs.beyonddimensions.common.menu.state.EnergyHistory
import dev.compixel.forge.item.ItemIcon
import dev.compixel.forge.slots.ComposeMenuSlots
import dev.compixel.host.gameState
import dev.compixel.ui.ore.display.*
import dev.compixel.ui.ore.layout.OreSurface
import dev.compixel.ui.ore.layout.OreSurfaceStyle
import dev.compixel.ui.ore.overlay.OreTooltip
import dev.compixel.ui.ore.overlay.OreTooltipMode
import dev.compixel.ui.ore.selection.OreSegmentedButton
import dev.compixel.ui.ore.theme.OreColors
import dev.compixel.ui.ore.theme.OreTheme
import net.minecraft.locale.Language
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.item.ItemStack
import java.util.*
import kotlin.math.abs

private const val CHART_COLUMNS = 9 * SLOT_PITCH - 4
private const val FLOW_BARS = (CHART_COLUMNS + 1) / ENERGY_BAR_PITCH

/** Dimensional network energy pathway: stored amount and flow readings, capacity progress, nearly half a minute of trends and flow bars, and player inventory */
class EnergyScreen(menu: NetEnergyMenu, inventory: Inventory, title: Component) :
    BdInventoryScreen<NetEnergyMenu>(menu, title) {
    private val playerSlots = menu.playerSlotIds()
    private val labels = Localized { EnergyText(title.string) }
    private val settingsCache = Localized { MachineSettingsCache(machineSidesView(menu.be)) }

    private var chartsSource = EnergyHistory.Bars.EMPTY
    private var charts = Charts(chartsSource)

    private fun readCharts(): Charts {
        val history = container.energyBars()
        if (history !== chartsSource || charts.language !== Language.getInstance()) {
            chartsSource = history
            charts = Charts(history)
        }
        return charts
    }

    @Composable
    override fun Content(slots: ComposeMenuSlots<NetEnergyMenu>) {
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
            val stored by gameState { container.energyStored() }
            val capacity by gameState { container.energyCapacity() }
            val rate by gameState { container.energyRate() }
            val charts by gameState { readCharts() }
            EnergyReadout(stored, capacity, rate, charts, text)
            Spacer(Modifier.height(6.dp))
            BdInventorySection(text.inventory, playerSlots, slots)
        }
    }
}

private class EnergyText(val title: String) {
    val icon = ItemIcon.snapshot(ItemStack(BDBlocks.NET_ENERGY_PATHWAY.get()))
    val settings = tr("ui.beyonddimensions.machine.settings")
    val inventory = tr("ui.beyonddimensions.inventory")
    val unlimited = tr("ui.beyonddimensions.energy.unlimited")
}

private class Charts(history: EnergyHistory.Bars) {
    val language = Language.getInstance()
    val flow: List<Float>
    val peak: String
    val trend: List<Long>
    val range: String

    init {
        val flows = history.flows()
        val stored = history.stored()
        val first = maxOf(0, flows.size - FLOW_BARS)
        val flowList = ArrayList<Float>(flows.size - first)
        val trendList = ArrayList<Long>(flows.size - first)
        var maxPeak = 0f
        var low = Long.MAX_VALUE
        var high = Long.MIN_VALUE
        for (i in first until flows.size) {
            val rate = flows[i].toFloat() / EnergyHistory.BAR_TICKS
            flowList.add(rate)
            maxPeak = maxOf(maxPeak, abs(rate))
            trendList.add(stored[i])
            low = minOf(low, stored[i])
            high = maxOf(high, stored[i])
        }
        this.flow = flowList
        this.trend = trendList
        this.peak = tr("ui.beyonddimensions.energy.peak", formatRate(maxPeak.toDouble()))
        this.range =
            if (trendList.isEmpty()) ""
            else tr("ui.beyonddimensions.energy.range", formatReadout(low), formatReadout(high))
    }
}

@Composable
private fun EnergyReadout(stored: Long, capacity: Long, rate: Double, charts: Charts, text: EnergyText) {
    val colors = OreTheme.colors
    var chartTab by remember { mutableIntStateOf(0) }
    val limited = capacity != Long.MAX_VALUE
    val capacityLabel =
        tr("ui.beyonddimensions.energy.capacity", if (limited) formatReadout(capacity) else text.unlimited)
    val usedFraction = if (limited && capacity > 0) (stored.toDouble() / capacity).toFloat().coerceIn(0f, 1f) else null
    val usedPercent = usedFraction?.let { String.format(Locale.ROOT, "%.0f%%", it * 100f) }
    val rateColor =
        when {
            rate > 0 -> colors[OreColors.success]
            rate < 0 -> colors[OreColors.danger]
            else -> colors[OreColors.text]
        }
    val rateAccent =
        when {
            rate > 0 -> colors[OreColors.success]
            rate < 0 -> colors[OreColors.danger]
            else -> colors[OreColors.border]
        }
    val storedTitle = tr("ui.beyonddimensions.energy.stored")
    val rateTitle = tr("ui.beyonddimensions.energy.rate")
    val tabOptions = listOf(tr("ui.beyonddimensions.energy.tab.trend"), tr("ui.beyonddimensions.energy.tab.flow"))
    val shortRange =
        if (charts.trend.isEmpty()) ""
        else "${formatReadout(charts.trend.min())} - ${formatReadout(charts.trend.max())}"
    val peakIn = charts.flow.maxOrNull()?.coerceAtLeast(0f) ?: 0f
    val peakOut = -(charts.flow.minOrNull()?.coerceAtMost(0f) ?: 0f)

    // Two KPI cards side by side at the top: total stored + capacity on the left, live net rate + peak on the right.
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        OreSurface(Modifier.weight(1f).fillMaxHeight(), style = OreSurfaceStyle.Recessed) {
            Column(
                Modifier.fillMaxSize()
                    .drawBehind {
                        drawRect(colors[OreColors.indicator], Offset.Zero, Size(2.dp.toPx(), size.height))
                    }
                    .padding(start = 7.dp, end = 5.dp, top = 4.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    OreText(
                        storedTitle,
                        Modifier.weight(1f),
                        color = colors[OreColors.mutedText],
                        style = OreTheme.typography.caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (usedPercent != null) {
                        OreText(
                            usedPercent,
                            color = colors[OreColors.indicator],
                            style = OreTheme.typography.caption,
                            maxLines = 1,
                        )
                    }
                }
                OreTooltip(formatExact(stored) + " FE", mode = OreTooltipMode.Immediate) {
                    Row {
                        OreText(
                            formatReadout(stored),
                            Modifier.alignByBaseline(),
                            color = colors[OreColors.text],
                            style = OreTheme.typography.headline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(2.dp))
                        OreText(
                            "FE",
                            Modifier.alignByBaseline(),
                            color = colors[OreColors.mutedText],
                            style = OreTheme.typography.caption,
                            maxLines = 1,
                        )
                    }
                }
                if (usedFraction != null) {
                    OreProgressBar(progress = usedFraction, modifier = Modifier.height(3.dp), tone = OreTone.Primary)
                }
                OreText(
                    capacityLabel,
                    color = colors[OreColors.mutedText],
                    style = OreTheme.typography.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        OreSurface(Modifier.weight(1f).fillMaxHeight(), style = OreSurfaceStyle.Recessed) {
            Column(
                Modifier.fillMaxSize()
                    .drawBehind {
                        drawRect(rateAccent, Offset.Zero, Size(2.dp.toPx(), size.height))
                    }
                    .padding(start = 7.dp, end = 5.dp, top = 4.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                OreText(
                    rateTitle,
                    color = colors[OreColors.mutedText],
                    style = OreTheme.typography.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (rate != 0.0) {
                        OreIcon(
                            if (rate > 0) OreGlyph.ArrowUp else OreGlyph.ArrowDown,
                            Modifier.size(8.dp),
                            color = rateColor,
                            shadowColor = Color.Transparent,
                        )
                    }
                    Row {
                        OreText(
                            formatRate(rate),
                            Modifier.alignByBaseline(),
                            color = rateColor,
                            style = OreTheme.typography.headline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(2.dp))
                        OreText(
                            "FE/t",
                            Modifier.alignByBaseline(),
                            color = colors[OreColors.mutedText],
                            style = OreTheme.typography.caption,
                            maxLines = 1,
                        )
                    }
                }
                if (usedFraction != null) {
                    Spacer(Modifier.weight(1f))
                }
                OreText(
                    charts.peak,
                    color = colors[OreColors.mutedText],
                    style = OreTheme.typography.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    Spacer(Modifier.height(5.dp))
    // One tall oscilloscope: switch between "stored / charge and discharge" on the left; show the range or maximum charge/discharge rate on the right.
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Default horizontal padding truncates labels in most languages.
        OreTheme(metrics = OreTheme.metrics.copy(buttonHorizontalPadding = 2.dp)) {
            OreSegmentedButton(
                options = tabOptions,
                selectedIndex = chartTab,
                onSelectionChange = { chartTab = it },
                modifier = Modifier.width(86.dp).narrateOptions(text.title, tabOptions, chartTab),
            )
        }
        Spacer(Modifier.weight(1f))
        if (chartTab == 0) {
            OreText(
                shortRange,
                color = colors[OreColors.mutedText],
                style = OreTheme.typography.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    OreIcon(
                        OreGlyph.ArrowUp,
                        Modifier.size(6.dp),
                        color = colors[OreColors.success],
                        shadowColor = Color.Transparent,
                    )
                    OreText(
                        formatRate(peakIn.toDouble()),
                        color = colors[OreColors.mutedText],
                        style = OreTheme.typography.caption,
                        maxLines = 1,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    OreIcon(
                        OreGlyph.ArrowDown,
                        Modifier.size(6.dp),
                        color = colors[OreColors.danger],
                        shadowColor = Color.Transparent,
                    )
                    OreText(
                        formatRate(peakOut.toDouble()),
                        color = colors[OreColors.mutedText],
                        style = OreTheme.typography.caption,
                        maxLines = 1,
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(3.dp))
    if (chartTab == 0) {
        OreTooltip(
            charts.range,
            Modifier.fillMaxWidth(),
            enabled = charts.trend.isNotEmpty(),
            mode = OreTooltipMode.Immediate
        ) {
            BdEnergyTrendChart(charts.trend, FLOW_BARS, Modifier.fillMaxWidth().height(44.dp))
        }
    } else {
        OreTooltip("${charts.peak} FE/t", Modifier.fillMaxWidth(), mode = OreTooltipMode.Immediate) {
            BdEnergyFlowChart(charts.flow, FLOW_BARS, Modifier.fillMaxWidth().height(44.dp))
        }
    }
}
