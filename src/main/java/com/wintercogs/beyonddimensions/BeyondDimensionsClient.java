package com.wintercogs.beyonddimensions;

import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.client.init.BDScreens;
import com.wintercogs.beyonddimensions.client.init.BDSidePanels;
import com.wintercogs.beyonddimensions.client.init.BDWorkbenches;
import com.wintercogs.beyonddimensions.integration.IntegrationManager;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = BDConstants.MODID, dist = Dist.CLIENT)
public class BeyondDimensionsClient
{

    public BeyondDimensionsClient(IEventBus modEventBus, ModContainer container)
    {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modEventBus.register(this);
        BDScreens.register(modEventBus);
        // Workstations and right-hand panels built into the storage screen work area; addon registrations follow them
        BDWorkbenches.register();
        BDSidePanels.register();

        // Dispatch integration modules
        IntegrationManager.bootstrapClient(modEventBus, NeoForge.EVENT_BUS);
    }

    @SubscribeEvent
    public void onClientSetup(FMLClientSetupEvent event)
    {
        event.enqueueWork(() -> {
            BeyondDimensions.LOGGER.info("Beyond Dimensions initialized (client)");
        });
    }
}
