package com.wintercogs.beyonddimensions.common.init;

import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.common.fluid.XpFluid;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.Supplier;

public class BDFluids
{
    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, BDConstants.MODID);

    public static final List<FluidEntry> ALL = new ArrayList<>();

    public static final FluidEntry XP_FLUID = registerFluid(
            "xp_fluid",
            10,
            0xFFFFFFFF, // tint multiplies colors; pass white to preserve the original texture.
            XpFluid::new
    );

    static
    {
        // Before 26.4 the flowing state was a separately registered fluid; read it as the current Liquid XP in old saves.
        FLUIDS.addAlias(id("flowing_xp_fluid"), id("xp_fluid"));
    }

    // A specific fluid class constructor can be supplied.
    public static FluidEntry registerFluid(
            String name,
            int lightLevel,
            int argbTint,
            BiFunction<Fluid.Properties, Supplier<LiquidBlock>, ? extends BaseFlowingFluid> constructor
    )
    {
        // 1) Blocks and fluids reference each other. The block is available only after the fluid, so the fluid stores only its provider.
        AtomicReference<Supplier<LiquidBlock>> blockRef = new AtomicReference<>();

        // 2) Fluid
        DeferredHolder<Fluid, BaseFlowingFluid> source = FLUIDS.register(name, () -> constructor.apply(
                Fluid.Properties.of()
                        .descriptionId("fluid_type." + BDConstants.MODID + "." + name)
                        .bucketItem(ResourceKey.create(Registries.ITEM, id(name + "_bucket")))
                        .lightEmission(lightLevel)
                        // The 26.4 defaults negate all fall damage, do not slow flying mobs, and disallow pathfinding; use 1.21.1 fluid settings here.
                        .fallDistanceMultiplier(0.5F)
                        .drag(0.8F)
                        .pathfindable(),
                () -> blockRef.get().get()));

        // 3) Block + bucket
        DeferredHolder<Block, LiquidBlock> block =
                BDBlocks.BLOCKS.register(name, id ->
                        new LiquidBlock(source.get(),
                                BlockBehaviour.Properties.ofFullCopy(Blocks.WATER)
                                        .lightLevel(s -> lightLevel)
                                        .setId(ResourceKey.create(Registries.BLOCK, id))));
        blockRef.set(block);

        DeferredHolder<Item, Item> bucket =
                BDItems.ITEMS.register(name + "_bucket", id ->
                        new BucketItem(source.get(),
                                new Item.Properties()
                                        .craftRemainder(Items.BUCKET)
                                        .stacksTo(1)
                                        .setId(ResourceKey.create(Registries.ITEM, id))));

        FluidEntry entry = new FluidEntry(name, source, block, bucket, argbTint);
        ALL.add(entry);
        return entry;
    }

    private static Identifier id(String path)
    {
        return Identifier.fromNamespaceAndPath(BDConstants.MODID, path);
    }

    public static void register(IEventBus modBus)
    {
        FLUIDS.register(modBus);
    }

    public record FluidEntry(
            String name,
            DeferredHolder<Fluid, BaseFlowingFluid> source,
            DeferredHolder<Block, LiquidBlock> block,
            DeferredHolder<Item, Item> bucket,
            int argbTint
    )
    {
    }
}
