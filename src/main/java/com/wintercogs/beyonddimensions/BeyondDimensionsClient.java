package com.wintercogs.beyonddimensions;

import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.client.command.ClientCommands;
import com.wintercogs.beyonddimensions.client.event.listener.ConfigCardListener;
import com.wintercogs.beyonddimensions.client.init.BDFluidModels;
import com.wintercogs.beyonddimensions.client.init.BDScreens;
import com.wintercogs.beyonddimensions.client.init.BDShortKeys;
import com.wintercogs.beyonddimensions.client.init.BDSidePanels;
import com.wintercogs.beyonddimensions.client.init.BDWorkbenches;
import com.wintercogs.beyonddimensions.common.init.BDPackets;
import com.wintercogs.beyonddimensions.integration.IntegrationManager;
import com.wintercogs.beyonddimensions.util.TooltipHelper;
import fuzs.forgeconfigapiport.fabric.api.v6.client.ConfigScreenFactoryRegistry;
import io.netty.buffer.Unpooled;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ServerboundPlayChannelEvents;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

import java.util.concurrent.CompletableFuture;

public class BeyondDimensionsClient implements ClientModInitializer
{
    @Override
    public void onInitializeClient()
    {
        ConfigScreenFactoryRegistry.INSTANCE.register(BDConstants.MODID);
        ClientLoginNetworking.registerGlobalReceiver(BDPackets.PROTOCOL, (client, handler, buf, callbacks) ->
                CompletableFuture.completedFuture(new FriendlyByteBuf(Unpooled.buffer())));
        // Older servers advertise the original hand packet. Servers without the mod advertise neither.
        ServerboundPlayChannelEvents.REGISTER.register((handler, sender, client, channels) -> {
            if (channels.contains(BeyondDimensions.makeId("put_hand_item_to_net_packet")))
                handler.getConnection().disconnect(Component.translatable("msg.beyonddimensions.update_server", BDPackets.version()));
        });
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
