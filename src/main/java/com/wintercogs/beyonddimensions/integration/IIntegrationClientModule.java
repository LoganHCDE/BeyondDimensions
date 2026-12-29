package com.wintercogs.beyonddimensions.integration;

/**
 * Client-only portion of an optional integration; see {@link IIntegrationModule}.
 */
public interface IIntegrationClientModule
{
    String modId();

    void onInitializeClient();
}
