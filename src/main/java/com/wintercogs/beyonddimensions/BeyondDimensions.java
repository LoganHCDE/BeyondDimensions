package com.wintercogs.beyonddimensions;

import com.wintercogs.beyonddimensions.common.init.BDFluids;
import com.wintercogs.beyonddimensions.common.init.BDPackets;
import com.wintercogs.beyonddimensions.common.init.BDCapabilities;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.TickEvent.ServerTickEvent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import com.mojang.logging.LogUtils;
import com.wintercogs.beyonddimensions.api.capability.helper.CapabilityHelper;
import com.wintercogs.beyonddimensions.api.capability.helper.ordered.EnergyStackTypedHandler;
import com.wintercogs.beyonddimensions.api.capability.helper.ordered.FluidStackTypedHandler;
import com.wintercogs.beyonddimensions.api.capability.helper.ordered.ItemStackTypedHandler;
import com.wintercogs.beyonddimensions.api.capability.helper.unordered.EnergyUnifiedStorageHandler;
import com.wintercogs.beyonddimensions.api.capability.helper.unordered.FluidUnifiedStorageHandler;
import com.wintercogs.beyonddimensions.api.capability.helper.unordered.ItemUnifiedStorageHandler;
import com.wintercogs.beyonddimensions.api.capability.helper.wrapper.EnergyHandlerWrapper;
import com.wintercogs.beyonddimensions.api.capability.helper.wrapper.FluidHandlerWrapper;
import com.wintercogs.beyonddimensions.api.capability.helper.wrapper.ItemHandlerWrapper;
import com.wintercogs.beyonddimensions.api.capability.helper.wrapper.StackHandlerWrapperHelper;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.dimensionnet.NetSaves;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.api.registry.BDRegistries;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.AbstractUnorderedStackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.StackKeyRegistry;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EmptyStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EnergyStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.init.*;
import com.wintercogs.beyonddimensions.integration.IntegrationManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

@Mod(BDConstants.MODID)
public class BeyondDimensions
{
    public static final Logger LOGGER = LogUtils.getLogger();

    public BeyondDimensions(FMLJavaModLoadingContext context)
    {
        BusGroup modEventBus = context.getModBusGroup();
        ServerStartingEvent.BUS.addListener(this::onServerStarting);
        Config.register(context);

        FMLCommonSetupEvent.getBus(modEventBus).addListener(this::commonSetup);
        BDRegistries.register(modEventBus);
        BDPackets.register();
        // All loaded networks share one tick handler; storage tag indexes rebuild on demand after tags reload
        ServerTickEvent.Pre.BUS.addListener(DimensionsNet::tickLoaded);
        ServerStoppedEvent.BUS.addListener(DimensionsNet::forgetLoaded);
        PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(event -> {
            if (event.getEntity() instanceof ServerPlayer player)
                NetSaves.onLogout(player);
        });
        TagsUpdatedEvent.BUS.addListener(event -> AbstractUnorderedStackHandler.invalidateTagIndexes());

        // Register menus
        BDMenus.register(modEventBus);
        // Register creative mode tabs
        BDCreativeModeTabs.register(modEventBus);
        // Register item components
        BDDataComponents.register(modEventBus);
        // Register items
        BDItems.register(modEventBus);
        // Register blocks
        BDBlocks.register(modEventBus);
        // Register fluids
        BDFluids.register(modEventBus);
        // Register block entities
        BDBlockEntities.register(modEventBus);
        BDCapabilities.register();
        BDMachineSettings.register(modEventBus);
        BDMachineTypes.register(modEventBus);
        BDNetDataTypes.register(modEventBus);
        BDNetTasks.register();
        BDStorageRules.register();
        BDWorkbenchTypes.register();

        // Dispatch integration modules
        IntegrationManager.bootstrapCommon(modEventBus);

        if (FMLEnvironment.dist == Dist.CLIENT)
            BeyondDimensionsClient.init(modEventBus);
    }


    private void commonSetup(final FMLCommonSetupEvent event)
    {

        // Register stack types so the network can store their stacks
        StackKeyRegistry.registerType(EmptyStackKey.INSTANCE); // Completely empty stack, used to avoid null
        StackKeyRegistry.registerType(ItemStackKey.EMPTY);
        StackKeyRegistry.registerType(FluidStackKey.EMPTY);
        StackKeyRegistry.registerType(EnergyStackKey.INSTANCE);

        // Register block capability types for dynamic block capability registration
        CapabilityHelper.BlockCapabilityMap.put(ItemStackKey.ID, ForgeCapabilities.ITEM_HANDLER);
        CapabilityHelper.BlockCapabilityMap.put(FluidStackKey.ID, ForgeCapabilities.FLUID_HANDLER);
        CapabilityHelper.BlockCapabilityMap.put(EnergyStackKey.ID, ForgeCapabilities.ENERGY);
        // Register item capabilities for dynamic operations
        CapabilityHelper.ItemCapabilityMap.put(ItemStackKey.ID, ForgeCapabilities.ITEM_HANDLER);
        CapabilityHelper.ItemCapabilityMap.put(FluidStackKey.ID, ForgeCapabilities.FLUID_HANDLER_ITEM);
        CapabilityHelper.ItemCapabilityMap.put(EnergyStackKey.ID, ForgeCapabilities.ENERGY);

        // Register network capabilities, so Dimensional Network Pathways can expose the matching storage capabilities
        CapabilityHelper.registerUSHandler(ItemStackKey.EMPTY, ItemUnifiedStorageHandler::new);
        CapabilityHelper.registerUSHandler(FluidStackKey.EMPTY, FluidUnifiedStorageHandler::new);
        CapabilityHelper.registerUSHandler(EnergyStackKey.INSTANCE, EnergyUnifiedStorageHandler::new);

        // Register the wrappers that show one resource type of a storage
        CapabilityHelper.registerStackTypedHandler(ItemStackKey.EMPTY, ItemStackTypedHandler::new);
        CapabilityHelper.registerStackTypedHandler(FluidStackKey.EMPTY, FluidStackTypedHandler::new);
        CapabilityHelper.registerStackTypedHandler(EnergyStackKey.INSTANCE, EnergyStackTypedHandler::new);

        // Register stack handler wrappers for dynamically wrapping handlers from other mods (such as vanilla IItemHandler)
        StackHandlerWrapperHelper.stackWrappers.put(ItemStackKey.ID, ItemHandlerWrapper::new);
        StackHandlerWrapperHelper.stackWrappers.put(FluidStackKey.ID, FluidHandlerWrapper::new);
        StackHandlerWrapperHelper.stackWrappers.put(EnergyStackKey.ID, EnergyHandlerWrapper::new);
    }

    private void onServerStarting(ServerStartingEvent event)
    {
        LOGGER.info("Beyond Dimensions initialized (server)");
    }

    public static Identifier makeId(@NotNull String path)
    {
        return Identifier.fromNamespaceAndPath(BDConstants.MODID, path);
    }

}
