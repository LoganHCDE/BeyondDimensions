package com.wintercogs.beyonddimensions.common.init;

import java.util.function.Consumer;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.common.SoundActions;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.ForgeFlowingFluid;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.common.fluid.XpFluid;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.Supplier;

public class BDFluids
{
    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, BDConstants.MODID);

    public static final DeferredRegister<FluidType> FLUID_TYPES = DeferredRegister.create(ForgeRegistries.Keys.FLUID_TYPES, BDConstants.MODID);

    public static final List<FluidEntry> ALL = new ArrayList<>();

    public static final FluidEntry XP_FLUID = registerFluid(
            "xp_fluid",
            10,
            0xFFFFFFFF, // tint multiplies colors; pass white to preserve the original texture.
            XpFluid::new
    );

    // A specific fluid class constructor can be supplied.
    public static FluidEntry registerFluid(
            String name,
            int lightLevel,
            int argbTint,
            BiFunction<Fluid.Properties, ForgeFlowingFluid.Properties, ? extends ForgeFlowingFluid> constructor
    )
    {
        // 1) Blocks and fluids reference each other. The block is available only after the fluid, so the fluid stores only its provider.
        AtomicReference<Supplier<LiquidBlock>> blockRef = new AtomicReference<>();

        // 2) Fluid
        RegistryObject<FluidType> type = FLUID_TYPES.register(name, () -> new FluidType(FluidType.Properties.create()
                .descriptionId("fluid_type." + BDConstants.MODID + "." + name)
                .lightLevel(lightLevel)
                .sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL)
                .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY))
        {
            @Override
            public void initializeClient(Consumer<IClientFluidTypeExtensions> consumer)
            {
                consumer.accept(new IClientFluidTypeExtensions()
                {
                    @Override
                    public int getTintColor()
                    {
                        return argbTint;
                    }

                    @Override
                    public Identifier getStillTexture()
                    {
                        return id("block/" + name + "_still");
                    }

                    @Override
                    public Identifier getFlowingTexture()
                    {
                        return id("block/" + name + "_flow");
                    }
                });
            }
        });
        RegistryObject<ForgeFlowingFluid> source = FLUIDS.register(name, () -> constructor.apply(
                Fluid.Properties.of()
                        .bucketItem(ResourceKey.create(Registries.ITEM, id(name + "_bucket")))
                        // The 26.4 defaults negate all fall damage, do not slow flying mobs, and disallow pathfinding; use 1.21.1 fluid settings here.
                        .fallDistanceMultiplier(0.5F)
                        .drag(0.8F)
                        .pathfindable(),
                new ForgeFlowingFluid.Properties(type).block(() -> blockRef.get().get())));

        // 3) Block + bucket
        RegistryObject<LiquidBlock> block =
                BDBlocks.BLOCKS.register(name, () ->
                        new LiquidBlock(source,
                                BlockBehaviour.Properties.ofFullCopy(Blocks.WATER)
                                        .lightLevel(s -> lightLevel)
                                        .setId(BDBlocks.BLOCKS.key(name))));
        blockRef.set(block);

        RegistryObject<Item> bucket =
                BDItems.ITEMS.register(name + "_bucket", () ->
                        new BucketItem(source,
                                new Item.Properties()
                                        .craftRemainder(Items.BUCKET)
                                        .stacksTo(1)
                                        .setId(BDItems.ITEMS.key(name + "_bucket"))));

        FluidEntry entry = new FluidEntry(name, source, block, bucket, argbTint);
        ALL.add(entry);
        return entry;
    }

    private static Identifier id(String path)
    {
        return Identifier.fromNamespaceAndPath(BDConstants.MODID, path);
    }

    public static void register(BusGroup modBus)
    {
        FLUID_TYPES.register(modBus);
        FLUIDS.register(modBus);
    }

    public record FluidEntry(
            String name,
            RegistryObject<ForgeFlowingFluid> source,
            RegistryObject<LiquidBlock> block,
            RegistryObject<Item> bucket,
            int argbTint
    )
    {
    }
}
