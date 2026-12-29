package com.wintercogs.beyonddimensions.integration;

/**
 * 可选联动只在客户端加载的部分，见 {@link IIntegrationModule}
 */
public interface IIntegrationClientModule
{
    String modId();

    void onInitializeClient();
}
