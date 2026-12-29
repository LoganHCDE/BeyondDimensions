package com.wintercogs.beyonddimensions.integration;

import net.minecraft.world.item.CreativeModeTab;

/**
 * 一个可选联动，目标模组已安装且没有被启动配置关闭时才会加载。
 * 在 fabric.mod.json 的 custom 里登记，见 {@link ModuleRegistry}
 */
public interface IIntegrationModule
{
    String modId();

    /**
     * 本模组的内容注册完之后调用
     */
    void onInitialize();

    default void onItemCreativeTabCollect(CreativeModeTab.ItemDisplayParameters displayParameters, CreativeModeTab.Output output)
    {

    }

    default void onBlockCreativeTabCollect(CreativeModeTab.ItemDisplayParameters displayParameters, CreativeModeTab.Output output)
    {

    }
}
