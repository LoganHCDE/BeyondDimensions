package com.wintercogs.beyonddimensions.integration;

import net.minecraft.world.item.CreativeModeTab;

/**
 * An optional integration, loaded only when the target mod is installed and not disabled by startup config.
 * Register in custom in fabric.mod.json; see {@link ModuleRegistry}.
 */
public interface IIntegrationModule
{
    String modId();

    /**
     * Called after this mod's content is registered.
     */
    void onInitialize();

    default void onItemCreativeTabCollect(CreativeModeTab.ItemDisplayParameters displayParameters, CreativeModeTab.Output output)
    {

    }

    default void onBlockCreativeTabCollect(CreativeModeTab.ItemDisplayParameters displayParameters, CreativeModeTab.Output output)
    {

    }
}
