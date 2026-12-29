package dev.compixel.forge

import dev.compixel.forge.drawing.NativeDrawingClock
import dev.compixel.forge.sync.ClientMenuSync
import dev.compixel.forge.sync.MenuSyncClientNetworking
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.resource.v1.ResourceLoader
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.server.packs.PackType
import dev.compixel.forge.constants.CompixelGuiLayers
import dev.compixel.forge.render.FrameRetirement
import dev.compixel.forge.render.RendererResources
import dev.compixel.forge.resources.BuiltinResources
import dev.compixel.forge.resources.MinecraftResources
import dev.compixel.forge.theme.ColorEditorScreen
import dev.compixel.forge.theme.ColorSchemeReloadListener
import dev.compixel.forge.theme.MinecraftColorSchemes
import dev.compixel.forge.theme.SoundSchemeReloadListener
import dev.compixel.ui.ore.theme.OreDesign
import net.minecraft.resources.Identifier
import net.minecraft.server.packs.resources.ResourceManagerReloadListener

object ClientBootstrap {
    fun register() {
        // The player's scheme choices and colors, which the color editor saves.
        MinecraftColorSchemes.store.reload()
        // NativeDrawingClock advances first, so everything after it sees this tick.
        ClientTickEvents.END_CLIENT_TICK.register {
            NativeDrawingClock.afterTick()
            ClientMenuSync.tick()
            tick()
        }
        ClientLifecycleEvents.CLIENT_STOPPING.register { FrameRetirement.shutdown() }
        MenuSyncClientNetworking.register()
        registerReloadListeners(ResourceLoader.get(PackType.CLIENT_RESOURCES))
        // Screens play their exits above every HUD layer.
        HudElementRegistry.addLast(CompixelGuiLayers.SCREEN_EXITS, ScreenExits)
    }

    private fun registerReloadListeners(loader: ResourceLoader) {
        loader.registerReloadListener(Identifier.fromNamespaceAndPath("compixel", "schemes"), ColorSchemeReloadListener)
        loader.registerReloadListener(Identifier.fromNamespaceAndPath("compixel", "sounds"), SoundSchemeReloadListener)
        loader.registerReloadListener(
            Identifier.fromNamespaceAndPath("compixel", "renderer_resources"),
            ResourceManagerReloadListener {
                MinecraftResources.resources.reload()
                RendererResources.reloaded()
            },
        )
    }

    // Capture native images before screen animations can affect their cached pixels.
    @JvmStatic
    fun prepareScreen(screen: Screen, graphics: GuiGraphicsExtractor) {
        OverlayEvents.begin(screen, graphics)
        when (screen) {
            is ComposeScreen -> screen.prepareFrame()
            is ComposeInventoryScreen<*> -> screen.prepareFrame()
        }
    }

    // Submit after other screen overlays, once the screen's own contents have been presented.
    @JvmStatic
    fun renderScreenOverlay(screen: Screen, graphics: GuiGraphicsExtractor) {
        OverlayEvents.end()
        when (screen) {
            is ComposeScreen -> screen.renderOverlay(graphics)
            is ComposeInventoryScreen<*> -> screen.renderOverlay(graphics)
        }
        // The warm-up takes one step in each frame a screen draws; in the world, the exit layer gives it its frames.
        ClientWarmup.frame(graphics)
    }

    // HUD layers publish their content's state once per client tick; covered screens and exits follow their menus.
    private fun tick() {
        tickHudLayers()
        CoveredScreens.tick()
        ScreenExits.tick()
        dev.compixel.forge.render.SkiaContexts.collect()
    }

    // HUD layers, covered screens and exits release their sessions with the world; the next drawn frame opens new HUDs.
    @JvmStatic
    fun leaveWorld() {
        closeHudLayers()
        CoveredScreens.closeAll()
        ScreenExits.closeAll()
    }
}
