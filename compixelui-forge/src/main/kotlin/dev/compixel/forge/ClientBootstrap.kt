package dev.compixel.forge

import dev.compixel.forge.constants.CompixelGuiLayers
import dev.compixel.forge.drawing.NativeDrawingClock
import dev.compixel.forge.render.FrameRetirement
import dev.compixel.forge.render.RendererResources
import dev.compixel.forge.resources.BuiltinResources
import dev.compixel.forge.resources.MinecraftResources
import dev.compixel.forge.slots.ComposeInventoryInputEvents
import dev.compixel.forge.sync.ClientMenuSync
import dev.compixel.forge.theme.ColorEditorScreen
import dev.compixel.forge.theme.ColorSchemeReloadListener
import dev.compixel.forge.theme.MinecraftColorSchemes
import dev.compixel.forge.theme.SoundSchemeReloadListener
import dev.compixel.ui.ore.theme.OreDesign
import java.util.function.Consumer
import java.util.function.Function
import java.util.function.Predicate
import net.minecraft.server.packs.resources.ResourceManagerReloadListener
import net.minecraftforge.client.ConfigScreenHandler
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent
import net.minecraftforge.client.event.ClientPlayerNetworkEvent
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent
import net.minecraftforge.client.event.ScreenEvent
import net.minecraftforge.event.AddPackFindersEvent
import net.minecraftforge.event.GameShuttingDownEvent
import net.minecraftforge.event.TickEvent
import net.minecraftforge.eventbus.api.listener.Priority
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext

internal object ClientBootstrap {
    fun register(context: FMLJavaModLoadingContext) {
        // The player's scheme choices and colors, which the color editor saves.
        MinecraftColorSchemes.store.reload()
        // The mod list's Config button opens the color editor for CompixelUI's own Ore schemes.
        ConfigScreenHandler.ConfigScreenFactory.register(context, Function { ColorEditorScreen(it, OreDesign()) })
        TickEvent.ClientTickEvent.Post.BUS.addListener(Priority.HIGH, Consumer(NativeDrawingClock::afterTick))
        TickEvent.ClientTickEvent.Post.BUS.addListener(Consumer(ClientMenuSync::tick))
        TickEvent.ClientTickEvent.Post.BUS.addListener(Consumer(::tick))
        TickEvent.RenderTickEvent.Post.BUS.addListener(Consumer(FrameRetirement::finish))
        GameShuttingDownEvent.BUS.addListener(Consumer(FrameRetirement::shutdown))
        ClientPlayerNetworkEvent.LoggingOut.BUS.addListener(Consumer(::leaveWorld))
        ScreenEvent.KeyPressed.Pre.BUS.addListener(Priority.HIGHEST, Predicate(ComposeInventoryInputEvents::keyPressed))
        OverlayEvents.register()
        ScreenEvent.Render.Pre.BUS.addListener(Priority.LOWEST, Consumer(::prepareScreen))
        // The warm-up takes one step in each frame a screen draws; in the world, the exit layer gives it its frames.
        ScreenEvent.Render.Post.BUS.addListener(Consumer(::warmUp))
        ScreenEvent.Render.Post.BUS.addListener(Priority.LOWEST, Consumer(::renderScreenOverlay))
        RegisterClientReloadListenersEvent.BUS.addListener(Consumer(::registerReloadListeners))
        AddPackFindersEvent.BUS.addListener(Consumer(BuiltinResources::register))
        AddGuiOverlayLayersEvent.BUS.addListener(Consumer(::registerLayers))
    }

    private fun registerReloadListeners(event: RegisterClientReloadListenersEvent) {
        event.registerReloadListener(ColorSchemeReloadListener)
        event.registerReloadListener(SoundSchemeReloadListener)
        event.registerReloadListener(
            ResourceManagerReloadListener {
                MinecraftResources.resources.reload()
                RendererResources.reloaded()
            }
        )
    }

    // Screens play their exits above every HUD layer.
    private fun registerLayers(event: AddGuiOverlayLayersEvent) {
        event.layeredDraw.add(CompixelGuiLayers.SCREEN_EXITS, ScreenExits)
    }

    // Capture native images before screen animations can affect their cached pixels.
    private fun prepareScreen(event: ScreenEvent.Render.Pre) {
        OverlayEvents.begin(event)
        when (val screen = event.screen) {
            is ComposeScreen -> screen.prepareFrame()
            is ComposeInventoryScreen<*> -> screen.prepareFrame()
        }
    }

    // Submit after other screen overlays, once the screen's own contents have been presented.
    private fun renderScreenOverlay(event: ScreenEvent.Render.Post) {
        OverlayEvents.end()
        when (val screen = event.screen) {
            is ComposeScreen -> screen.renderOverlay(event.guiGraphics)
            is ComposeInventoryScreen<*> -> screen.renderOverlay(event.guiGraphics)
        }
    }

    private fun warmUp(event: ScreenEvent.Render.Post) = ClientWarmup.frame(event.guiGraphics)

    // HUD layers publish their content's state once per client tick; covered screens and exits follow their menus.
    private fun tick(event: TickEvent.ClientTickEvent.Post) {
        tickHudLayers()
        CoveredScreens.tick()
        ScreenExits.tick()
        dev.compixel.forge.render.SkiaContexts.collect()
    }

    // HUD layers, covered screens and exits release their sessions with the world; the next drawn frame opens new HUDs.
    private fun leaveWorld(event: ClientPlayerNetworkEvent.LoggingOut) {
        closeHudLayers()
        CoveredScreens.closeAll()
        ScreenExits.closeAll()
    }
}
