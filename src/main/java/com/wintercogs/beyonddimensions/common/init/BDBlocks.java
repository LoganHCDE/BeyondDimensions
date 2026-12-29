package com.wintercogs.beyonddimensions.common.init;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.BlockItem;
import net.minecraft.core.registries.Registries;
import com.wintercogs.beyonddimensions.api.ids.BDBlockIds;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.common.block.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.registries.DeferredRegister;
import org.jetbrains.annotations.NotNull;

import java.util.function.Function;

public class BDBlocks
{
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(Registries.BLOCK, BDConstants.MODID);

    public static final RegistryObject<@NotNull Block> NET_CONTROL = registerBlock(BDBlockIds.NET_CONTROL,
            NetControlBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.LAPIS).strength(4f));

    public static final RegistryObject<@NotNull Block> NET_INTERFACE = registerBlock(BDBlockIds.NET_INTERFACE,
            NetInterfaceBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).strength(2f));

    public static final RegistryObject<@NotNull Block> NET_PATHWAY = registerBlock(BDBlockIds.NET_PATHWAY,
            NetPathwayBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLUE).strength(2f));

    public static final RegistryObject<@NotNull Block> NET_ENERGY_PATHWAY = registerBlock(BDBlockIds.NET_ENERGY_PATHWAY,
            NetEnergyPathwayBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).strength(2f));

    public static final RegistryObject<@NotNull Block> NET_TERMINAL_BLOCK = registerBlock(BDBlockIds.NET_TERMINAL_BLOCK,
            NetTerminalBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).strength(2f));

    public static final RegistryObject<@NotNull Block> NET_PUMP_BLOCK = registerBlock(BDBlockIds.NET_PUMP_BLOCK,
            NetPumpBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLUE).strength(2f));

    public static final RegistryObject<@NotNull Block> NET_HOPPER_BLOCK = registerBlock(BDBlockIds.NET_HOPPER_BLOCK,
            NetHopperBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(2f));

    public static final RegistryObject<@NotNull Block> NET_FURNACE_BLOCK = registerBlock(BDBlockIds.NET_FURNACE_BLOCK,
            NetFurnaceBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2f));

    public static final RegistryObject<@NotNull Block> NET_BLAST_FURNACE_BLOCK = registerBlock(BDBlockIds.NET_BLAST_FURNACE_BLOCK,
            NetBlastFurnaceBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2f));

    public static final RegistryObject<@NotNull Block> NET_SMOKER_BLOCK = registerBlock(BDBlockIds.NET_SMOKER_BLOCK,
            NetSmokerBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2f));

    public static final RegistryObject<@NotNull Block> NET_STOCK_EMITTER = registerBlock(BDBlockIds.NET_STOCK_EMITTER,
            NetStockEmitterBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(2f));

    // Crafting material: dimensional link frame
    public static final RegistryObject<@NotNull Block> DIMENSIONAL_CONNECT_BLOCK = registerBlock(BDBlockIds.DIMENSIONAL_CONNECT_BLOCK,
            Block::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(2f));


    private static <T extends Block> RegistryObject<T> registerBlock(String name, Function<BlockBehaviour.Properties, T> blockFactory, BlockBehaviour.Properties properties)
    {
        RegistryObject<T> toReturn = BLOCKS.register(name, () -> blockFactory.apply(properties.setId(BLOCKS.key(name))));
        registerBlockItem(name, toReturn);
        return toReturn;
    }

    private static <T extends Block> void registerBlockItem(String name, RegistryObject<T> block)
    {
        BDItems.ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties().setId(BDItems.ITEMS.key(name)).useBlockDescriptionPrefix()));
    }

    public static void register(BusGroup eventBus)
    {
        BLOCKS.register(eventBus);
    }
}
