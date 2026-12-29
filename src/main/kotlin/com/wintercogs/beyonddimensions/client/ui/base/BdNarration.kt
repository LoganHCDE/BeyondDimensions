package com.wintercogs.beyonddimensions.client.ui.base

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import com.wintercogs.beyonddimensions.client.ui.theme.BdDesign
import dev.compixel.ui.UiDesign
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
    val text = rememberUpdatedState(if (state == null) label else "$label, $state")
    DisposableEffect(narration) {
        onDispose { narration.focus(text, false) }
    }
    return onFocusChanged { narration.focus(text, it.hasFocus) }
}
