package com.wintercogs.beyonddimensions.client.ui.component

import com.wintercogs.beyonddimensions.client.ui.base.narrate
import com.wintercogs.beyonddimensions.client.ui.base.narrateNumber
import com.wintercogs.beyonddimensions.client.ui.base.narrateOptions
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wintercogs.beyonddimensions.api.machine.MachineType
import com.wintercogs.beyonddimensions.api.machine.SettingEditor
import com.wintercogs.beyonddimensions.api.registry.BDRegistries
import com.wintercogs.beyonddimensions.client.ui.base.tr
import com.wintercogs.beyonddimensions.common.machine.MachineSides
import com.wintercogs.beyonddimensions.common.menu.machine.MachineSettingsSync
import dev.compixel.ui.ore.button.OreButton
import dev.compixel.ui.ore.button.OreButtonStyle
import dev.compixel.ui.ore.display.OreGlyph
import dev.compixel.ui.ore.display.OreIcon
import dev.compixel.ui.ore.display.OreText
import dev.compixel.ui.ore.input.OreLongField
import dev.compixel.ui.ore.layout.OreDivider
import dev.compixel.ui.ore.overlay.OreTooltip
import dev.compixel.ui.ore.overlay.OreTooltipMode
import dev.compixel.ui.ore.selection.*
import dev.compixel.ui.ore.theme.OreColors
import dev.compixel.ui.ore.theme.OreTheme
import net.minecraft.resources.Identifier

/** Keep settings page headings close to settings in their group. Standalone short labels (inventory, popups, etc.) still use [BdSectionLabel]. */
@Composable
fun BdSettingsHeading(title: String, first: Boolean = true) {
    Row(
        Modifier.fillMaxWidth().padding(top = if (first) 0.dp else 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        OreText(
            title,
            style = OreTheme.typography.title,
            color = OreTheme.colors[OreColors.text],
        )
        OreDivider(Modifier.weight(1f))
    }
}

/** Simple group subheading with an optional information icon and action area on the right */
@Composable
fun BdSectionLabel(
    title: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = OreTheme.colors
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        OreText(
            title,
            style = OreTheme.typography.label,
            color = colors[OreColors.mutedText],
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (hint != null) {
            OreTooltip(hint, mode = OreTooltipMode.Immediate) {
                OreIcon(
                    OreGlyph.InformationCircle,
                    Modifier.size(8.dp),
                    color = colors[OreColors.disabledText],
                    shadowColor = Color.Transparent,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        if (trailing != null) trailing()
    }
}

/** Horizontal setting row: title and description on the left, control on the right */
@Composable
fun BdSettingRow(
    title: String,
    description: String? = null,
    titleHelp: String? = null,
    control: @Composable () -> Unit,
) {
    val colors = OreTheme.colors
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                OreText(title, Modifier.weight(1f, fill = false), style = OreTheme.typography.body, color = colors[OreColors.text])
                if (titleHelp != null) {
                    OreTooltip(titleHelp, mode = OreTooltipMode.Immediate) {
                        OreIcon(
                            OreGlyph.InformationCircle,
                            Modifier.size(8.dp),
                            color = colors[OreColors.disabledText],
                            shadowColor = Color.Transparent,
                        )
                    }
                }
            }
            if (description != null) {
                OreText(description, style = OreTheme.typography.caption, color = colors[OreColors.mutedText])
            }
        }
        control()
    }
}

/** Vertical choice setting: title and description above, full-width control below (segmented buttons, dropdown, or cycle) */
@Composable
fun BdChoiceSetting(
    title: String,
    description: String? = null,
    control: @Composable () -> Unit,
) {
    val colors = OreTheme.colors
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            OreText(title, style = OreTheme.typography.body, color = colors[OreColors.text], maxLines = 1)
            if (description != null) {
                OreText(description, style = OreTheme.typography.caption, color = colors[OreColors.mutedText])
            }
        }
        control()
    }
}

/** A settings page row generated by machine type on the game thread */
@Immutable
data class MachineSettingRow(
    val setting: Identifier,
    val title: String,
    val description: String?,
    val control: MachineSettingControl,
    val enabled: Boolean,
    val section: String? = null,
)

/** Control for a setting row, corresponding one-to-one with [SettingEditor], plus side configuration combining six faces */
@Immutable
sealed interface MachineSettingControl {
    data class Buttons(val options: List<String>, val selected: Int) : MachineSettingControl
    data class Cycle(val options: List<String>, val selected: Int) : MachineSettingControl
    data class Dropdown(val options: List<String>, val selected: Int) : MachineSettingControl
    data class Toggle(val on: Boolean) : MachineSettingControl
    data class Chip(val label: String, val on: Boolean) : MachineSettingControl
    data class NumberField(val value: Long, val range: LongRange) : MachineSettingControl
    data class Sides(val state: SidesState) : MachineSettingControl
}

