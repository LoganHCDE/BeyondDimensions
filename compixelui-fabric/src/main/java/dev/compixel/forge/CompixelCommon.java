package dev.compixel.forge;

import dev.compixel.forge.sync.MenuSyncNetworking;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/** Common entry point: the menu synchronization channels and their server sessions. */
public final class CompixelCommon implements ModInitializer {
    @Override
    public void onInitialize() {
        MenuSyncNetworking.register();
        ServerTickEvents.END_SERVER_TICK.register(MenuSyncNetworking::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(MenuSyncNetworking::stopped);
    }
}
