package com.wintercogs.beyonddimensions.datagen;

import com.wintercogs.beyonddimensions.common.block.BaseNetFurnaceBlock;
import com.wintercogs.beyonddimensions.common.block.NetStockEmitterBlock;
import com.wintercogs.beyonddimensions.common.init.BDBlocks;
import com.wintercogs.beyonddimensions.common.init.BDFluids;
import com.wintercogs.beyonddimensions.common.init.BDItems;
import com.wintercogs.beyonddimensions.datagen.util.BDModelProvider;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.ItemModelGenerators;
import net.minecraft.client.data.models.model.ModelTemplates;
import net.minecraft.core.Holder;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredBlock;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.stream.Stream;

public class ModModelProvider extends BDModelProvider
{

    public ModModelProvider(PackOutput output)
    {
        super(output);
    }

    @Override
    public @NotNull String getName()
    {
        return "BeyondDimensions Model Provider";
    }

    @Override
    protected @NotNull Stream<? extends Holder<Item>> getKnownItems()
    {
        return BDItems.ITEMS.getEntries().stream();
    }

    @Override
    protected @NotNull Stream<? extends Holder<Block>> getKnownBlocks()
    {
        return BDBlocks.BLOCKS.getEntries().stream();
    }

    @Override
    protected void registerModels(@NotNull BlockModelGenerators blockModels, @NotNull ItemModelGenerators itemModels)
    {
        // Full six-faced block: face textures are separate under textures/block/<block id>/; see SixFacedBlock
        sixFaced(blockModels, BDBlocks.NET_CONTROL).build();
        sixFaced(blockModels, BDBlocks.NET_INTERFACE).build();
        sixFaced(blockModels, BDBlocks.NET_PATHWAY).build();
        sixFaced(blockModels, BDBlocks.NET_ENERGY_PATHWAY).build();
        sixFaced(blockModels, BDBlocks.DIMENSIONAL_CONNECT_BLOCK).build();
        for (DeferredBlock<?> furnace : List.of(BDBlocks.NET_FURNACE_BLOCK, BDBlocks.NET_BLAST_FURNACE_BLOCK, BDBlocks.NET_SMOKER_BLOCK))
            sixFaced(blockModels, furnace).appearance(state -> state.getValue(BaseNetFurnaceBlock.LIT) ? "on" : "off").build();
        sixFaced(blockModels, BDBlocks.NET_STOCK_EMITTER).appearance(state -> state.getValue(NetStockEmitterBlock.POWERED) ? "on" : "off").build();
        // The terminal is a thin panel with a custom model, with its north face against the block
        Identifier terminal = blockModel("net_terminal_block");
        orientedBlock(blockModels, BDBlocks.NET_TERMINAL_BLOCK.get(), state -> terminal);
        blockModels.registerSimpleItemModel(BDBlocks.NET_TERMINAL_BLOCK.get(), terminal);
        customModelBlockWithItem(blockModels, BDBlocks.NET_PUMP_BLOCK);
        customModelBlockWithItem(blockModels, BDBlocks.NET_HOPPER_BLOCK);
        for (BDFluids.FluidEntry fluid : BDFluids.ALL)
            fluidBlock(blockModels, fluid);

        itemModels.generateFlatItem(BDItems.NET_CREATER.get(), ModelTemplates.FLAT_ITEM);
        itemModels.generateFlatItem(BDItems.NET_MEMBER_INVITER.get(), ModelTemplates.FLAT_ITEM);
        itemModels.generateFlatItem(BDItems.NET_MANAGER_INVITER.get(), ModelTemplates.FLAT_ITEM);
        itemModels.generateFlatItem(BDItems.UNSTABLE_SPACE_TIME_FRAGMENT.get(), ModelTemplates.FLAT_ITEM);
        itemModels.generateFlatItem(BDItems.STABLE_SPACE_TIME_FRAGMENT.get(), ModelTemplates.FLAT_ITEM);
        itemModels.generateFlatItem(BDItems.SPACE_TIME_STABLE_FRAME.get(), ModelTemplates.FLAT_ITEM);
        itemModels.generateFlatItem(BDItems.SHATTERED_SPACE_TIME_CRYSTALLIZATION.get(), ModelTemplates.FLAT_ITEM);
        itemModels.generateFlatItem(BDItems.SPACE_TIME_BAR.get(), ModelTemplates.FLAT_ITEM);
        itemModels.generateFlatItem(BDItems.NET_TERMINAL_ITEM.get(), ModelTemplates.FLAT_ITEM);
        itemModels.generateFlatItem(BDItems.NET_GIFTER.get(), ModelTemplates.FLAT_ITEM);
        itemModels.generateFlatItem(BDItems.NET_DESTROYER.get(), ModelTemplates.FLAT_ITEM);
        itemModels.generateFlatItem(BDItems.MATTER_COMPRESS_BALL.get(), ModelTemplates.FLAT_ITEM);
        itemModels.generateFlatItem(BDItems.NET_MAGNET_ITEM.get(), ModelTemplates.FLAT_ITEM);
        itemModels.generateFlatItem(BDItems.NET_FEEDER_ITEM.get(), ModelTemplates.FLAT_ITEM);
        itemModels.generateFlatItem(BDItems.NET_RESTOCKER_ITEM.get(), ModelTemplates.FLAT_ITEM);
        itemModels.generateFlatItem(BDItems.XP_EXCHANGE_ITEM.get(), ModelTemplates.FLAT_ITEM);
        itemModels.generateFlatItem(BDItems.MACHINE_CONFIG_CARD.get(), ModelTemplates.FLAT_ITEM);
        // Error Data uses the texture of the vanilla barrier
        itemModels.generateFlatItem(BDItems.ERROR_DATA.get(), Items.BARRIER, ModelTemplates.FLAT_ITEM);
        // The test item has no texture of its own and uses the vanilla knowledge book texture
        itemModels.generateFlatItem(BDItems.TEST_ITEM_GENERATE.get(), Items.KNOWLEDGE_BOOK, ModelTemplates.FLAT_ITEM);

        generateFluidBucketModels(itemModels);
    }

    /**
     * Generate bucket models for all fluids (based on our BDFluids.ALL wrapper)
     */
    private void generateFluidBucketModels(ItemModelGenerators itemModels)
    {
        for (BDFluids.FluidEntry e : BDFluids.ALL)
        {
            fluidBucketModel(itemModels, e);
        }
    }
}
