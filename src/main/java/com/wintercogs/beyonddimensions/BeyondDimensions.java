package com.wintercogs.beyonddimensions;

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
import com.wintercogs.beyonddimensions.api.dimensionnet.NetRegistryIndex;
import com.wintercogs.beyonddimensions.api.dimensionnet.PlayerNetIndex;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.api.registry.BDRegistries;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.AbstractUnorderedStackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.StackKeyRegistry;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EmptyStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EnergyStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.block.entity.NetedBlockEntity;
import com.wintercogs.beyonddimensions.common.command.ServerCommands;
import com.wintercogs.beyonddimensions.common.init.*;
import com.wintercogs.beyonddimensions.common.init.BDCapabilities;
import com.wintercogs.beyonddimensions.common.init.BDPackets;
import com.wintercogs.beyonddimensions.common.menu.NetControlMenu;
import com.wintercogs.beyonddimensions.integration.IntegrationManager;
import com.wintercogs.beyonddimensions.platform.Platform;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import team.reborn.energy.api.EnergyStorage;

public class BeyondDimensions implements ModInitializer
{
    public static final Logger LOGGER = LogUtils.getLogger();

    @Override
    public void onInitialize()
    {
        Platform.init();
        Config.register();
        registerContent();
        registerCapabilities();
        BDCapabilities.register();
        registerListeners();
        IntegrationManager.bootstrapCommon();
    }

    // Order follows content references: buckets and fluid blocks need fluids, block items and block entities need blocks.
    private static void registerContent()
    {
        BDRegistries.init();
        BDDataComponents.register();
        BDFluids.register();
        BDBlocks.register();
        BDItems.register();
        BDBlockEntities.register();
        BDMenus.register();
        BDCreativeModeTabs.register();
        BDAttachments.init();
        BDMachineSettings.register();
        BDMachineTypes.register();
        BDNetDataTypes.register();
        BDNetTasks.register();
        BDStorageRules.register();
        BDWorkbenchTypes.register();
        BDPackets.register();
    }

    private static void registerListeners()
    {
        // All loaded networks share one tick handler; storage tag indexes rebuild on demand after tags reload
        ServerTickEvents.START_SERVER_TICK.register(server -> DimensionsNet.tickLoaded());
        CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> AbstractUnorderedStackHandler.invalidateTagIndexes());
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            LOGGER.info("Beyond Dimensions initialized (server)");
            NetRegistryIndex.onServerStarting(server);
        });
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            NetRegistryIndex.onServerStarted(server);
            PlayerNetIndex.onServerStarted(server);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            DimensionsNet.forgetLoaded();
            NetRegistryIndex.onServerStopped();
        });
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((blockEntity, level) -> {
            if (blockEntity instanceof NetedBlockEntity neted)
                neted.onLoad();
        });
        ServerPlayerEvents.LEAVE.register(NetSaves::onLogout);
        NetControlMenu.registerListeners();
        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> ServerCommands.register(dispatcher));
    }

    private static void registerCapabilities()
    {

        // Register stack types so the network can store their stacks
        StackKeyRegistry.registerType(EmptyStackKey.INSTANCE); // Completely empty stack, used to avoid null
        StackKeyRegistry.registerType(ItemStackKey.EMPTY);
        StackKeyRegistry.registerType(FluidStackKey.EMPTY);
        StackKeyRegistry.registerType(EnergyStackKey.INSTANCE);

        // Register block capability types for dynamic block capability registration
        CapabilityHelper.BlockCapabilityMap.put(ItemStackKey.ID, ItemStorage.SIDED);
        CapabilityHelper.BlockCapabilityMap.put(FluidStackKey.ID, FluidStorage.SIDED);
        CapabilityHelper.BlockCapabilityMap.put(EnergyStackKey.ID, EnergyStorage.SIDED);
        // Register item capabilities for dynamic operations
        CapabilityHelper.ItemCapabilityMap.put(ItemStackKey.ID, ItemStorage.ITEM);
        CapabilityHelper.ItemCapabilityMap.put(FluidStackKey.ID, FluidStorage.ITEM);
        CapabilityHelper.ItemCapabilityMap.put(EnergyStackKey.ID, EnergyStorage.ITEM);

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

    public static Identifier makeId(@NotNull String path)
    {
        return Identifier.fromNamespaceAndPath(BDConstants.MODID, path);
    }

}
