package dev.compixel.forge;

import dev.compixel.forge.sync.MenuSyncNetworking;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

/** Server-safe entry point. No Kotlin, Compose, AWT or Skiko initialization on a server. */
@Mod("compixel")
public final class CompixelCommon {
    public CompixelCommon(FMLJavaModLoadingContext context) {
        MenuSyncNetworking.register();
        PlayerContainerEvent.Open.BUS.addListener(MenuSyncNetworking::opened);
        TickEvent.ServerTickEvent.Post.BUS.addListener(MenuSyncNetworking::tick);
        ServerStoppedEvent.BUS.addListener(MenuSyncNetworking::stopped);
        if (FMLEnvironment.dist == Dist.CLIENT) CompixelClient.start(context);
    }
}
