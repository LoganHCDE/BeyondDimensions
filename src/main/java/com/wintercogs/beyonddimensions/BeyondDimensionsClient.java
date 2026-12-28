package com.wintercogs.beyonddimensions;

import com.wintercogs.beyonddimensions.client.init.BDScreens;
import com.wintercogs.beyonddimensions.client.init.BDSidePanels;
import com.wintercogs.beyonddimensions.client.init.BDWorkbenches;
import com.wintercogs.beyonddimensions.integration.IntegrationManager;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * 只在客户端执行的初始化，由 {@link BeyondDimensions} 调用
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
        // 存储界面工作区里自带的工作台与右侧展开面板，附属注册的排在它们之后
        BDWorkbenches.register();
        BDSidePanels.register();

        // 分发集成模块
        IntegrationManager.bootstrapClient(modEventBus);
    }

    private static void onClientSetup(FMLClientSetupEvent event)
    {
        BeyondDimensions.LOGGER.info("Beyond Dimensions initialized (client)");
    }
}
