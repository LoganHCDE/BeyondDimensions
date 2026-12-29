@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.wintercogs.beyonddimensions.client.ui.component

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.compixel.ui.ore.scroll.OreScrollbar
import dev.compixel.ui.ore.scroll.OreScrollbarStyle
import dev.compixel.ui.ore.theme.OreTheme
import kotlinx.coroutines.launch

/** Scroll vertically by fixed [step] on the wheel, handling and consuming it before inner content to prevent propagation to the outer container. */
fun Modifier.bdWheelStep(state: ScrollState, step: Dp): Modifier = composed {
    val scope = rememberCoroutineScope()
    val pixels = with(LocalDensity.current) { step.toPx() }
    onPointerEvent(PointerEventType.Scroll, PointerEventPass.Initial) { event ->
        val delta = event.changes.sumOf { it.scrollDelta.y.toDouble() }
        if (state.maxValue in 1 until Int.MAX_VALUE && delta != 0.0) {
            scope.launch { state.scrollBy(if (delta > 0) pixels else -pixels) }
            event.changes.forEach { it.consume() }
        }
    }
}

/** Vertically scrollable container. An OreScrollbar appears on the right when content overflows and does not affect height measurement or expand popups. */
@Composable
fun BdScrollColumn(
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    wheelStep: Dp? = null,
    scroll: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val scrollable = scroll.maxValue in 1 until Int.MAX_VALUE
    val barWidth = OreTheme.metrics.scrollbarWidth
    val wheelMod =
        if (wheelStep != null) Modifier.bdWheelStep(scroll, wheelStep)
        else Modifier.onPointerEvent(PointerEventType.Scroll) { event ->
            if (scrollable) event.changes.forEach { it.consume() }
        }
    Box(modifier.then(wheelMod)) {
        Column(
            Modifier.fillMaxWidth()
                .padding(end = if (scrollable) barWidth + 3.dp else 0.dp)
                .verticalScroll(scroll),
            verticalArrangement = verticalArrangement,
            content = content,
        )
        if (scrollable) {
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.TopEnd) {
                OreScrollbar(
                    state = scroll,
                    modifier = Modifier.fillMaxHeight(),
                    style = OreScrollbarStyle.Minimal,
                )
            }
        }
    }
}
