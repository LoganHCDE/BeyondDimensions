package com.wintercogs.beyonddimensions.client.ui.base

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusTargetModifierNode
import androidx.compose.ui.focus.Focusability
import androidx.compose.ui.focus.getFocusedRect
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import com.wintercogs.beyonddimensions.client.ui.theme.BdDesign
import dev.compixel.ui.UiDesign
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.narration.NarratedElementType
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.network.chat.Component

private val LocalNarration = staticCompositionLocalOf<BdNarration?> { null }

// Each screen owns its focus, including while a recipe viewer covers it.
internal class BdNarration : UiDesign by BdDesign {
    @Volatile private var focused: State<String>? = null

    @Composable
    override fun Decorate(content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalNarration provides this) { BdDesign.Decorate(content) }
    }

    fun focus(label: State<String>, active: Boolean) {
        if (active) focused = label else if (focused === label) focused = null
    }

    // A setting can change after the narration scheduled for the key press has already run.
    fun changed(label: State<String>) {
        if (focused !== label) return
        val client = Minecraft.getInstance()
        client.execute {
            if (focused === label && client.narrator.isActive) client.gui.screen()?.scheduleNarration()
        }
    }

    fun describe(output: NarrationElementOutput): Boolean {
        val text = focused?.value ?: return false
        output.add(NarratedElementType.USAGE, Component.literal(text))
        return true
    }
}

@Composable
internal fun Modifier.narrate(label: String, value: Any? = null): Modifier {
    val narration = LocalNarration.current ?: return this
    val state = when (value) {
        is Boolean -> tr(if (value) "options.on" else "options.off")
        else -> value
    }
    val description = if (state == null) label else "$label, $state"
    val text = remember { mutableStateOf(description) }
    SideEffect {
        if (text.value != description) {
            text.value = description
            narration.changed(text)
        }
    }
    DisposableEffect(narration) {
        onDispose { narration.focus(text, false) }
    }
    return onFocusChanged { narration.focus(text, it.hasFocus) }
}

// Compixel exposes one modifier for the whole control. Track which child has keyboard focus.
private class PartFocus : DelegatingNode() {
    private val target = delegate(FocusTargetModifierNode(Focusability.Never))

    fun index(count: Int): Int {
        val center = target.getFocusedRect()?.center?.x ?: return 0
        return (center * count / requireLayoutCoordinates().size.width).toInt().coerceIn(0, count - 1)
    }
}

private data class PartFocusElement(val focus: PartFocus) : ModifierNodeElement<PartFocus>() {
    override fun create() = focus
    override fun update(node: PartFocus) = Unit
}

@Composable
private fun Modifier.narrateParts(count: Int, describe: (Int) -> String): Modifier {
    val focus = remember { PartFocus() }
    var index by remember { mutableIntStateOf(0) }
    return narrate(describe(index.coerceAtMost(count - 1)))
        .onFocusChanged { if (it.hasFocus) index = focus.index(count) }
        // Moving between children leaves the group focused. Read its new target on key release.
        .onPreviewKeyEvent {
            if (it.type == KeyEventType.KeyUp) index = focus.index(count)
            false
        }
        .then(PartFocusElement(focus))
}

@Composable
internal fun Modifier.narrateOptions(label: String, options: List<String>, selected: Int): Modifier =
    if (options.isEmpty()) this else narrateParts(options.size) {
        val status = tr(if (it == selected) "ui.beyonddimensions.selected" else "ui.beyonddimensions.not_selected")
        "$label, ${options[it]}, $status"
    }

@Composable
internal fun Modifier.narrateNumber(label: String, value: Number): Modifier =
    narrateParts(3) {
        when (it) {
            0 -> "$label, ${tr("ui.beyonddimensions.decrease")}, $value"
            2 -> "$label, ${tr("ui.beyonddimensions.increase")}, $value"
            else -> "$label, $value"
        }
    }
