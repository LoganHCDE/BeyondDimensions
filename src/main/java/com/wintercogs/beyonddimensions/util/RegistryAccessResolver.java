package com.wintercogs.beyonddimensions.util;

import com.wintercogs.beyonddimensions.platform.Platform;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.NotNull;

/**
 * - Hope this class works as expected......
 */
public final class RegistryAccessResolver
{

    private static final HolderLookup.Provider BUILTIN =
            RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);

    /**
     * Get the most appropriate registry source
     */
    public static @NotNull HolderLookup.Provider resolve()
    {
        // Dedicated or integrated server
        var srv = Platform.getCurrentServer();
        if (srv != null && srv.isSameThread()) return srv.registryAccess();

        // Client uses Connection or the current level
        if (Platform.isClient())
        {
            var mc = Minecraft.getInstance();
            var conn = mc.getConnection();
            if (conn != null) return conn.registryAccess();
            if (mc.level != null) return mc.level.registryAccess();
        }

        // Fall back to built-in registries
        return BUILTIN;
    }
}
