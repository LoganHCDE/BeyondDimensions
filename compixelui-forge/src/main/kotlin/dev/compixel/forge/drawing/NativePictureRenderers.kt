package dev.compixel.forge.drawing

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.render.pip.GuiBannerResultRenderer
import net.minecraft.client.gui.render.pip.GuiBookModelRenderer
import net.minecraft.client.gui.render.pip.GuiEntityRenderer
import net.minecraft.client.gui.render.pip.GuiProfilerChartRenderer
import net.minecraft.client.gui.render.pip.GuiSkinRenderer
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer

/**
 * New instances of Minecraft's own picture renderers, never the main GUI's mutable ones. Forge registers finished
 * renderers instead of factories, so a mod's own picture type can't be drawn in an offscreen image.
 */
internal object NativePictureRenderers {
    fun create(): List<PictureInPictureRenderer<*>> {
        val minecraft = Minecraft.getInstance()
        return listOf(
            GuiEntityRenderer(minecraft.entityRenderDispatcher),
            GuiSkinRenderer(),
            GuiBookModelRenderer(),
            GuiBannerResultRenderer(minecraft.atlasManager),
            GuiProfilerChartRenderer(),
        )
    }
}