/** A change on the settings page */
data class MachineSettingPick(val setting: Identifier, val value: Long)

/**
 * Machine setting row cache (on the game thread). Recomputes rows only when the synced snapshot or adjacent block state changes, avoiding rebuilding lists and translations every tick.
 */
class MachineSettingsCache(private val sides: MachineSidesView? = null) {
    private var lastSnapshot: MachineSettingsSync.Snapshot? = null
    private var lastNeighbors: Int = 0
    private var cachedRows: List<MachineSettingRow> = emptyList()

    fun rows(snapshot: MachineSettingsSync.Snapshot): List<MachineSettingRow> {
        val neighbors = sides?.neighborSignature() ?: 0
        if (snapshot == lastSnapshot && neighbors == lastNeighbors) return cachedRows
        lastSnapshot = snapshot
        lastNeighbors = neighbors
        cachedRows = machineSettingRows(snapshot, sides)
        return cachedRows
    }
}

/** Generate settings page rows from menu-synced settings in the order and groups declared by the machine type. Call on the game thread. */
fun machineSettingRows(
    snapshot: MachineSettingsSync.Snapshot,
    sides: MachineSidesView? = null,
): List<MachineSettingRow> {
    val type = snapshot.machineType() ?: return emptyList()
    val firstFace = type.settings().firstOrNull { MachineSides.isFace(it.setting()) }
    return type.settings().mapNotNull { entry ->
        val row =
            when {
                !MachineSides.isSideSetting(type, entry.setting()) -> settingRow(entry, snapshot)
                sides == null -> null
                entry === firstFace -> sides.row(snapshot)
                MachineSides.isFace(entry.setting()) -> null
                else -> settingRow(entry, snapshot)
            }
        val section = entry.sectionKey()
        if (row == null || section == null) row else row.copy(section = tr(section))
    }
}

private fun <T> settingRow(entry: MachineType.Entry<T>, snapshot: MachineSettingsSync.Snapshot): MachineSettingRow? {
    val setting = entry.setting()
    val id = BDRegistries.MACHINE_SETTINGS.get().getKey(setting) ?: return null
    val value = entry.valueIn(snapshot.settings())
    val locked = snapshot.isLocked(setting)
    val hint = (if (locked) entry.lockedHintKey() ?: entry.hintKey() else entry.hintKey())?.let(::tr)
    val title = tr(entry.labelKey())
    return when (val editor = entry.editor()) {
        is SettingEditor.Choice<T> -> {
            val selected = editor.options().indexOf(value).coerceAtLeast(0)
            val options = editor.options().map { tr(editor.optionLabel().apply(it)) }
            val control =
                when (editor) {
                    is SettingEditor.Buttons<T> -> MachineSettingControl.Buttons(options, selected)
                    is SettingEditor.Cycle<T> -> MachineSettingControl.Cycle(options, selected)
                    is SettingEditor.Dropdown<T> -> MachineSettingControl.Dropdown(options, selected)
                }
            val description = editor.optionHint()?.apply(editor.options()[selected])?.let(::tr) ?: hint
            MachineSettingRow(id, title, description, control, !locked)
        }

        is SettingEditor.Toggle<T> ->
            MachineSettingRow(id, title, hint, MachineSettingControl.Toggle(value == editor.on()), !locked)

        is SettingEditor.Chip<T> ->
            MachineSettingRow(
                id,
                title,
                hint,
                MachineSettingControl.Chip(tr(editor.labelKey()), value == editor.on()),
                !locked,
            )

        is SettingEditor.NumberField<T> -> {
            val number =
                MachineSettingControl.NumberField(editor.toLong().applyAsLong(value), editor.min()..editor.max())
            MachineSettingRow(id, title, hint, number, !locked)
        }
    }
}

/** Machine settings page, one row per setting. Adjacent short switches form an [OreChipGroup]; all controls use native Ore UI. */
@Composable
fun BdMachineSettings(rows: List<MachineSettingRow>, shown: Boolean, onPick: (MachineSettingPick) -> Unit) {
    var start = 0
    while (start < rows.size) {
        val row = rows[start]
        var end = start + 1
        if (row.control is MachineSettingControl.Chip) {
            while (end < rows.size && rows[end].control is MachineSettingControl.Chip && rows[end].section == row.section) {
                end++
            }
        }
        val opensSection = row.section != null && (start == 0 || rows[start - 1].section != row.section)
        val first = start == 0
        val group = rows.subList(start, end)
        key(row.setting) {
            if (opensSection) {
                BdSettingsHeading(row.section, first = first)
            }
            if (row.control is MachineSettingControl.Chip) {
                SettingChips(group, shown, onPick)
            } else {
                SettingRow(row, shown, onPick)
            }
        }
        start = end
    }
}

