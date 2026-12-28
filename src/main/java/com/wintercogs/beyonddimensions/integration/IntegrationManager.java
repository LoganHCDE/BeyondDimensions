package com.wintercogs.beyonddimensions.integration;

import net.minecraft.world.item.CreativeModeTab;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

import java.util.ArrayList;
import java.util.List;

public final class IntegrationManager
{
    private static final List<IIntegrationModule> ACTIVE_COMMON_MODULES = new ArrayList<>();
    private static final List<IIntegrationClientModule> ACTIVE_CLIENT_MODULES = new ArrayList<>();

    private static boolean commonBootstrapped = false;
    private static boolean clientBootstrapped = false;

    private IntegrationManager()
    {
    }

    public static void bootstrapCommon(BusGroup modBus)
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
            module.onBootstrap(modBus);
        }

        FMLCommonSetupEvent.getBus(modBus).addListener(IntegrationManager::onCommonSetup);
    }

    public static void bootstrapClient(BusGroup modBus)
    {
        if (clientBootstrapped)
        {
            return;
        }
        clientBootstrapped = true;

        ACTIVE_CLIENT_MODULES.clear();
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

            ACTIVE_CLIENT_MODULES.add(module);
            module.onBootstrapClient(modBus);
        }

        FMLClientSetupEvent.getBus(modBus).addListener(IntegrationManager::onClientSetup);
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

    private static void onCommonSetup(FMLCommonSetupEvent event)
    {
        for (IIntegrationModule module : ACTIVE_COMMON_MODULES)
        {
            module.onCommonSetup(event);
        }
    }

    private static void onClientSetup(FMLClientSetupEvent event)
    {
        for (IIntegrationClientModule module : ACTIVE_CLIENT_MODULES)
        {
            module.onClientSetup(event);
        }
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
