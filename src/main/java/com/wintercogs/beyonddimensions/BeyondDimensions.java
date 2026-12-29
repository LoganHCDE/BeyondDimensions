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

    // 顺序与各内容的引用一致：桶与流体方块要用流体，方块物品与方块实体要用方块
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
        // 所有已载入网络共用一个刻处理；标签重载后各存储的标签索引按需重建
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
        NetControlMenu.registerListeners();
        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> ServerCommands.register(dispatcher));
    }

    private static void registerCapabilities()
    {

        // 注册堆叠类型，使得网络能够存储相关堆叠
        StackKeyRegistry.registerType(EmptyStackKey.INSTANCE); // 全空堆叠，用于避免使用null
        StackKeyRegistry.registerType(ItemStackKey.EMPTY);
        StackKeyRegistry.registerType(FluidStackKey.EMPTY);
        StackKeyRegistry.registerType(EnergyStackKey.INSTANCE);

        // 注册方块能力类型，用于动态为方块注册能力
        CapabilityHelper.BlockCapabilityMap.put(ItemStackKey.ID, ItemStorage.SIDED);
        CapabilityHelper.BlockCapabilityMap.put(FluidStackKey.ID, FluidStorage.SIDED);
        CapabilityHelper.BlockCapabilityMap.put(EnergyStackKey.ID, EnergyStorage.SIDED);
        // 注册物品能力，用于动态操作
        CapabilityHelper.ItemCapabilityMap.put(ItemStackKey.ID, ItemStorage.ITEM);
        CapabilityHelper.ItemCapabilityMap.put(FluidStackKey.ID, FluidStorage.ITEM);
        CapabilityHelper.ItemCapabilityMap.put(EnergyStackKey.ID, EnergyStorage.ITEM);

        // 注册网络能力，使得网络通道能暴露对应存储能力
        CapabilityHelper.registerUSHandler(ItemStackKey.EMPTY, ItemUnifiedStorageHandler::new);
        CapabilityHelper.registerUSHandler(FluidStackKey.EMPTY, FluidUnifiedStorageHandler::new);
        CapabilityHelper.registerUSHandler(EnergyStackKey.INSTANCE, EnergyUnifiedStorageHandler::new);

        // 注册存储分化包装
        CapabilityHelper.registerStackTypedHandler(ItemStackKey.EMPTY, ItemStackTypedHandler::new);
        CapabilityHelper.registerStackTypedHandler(FluidStackKey.EMPTY, FluidStackTypedHandler::new);
        CapabilityHelper.registerStackTypedHandler(EnergyStackKey.INSTANCE, EnergyStackTypedHandler::new);

        // 注册堆叠处理包装，用于动态包装来自其他模组的handler (如原版的IItemHandler)
        StackHandlerWrapperHelper.stackWrappers.put(ItemStackKey.ID, ItemHandlerWrapper::new);
        StackHandlerWrapperHelper.stackWrappers.put(FluidStackKey.ID, FluidHandlerWrapper::new);
        StackHandlerWrapperHelper.stackWrappers.put(EnergyStackKey.ID, EnergyHandlerWrapper::new);
    }

    public static Identifier makeId(@NotNull String path)
    {
        return Identifier.fromNamespaceAndPath(BDConstants.MODID, path);
    }

}