@Composable
private fun SettingRow(row: MachineSettingRow, shown: Boolean, onPick: (MachineSettingPick) -> Unit) {
    val enabled = shown && row.enabled
    val pick = { value: Long -> onPick(MachineSettingPick(row.setting, value)) }
    val pickOption = { index: Int -> pick(index.toLong()) }
    when (val control = row.control) {
        is MachineSettingControl.Buttons ->
            BdChoiceSetting(row.title, row.description) {
                val measurer = rememberTextMeasurer()
                val style = OreTheme.typography.body
                val padding = OreTheme.metrics.buttonHorizontalPadding * 2 + 4.dp
                val widest = control.options.maxOfOrNull { measurer.measure(it, style, softWrap = false).size.width } ?: 0
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val segmentWidth = with(LocalDensity.current) { widest.toDp() } + padding
                    if (control.options.size <= 3 && segmentWidth * control.options.size <= maxWidth) {
                        OreSegmentedButton(
                            options = control.options,
                            selectedIndex = control.selected,
                            onSelectionChange = pickOption,
                            modifier = Modifier.fillMaxWidth().narrateOptions(row.title, control.options, control.selected),
                            enabled = enabled,
                        )
                    } else {
                        val indices = control.options.indices.toList()
                        OreSelect(
                            options = indices,
                            selected = control.selected.takeIf { it in control.options.indices },
                            onSelectionChange = pickOption,
                            modifier = Modifier.fillMaxWidth().narrate(row.title, control.options.getOrNull(control.selected)),
                            enabled = enabled,
                            optionLabel = { control.options[it] },
                        )
                    }
                }
            }

        is MachineSettingControl.Cycle ->
            BdChoiceSetting(row.title, row.description) {
                val label = control.options.getOrElse(control.selected) { "" }
                OreButton(
                    text = label,
                    onClick = {
                        if (control.options.isNotEmpty()) {
                            pickOption((control.selected + 1) % control.options.size)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().narrate(row.title, control.options.getOrNull(control.selected)),
                    enabled = enabled && control.options.isNotEmpty(),
                    style = OreButtonStyle.Secondary,
                    trailingIcon = { OreIcon(OreGlyph.CycleArrows, Modifier.size(9.dp)) },
                )
            }

        is MachineSettingControl.Dropdown ->
            BdChoiceSetting(row.title, row.description) {
                val indices = control.options.indices.toList()
                OreSelect(
                    options = indices,
                    selected = control.selected.takeIf { it in control.options.indices },
                    onSelectionChange = pickOption,
                    modifier = Modifier.fillMaxWidth().narrate(row.title, control.options.getOrNull(control.selected)),
                    enabled = enabled,
                    optionLabel = { control.options[it] },
                )
            }

        is MachineSettingControl.Toggle ->
            BdSettingRow(row.title, row.description) {
                OreSwitch(modifier = Modifier.narrate(row.title, control.on), checked = control.on, onCheckedChange = { pick(if (it) 0 else 1) }, enabled = enabled)
            }

        is MachineSettingControl.Chip -> SettingChips(listOf(row), shown, onPick)

        is MachineSettingControl.NumberField ->
            BdSettingRow(row.title, row.description) {
                OreLongField(
                    value = control.value,
                    onValueChange = pick,
                    modifier = Modifier.width(74.dp).narrateNumber(row.title, control.value),
                    range = control.range,
                    enabled = enabled,
                )
            }

        is MachineSettingControl.Sides -> BdMachineSides(row.title, control.state, shown, onPick)
    }
}

@Composable
private fun SettingChips(rows: List<MachineSettingRow>, shown: Boolean, onPick: (MachineSettingPick) -> Unit) {
    val colors = OreTheme.colors
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widths = rows.associateWith { row ->
        val chip = row.control as MachineSettingControl.Chip
        val labelWidth = measurer.measure(chip.label, OreTheme.typography.label, softWrap = false).size.width
        // Leave room for the checkbox, gap, padding and rounding to whole pixels.
        with(density) { labelWidth + 23.dp.toPx() }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val groups = if (widths.values.sum() <= constraints.maxWidth) listOf(rows) else rows.chunked(1)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (group in groups) {
                OreChipGroup(Modifier.fillMaxWidth()) {
                    for (row in group) {
                        key(row.setting) {
                            val chip = row.control as MachineSettingControl.Chip
                            OreTooltip(
                                tooltip = {
                                    OreText(row.title, style = OreTheme.typography.caption, color = colors[OreColors.text])
                                    row.description?.let {
                                        OreText(it, style = OreTheme.typography.caption, color = colors[OreColors.mutedText])
                                    }
                                },
                                modifier = Modifier.weight(widths.getValue(row)),
                                mode = OreTooltipMode.Immediate,
                            ) {
                                OreChip(
                                    label = chip.label,
                                    selected = chip.on,
                                    onClick = { onPick(MachineSettingPick(row.setting, if (chip.on) 1 else 0)) },
                                    modifier = Modifier.fillMaxWidth().narrate(row.title, chip.on),
                                    enabled = shown && row.enabled,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
