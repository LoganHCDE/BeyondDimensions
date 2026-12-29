package com.wintercogs.beyonddimensions;

import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.client.command.ClientCommands;
import com.wintercogs.beyonddimensions.client.event.listener.ConfigCardListener;
import com.wintercogs.beyonddimensions.client.init.BDFluidModels;
import com.wintercogs.beyonddimensions.client.init.BDScreens;
import com.wintercogs.beyonddimensions.client.init.BDShortKeys;
import com.wintercogs.beyonddimensions.client.init.BDSidePanels;
import com.wintercogs.beyonddimensions.client.init.BDWorkbenches;
import com.wintercogs.beyonddimensions.integration.IntegrationManager;
import com.wintercogs.beyonddimensions.util.TooltipHelper;
import fuzs.forgeconfigapiport.fabric.api.v6.client.ConfigScreenFactoryRegistry;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

public class BeyondDimensionsClient implements ClientModInitializer
{
    @Override
    public void onInitializeClient()
    {
        ConfigScreenFactoryRegistry.INSTANCE.register(BDConstants.MODID);
        BDScreens.register();
        BDShortKeys.register();
        BDFluidModels.register();
        // Workstations and right-hand panels built into the storage screen work area; addon registrations follow them
        BDWorkbenches.register();
        BDSidePanels.register();
        TooltipHelper.registerReloadListener();
        ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
            TooltipHelper.onClientTick();
            BDShortKeys.processKeyInput();
            ConfigCardListener.onClientTick();
        });
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> ClientCommands.register(dispatcher));
        // Dispatch integration modules
        IntegrationManager.bootstrapClient();
        BeyondDimensions.LOGGER.info("Beyond Dimensions initialized (client)");
    }
}
