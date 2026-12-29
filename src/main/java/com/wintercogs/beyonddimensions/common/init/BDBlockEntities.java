package com.wintercogs.beyonddimensions.common.init;

import java.util.List;
import java.util.Set;
import com.wintercogs.beyonddimensions.api.ids.BDBlockIds;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.common.block.entity.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.registries.DeferredRegister;
import org.jetbrains.annotations.NotNull;

public class BDBlockEntities
{

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, BDConstants.MODID);

    public static final RegistryObject<@NotNull BlockEntityType<@NotNull NetInterfaceBlockEntity>> NET_INTERFACE_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register(
                    BDBlockIds.NET_INTERFACE,
                    () -> new BlockEntityType<>(
                            NetInterfaceBlockEntity::new,
                            Set.of(BDBlocks.NET_INTERFACE.get())
                    )
            );

    public static final RegistryObject<@NotNull BlockEntityType<@NotNull NetPathwayBlockEntity>> NET_PATHWAY_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register(
                    BDBlockIds.NET_PATHWAY,
                    () -> new BlockEntityType<>(
                            NetPathwayBlockEntity::new,
                            Set.of(BDBlocks.NET_PATHWAY.get())
                    )
            );


    public static final RegistryObject<@NotNull BlockEntityType<@NotNull NetEnergyPathwayBlockEntity>> NET_ENERGY_PATHWAY_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register(
                    BDBlockIds.NET_ENERGY_PATHWAY,
                    () -> new BlockEntityType<>(
                            NetEnergyPathwayBlockEntity::new,
                            Set.of(BDBlocks.NET_ENERGY_PATHWAY.get())
                    )
            );

    public static final RegistryObject<@NotNull BlockEntityType<@NotNull NetTerminalBlockEntity>> NET_TERMINAL_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register(
                    BDBlockIds.NET_TERMINAL_BLOCK,
                    () -> new BlockEntityType<>(
                            NetTerminalBlockEntity::new,
                            Set.of(BDBlocks.NET_TERMINAL_BLOCK.get())
                    )
            );

    public static final RegistryObject<@NotNull BlockEntityType<@NotNull NetPumpBlockEntity>> NET_PUMP_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register(
                    BDBlockIds.NET_PUMP_BLOCK,
                    () -> new BlockEntityType<>(
                            NetPumpBlockEntity::new,
                            Set.of(BDBlocks.NET_PUMP_BLOCK.get())
                    )
            );

    public static final RegistryObject<@NotNull BlockEntityType<@NotNull NetHopperBlockEntity>> NET_HOPPER_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register(
                    BDBlockIds.NET_HOPPER_BLOCK,
                    () -> new BlockEntityType<>(
                            NetHopperBlockEntity::new,
                            Set.of(BDBlocks.NET_HOPPER_BLOCK.get())
                    )
            );

    public static final RegistryObject<@NotNull BlockEntityType<@NotNull NetFurnaceBlockEntity>> NET_FURNACE_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register(
                    BDBlockIds.NET_FURNACE_BLOCK,
                    () -> new BlockEntityType<>(
                            NetFurnaceBlockEntity::new,
                            Set.of(BDBlocks.NET_FURNACE_BLOCK.get())
                    )
            );

    public static final RegistryObject<@NotNull BlockEntityType<@NotNull NetBlastFurnaceBlockEntity>> NET_BLAST_FURNACE_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register(
                    BDBlockIds.NET_BLAST_FURNACE_BLOCK,
                    () -> new BlockEntityType<>(
                            NetBlastFurnaceBlockEntity::new,
                            Set.of(BDBlocks.NET_BLAST_FURNACE_BLOCK.get())
                    )
            );

    public static final RegistryObject<@NotNull BlockEntityType<@NotNull NetSmokerBlockEntity>> NET_SMOKER_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register(
                    BDBlockIds.NET_SMOKER_BLOCK,
                    () -> new BlockEntityType<>(
                            NetSmokerBlockEntity::new,
                            Set.of(BDBlocks.NET_SMOKER_BLOCK.get())
                    )
            );

    public static final RegistryObject<@NotNull BlockEntityType<@NotNull NetStockEmitterBlockEntity>> NET_STOCK_EMITTER_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register(
                    BDBlockIds.NET_STOCK_EMITTER,
                    () -> new BlockEntityType<>(
                            NetStockEmitterBlockEntity::new,
                            Set.of(BDBlocks.NET_STOCK_EMITTER.get())
                    )
            );

    // 0.9.x on 1.21.1 registered block entities as net_xxx_block_entity; aliases let upgraded worlds find them.
    private static void registerLegacyTypes()
    {
        for (RegistryObject<BlockEntityType<?>> entry : List.copyOf(BLOCK_ENTITY_TYPES.getEntries()))
        {
            String path = entry.getId().getPath();
            String base = path.endsWith("_block") ? path.substring(0, path.length() - "_block".length()) : path;
            // Forge aliases do not work for block entities in saves. These types are registered only for reading, create current block entities, and save with the new name.
            BLOCK_ENTITY_TYPES.register(base + "_block_entity", () -> new BlockEntityType<>((pos, state) -> entry.get().create(pos, state), Set.of()));
        }
    }

    public static void register(BusGroup eventBus)
    {
        registerLegacyTypes();
        BLOCK_ENTITY_TYPES.register(eventBus);
    }
}
