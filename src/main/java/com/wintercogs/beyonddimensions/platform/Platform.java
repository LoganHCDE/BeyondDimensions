package com.wintercogs.beyonddimensions.platform;

import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/**
 * Current runtime environment
 */
public final class Platform
{
    private static final Identifier LAST = Identifier.fromNamespaceAndPath(BDConstants.MODID, "last");

    private static volatile @Nullable MinecraftServer server;

    private Platform()
    {
    }

    /**
     * Start tracking the server early; save-reading code needs it.
     */
    public static void init()
    {
        ServerLifecycleEvents.SERVER_STARTING.register(starting -> server = starting);
        ServerLifecycleEvents.SERVER_STOPPED.addPhaseOrdering(Event.DEFAULT_PHASE, LAST);
        ServerLifecycleEvents.SERVER_STOPPED.register(LAST, stopped -> server = null);
    }
    public static @Nullable MinecraftServer getCurrentServer()
    {
        return server;
    }

    public static boolean isClient()
    {
        return FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT;
    }
}
