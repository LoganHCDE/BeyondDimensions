package com.wintercogs.beyonddimensions;

import com.wintercogs.beyonddimensions.client.init.BDScreens;
import com.wintercogs.beyonddimensions.client.init.BDSidePanels;
import com.wintercogs.beyonddimensions.client.init.BDWorkbenches;
import com.wintercogs.beyonddimensions.integration.IntegrationManager;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Client-only initialization, called by {@link BeyondDimensions}.
 */
final class BeyondDimensionsClient
{
    private BeyondDimensionsClient()
    {
    }

    static void init(BusGroup modEventBus)
    {
        FMLClientSetupEvent.getBus(modEventBus).addListener(BeyondDimensionsClient::onClientSetup);
        BDScreens.register(modEventBus);
        // Workstations and right-hand panels built into the storage screen work area; addon registrations follow them
        BDWorkbenches.register();
        BDSidePanels.register();

        // Dispatch integration modules
        IntegrationManager.bootstrapClient(modEventBus);
    }

    private static void onClientSetup(FMLClientSetupEvent event)
    {
        BeyondDimensions.LOGGER.info("Beyond Dimensions initialized (client)");
    }
}
