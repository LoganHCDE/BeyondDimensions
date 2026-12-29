package com.wintercogs.beyonddimensions.common.init;

import com.wintercogs.beyonddimensions.api.ids.BDBlockIds;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.common.block.entity.*;
import com.wintercogs.beyonddimensions.platform.DeferredHolder;
import com.wintercogs.beyonddimensions.platform.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jetbrains.annotations.NotNull;

import java.util.Set;

public class BDBlockEntities
{

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, BDConstants.MODID);

    public static final DeferredHolder<BlockEntityType<?>, @NotNull BlockEntityType<@NotNull NetInterfaceBlockEntity>> NET_INTERFACE_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register(
                    BDBlockIds.NET_INTERFACE,
                    () -> new BlockEntityType<>(
                            NetInterfaceBlockEntity::new,
                            Set.of(BDBlocks.NET_INTERFACE.get())
                    )
            );

    public static final DeferredHolder<BlockEntityType<?>, @NotNull BlockEntityType<@NotNull NetPathwayBlockEntity>> NET_PATHWAY_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register(
                    BDBlockIds.NET_PATHWAY,
                    () -> new BlockEntityType<>(
                            NetPathwayBlockEntity::new,
                            Set.of(BDBlocks.NET_PATHWAY.get())
                    )
            );

    public static final DeferredHolder<BlockEntityType<?>, @NotNull BlockEntityType<@NotNull NetEnergyPathwayBlockEntity>> NET_ENERGY_PATHWAY_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register(
                    BDBlockIds.NET_ENERGY_PATHWAY,
                    () -> new BlockEntityType<>(
                            NetEnergyPathwayBlockEntity::new,
                            Set.of(BDBlocks.NET_ENERGY_PATHWAY.get())
                    )
            );

    public static final DeferredHolder<BlockEntityType<?>, @NotNull BlockEntityType<@NotNull NetTerminalBlockEntity>> NET_TERMINAL_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register(
                    BDBlockIds.NET_TERMINAL_BLOCK,
                    () -> new BlockEntityType<>(
                            NetTerminalBlockEntity::new,
                            Set.of(BDBlocks.NET_TERMINAL_BLOCK.get())
                    )
            );

    public static final DeferredHolder<BlockEntityType<?>, @NotNull BlockEntityType<@NotNull NetPumpBlockEntity>> NET_PUMP_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register(
                    BDBlockIds.NET_PUMP_BLOCK,
                    () -> new BlockEntityType<>(
                            NetPumpBlockEntity::new,
                            Set.of(BDBlocks.NET_PUMP_BLOCK.get())
                    )
            );

    public static final DeferredHolder<BlockEntityType<?>, @NotNull BlockEntityType<@NotNull NetHopperBlockEntity>> NET_HOPPER_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register(
                    BDBlockIds.NET_HOPPER_BLOCK,
                    () -> new BlockEntityType<>(
                            NetHopperBlockEntity::new,
                            Set.of(BDBlocks.NET_HOPPER_BLOCK.get())
                    )
            );

    public static final DeferredHolder<BlockEntityType<?>, @NotNull BlockEntityType<@NotNull NetFurnaceBlockEntity>> NET_FURNACE_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register(
                    BDBlockIds.NET_FURNACE_BLOCK,
                    () -> new BlockEntityType<>(
                            NetFurnaceBlockEntity::new,
                            Set.of(BDBlocks.NET_FURNACE_BLOCK.get())
                    )
            );

    public static final DeferredHolder<BlockEntityType<?>, @NotNull BlockEntityType<@NotNull NetBlastFurnaceBlockEntity>> NET_BLAST_FURNACE_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register(
                    BDBlockIds.NET_BLAST_FURNACE_BLOCK,
                    () -> new BlockEntityType<>(
                            NetBlastFurnaceBlockEntity::new,
                            Set.of(BDBlocks.NET_BLAST_FURNACE_BLOCK.get())
                    )
            );

    public static final DeferredHolder<BlockEntityType<?>, @NotNull BlockEntityType<@NotNull NetSmokerBlockEntity>> NET_SMOKER_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register(
                    BDBlockIds.NET_SMOKER_BLOCK,
                    () -> new BlockEntityType<>(
                            NetSmokerBlockEntity::new,
                            Set.of(BDBlocks.NET_SMOKER_BLOCK.get())
                    )
            );

    public static final DeferredHolder<BlockEntityType<?>, @NotNull BlockEntityType<@NotNull NetStockEmitterBlockEntity>> NET_STOCK_EMITTER_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register(
                    BDBlockIds.NET_STOCK_EMITTER,
                    () -> new BlockEntityType<>(
                            NetStockEmitterBlockEntity::new,
                            Set.of(BDBlocks.NET_STOCK_EMITTER.get())
                    )
            );

    // 0.9.x on 1.21.1 registered block entities as net_xxx_block_entity; aliases let upgraded worlds find them.
    private static void addLegacyAliases()
    {
        for (var entry : BLOCK_ENTITY_TYPES.getEntries())
        {
            Identifier id = entry.getId();
            String base = id.getPath().endsWith("_block")
                    ? id.getPath().substring(0, id.getPath().length() - "_block".length())
                    : id.getPath();
            BLOCK_ENTITY_TYPES.addAlias(id.withPath(base + "_block_entity"), id);
        }
    }

    public static void register()
    {
        addLegacyAliases();
        BLOCK_ENTITY_TYPES.register();
    }
}
