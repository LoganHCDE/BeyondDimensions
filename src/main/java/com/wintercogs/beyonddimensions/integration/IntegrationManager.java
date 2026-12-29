package com.wintercogs.beyonddimensions.integration;

import net.minecraft.world.item.CreativeModeTab;

import java.util.ArrayList;
import java.util.List;

public final class IntegrationManager
{
    private static final List<IIntegrationModule> ACTIVE_COMMON_MODULES = new ArrayList<>();

    private static boolean commonBootstrapped = false;
    private static boolean clientBootstrapped = false;

    private IntegrationManager()
    {
    }

    public static void bootstrapCommon()
    {
        if (commonBootstrapped)
        {
            return;
        }
        commonBootstrapped = true;

        IntegrationSwitches.logStartupSummary();

        ACTIVE_COMMON_MODULES.clear();
        for (ModuleSpec spec : ModuleRegistry.commonModules())
        {
            if (!isSpecEnabled(spec))
            {
                continue;
            }

            IIntegrationModule module = OptionalClassLoader.instantiate(spec.implClassName(), IIntegrationModule.class);
            if (module == null)
            {
                continue;
            }

            ACTIVE_COMMON_MODULES.add(module);
            module.onInitialize();
        }
    }

    public static void bootstrapClient()
    {
        if (clientBootstrapped)
        {
            return;
        }
        clientBootstrapped = true;

        for (ModuleSpec spec : ModuleRegistry.clientModules())
        {
            if (!isSpecEnabled(spec))
            {
                continue;
            }

            IIntegrationClientModule module = OptionalClassLoader.instantiate(spec.implClassName(), IIntegrationClientModule.class);
            if (module == null)
            {
                continue;
            }

                        module.onInitializeClient();
        }
    }

    private static boolean isSpecEnabled(ModuleSpec spec)
    {
        if (!ModPresence.isLoaded(spec.modId()))
        {
            return false;
        }
        for (String required : spec.requires())
        {
            if (!ModPresence.isLoaded(required))
            {
                return false;
            }
        }
        return true;
    }

    public static void onItemCreativeTabCollect(CreativeModeTab.ItemDisplayParameters displayParameters, CreativeModeTab.Output output)
    {
        for (IIntegrationModule module : ACTIVE_COMMON_MODULES)
        {
            module.onItemCreativeTabCollect(displayParameters, output);
        }
    }

    public static void onBlockCreativeTabCollect(CreativeModeTab.ItemDisplayParameters displayParameters, CreativeModeTab.Output output)
    {
        for (IIntegrationModule module : ACTIVE_COMMON_MODULES)
        {
            module.onBlockCreativeTabCollect(displayParameters, output);
        }
    }
}
