package com.wintercogs.beyonddimensions.integration;

import net.fabricmc.loader.api.FabricLoader;

public final class ModPresence
{
    private ModPresence()
    {
    }

    /**
     * The target mod is installed and its BD integration switch is not disabled in the startup configuration.
     */
    public static boolean isLoaded(String modId)
    {
        return isRawLoaded(modId) && IntegrationSwitches.isEnabled(modId);
    }

    /**
     * Check only whether the target mod is installed, ignoring the BD integration switch (for UI avoidance and other cases that do not load its classes).
     */
    public static boolean isRawLoaded(String modId)
    {
        return FabricLoader.getInstance().isModLoaded(modId);
    }
}
