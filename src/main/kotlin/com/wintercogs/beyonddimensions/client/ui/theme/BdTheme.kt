package com.wintercogs.beyonddimensions.client.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import dev.compixel.ui.UiDesign
import dev.compixel.ui.ore.theme.OreColors
import dev.compixel.ui.ore.theme.OreSounds
import dev.compixel.ui.ore.theme.OreTheme
import dev.compixel.ui.theme.*

/**
 * Beyond Dimensions UI design: based on Ore UI colors and sounds, with a separate color scheme list under the `beyonddimensions` namespace
 * (including Ore's built-in dark and light schemes and the BD machine shell scheme), and a live BD preview in the color editor.
 */
object BdDesign : UiDesign {
    override val colorOwner = ColorSchemeOwner("beyonddimensions", OreColors)
    override val soundOwner = SoundSchemeOwner("beyonddimensions", OreSounds)

    @Composable
    override fun Decorate(content: @Composable () -> Unit) {
        OreTheme(colors = colorOwner.colors(), sounds = soundOwner.sounds(), content = content)
    }

    override fun preview(): @Composable () -> Unit {
        val preview = BdPreviewContent()
        return { BdPreview(preview) }
    }
}

/** BD semantic colors (side configuration, furnace conduit, and flames) derived from the current Ore palette for light, dark, and custom schemes */
object BdPalette {
    fun sideInput(colors: ColorValues): Color = colors[OreColors.danger]

    fun sideOutput(colors: ColorValues): Color = colors[OreColors.info]

    fun sideBoth(colors: ColorValues): Color {
        val mixed = lerp(colors[OreColors.danger], colors[OreColors.info], 0.52f)
        return if (colors[OreColors.panel].luminance() < 0.25f) lerp(mixed, Color.White, 0.26f)
        else lerp(mixed, Color(0xFF8C46B8), 0.35f)
    }

    fun conduitStart(colors: ColorValues): Color = colors[OreColors.indicator]

    fun conduitEnd(colors: ColorValues): Color = colors[OreColors.primary]

    fun flameOuter(colors: ColorValues): Color = lerp(colors[OreColors.danger], colors[OreColors.warning], 0.42f)

    fun flameMiddle(colors: ColorValues): Color = colors[OreColors.warning]

    fun flameCore(colors: ColorValues): Color = lerp(colors[OreColors.warning], Color.White, 0.52f)
}
