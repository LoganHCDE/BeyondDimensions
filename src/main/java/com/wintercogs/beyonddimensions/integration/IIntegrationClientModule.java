package com.wintercogs.beyonddimensions.integration;

import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

public interface IIntegrationClientModule
{
    String modId();

    void onBootstrapClient(BusGroup modBus);

    void onClientSetup(FMLClientSetupEvent event);
}

