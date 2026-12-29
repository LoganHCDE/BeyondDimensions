package com.wintercogs.beyonddimensions.datagen.util;

import com.mojang.math.OctahedralGroup;
import com.mojang.math.Quadrant;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.common.block.orientation.FacingRule;
import com.wintercogs.beyonddimensions.common.block.orientation.Orientation;
import com.wintercogs.beyonddimensions.common.init.BDFluids;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.ItemModelGenerators;
import net.minecraft.client.data.models.ModelProvider;
import net.minecraft.client.data.models.blockstates.BlockModelDefinitionGenerator;
import net.minecraft.client.data.models.blockstates.MultiVariantGenerator;
import net.minecraft.client.data.models.model.ModelTemplates;
import net.minecraft.client.data.models.model.TextureMapping;
import net.minecraft.client.data.models.model.TextureSlot;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelDispatcher;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.client.model.item.DynamicFluidContainerModel;
import net.neoforged.neoforge.registries.DeferredBlock;
import org.jetbrains.annotations.NotNull;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

public abstract class BDModelProvider extends ModelProvider
{
    public BDModelProvider(PackOutput output)
    {
        super(output);
    }

    @Override
    public abstract @NotNull String getName();

    /**
     * ID of a block model in this mod: name is the path under models/block
     */
    protected static Identifier blockModel(String name)
    {
        return Identifier.fromNamespaceAndPath(BDConstants.MODID, "block/" + name);
    }

    /**
     * Generate one fluid bucket model:
     * {
     * "parent": "neoforge:item/bucket",
     * "loader": "neoforge:fluid_container",
     * "fluid": "<modid>:<fluidName>"
     * }
     */
    protected void fluidBucketModel(ItemModelGenerators itemModels, BDFluids.FluidEntry e)
    {
        itemModels.itemModelOutput.accept(
                e.bucket().get(),
                new DynamicFluidContainerModel.Unbaked(
                        new DynamicFluidContainerModel.Textures(
                                Optional.of(new Material(Identifier.withDefaultNamespace("item/bucket"))),
                                Optional.of(new Material(Identifier.withDefaultNamespace("item/bucket"))),
                                Optional.of(new Material(Identifier.fromNamespaceAndPath("neoforge", "item/mask/bucket_fluid"))),
                                Optional.of(new Material(Identifier.fromNamespaceAndPath("neoforge", "item/mask/bucket_fluid_cover")))
                        ),
                        e.source().get(),
                        false, // flip_gas
                        true,  // cover_is_mask
                        true  // apply_fluid_luminosity
                )
        );
    }

    /**
     * Fluid block models provide only a particle texture, like vanilla water and lava
     */
    protected void fluidBlock(BlockModelGenerators blockModels, BDFluids.FluidEntry e)
    {
        Identifier model = ModelTemplates.PARTICLE_ONLY.create(blockModel(e.name()),
                new TextureMapping().put(TextureSlot.PARTICLE, new Material(blockModel(e.name() + "_still"))), blockModels.modelOutput);
        blockModels.blockStateOutput.accept(MultiVariantGenerator.dispatch(e.block().get(), BlockModelGenerators.plainVariant(model)));
    }

    /**
     * Full six-faced block, see {@link SixFacedBlock}; call build after configuration
     */
    protected SixFacedBlock sixFaced(BlockModelGenerators blockModels, DeferredBlock<?> block)
    {
        return new SixFacedBlock(blockModels, block.get());
    }

    /**
     * A block and its item with a custom model in models/block/&lt;block id&gt;.json used by all states
     */
    protected void customModelBlockWithItem(BlockModelGenerators blockModels, DeferredBlock<?> block)
    {
        Identifier model = blockModel(block.getId().getPath());
        blockModels.blockStateOutput.accept(MultiVariantGenerator.dispatch(block.get(), BlockModelGenerators.plainVariant(model)));
        blockModels.registerSimpleItemModel(block.get(), model);
    }

    /**
     * Each block state uses the model supplied by model, rotated with the block facing; the model must face north with its top up
     */
    protected static void orientedBlock(BlockModelGenerators blockModels, Block block, Function<BlockState, Identifier> model)
    {
        Map<String, BlockStateModel.Unbaked> variants = new LinkedHashMap<>();
        for (BlockState state : block.getStateDefinition().getPossibleStates())
            variants.put(variantKey(state), new SingleVariant.Unbaked(new Variant(model.apply(state), pose(FacingRule.orientation(state)))));
        blockModels.blockStateOutput.accept(new BlockModelDefinitionGenerator()
        {
            @Override
            public @NotNull Block block()
            {
                return block;
            }

            @Override
            public @NotNull BlockStateModelDispatcher create()
            {
                return new BlockStateModelDispatcher(Optional.of(new BlockStateModelDispatcher.SimpleModelSelectors(variants)), Optional.empty());
            }
        });
    }

    private static String variantKey(BlockState state)
    {
        return state.getProperties().stream().map(property -> property.getName() + "=" + valueName(state, property)).collect(Collectors.joining(","));
    }

    private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property)
    {
        return property.getName(state.getValue(property));
    }

    /**
     * Degrees to rotate the block state model around the x, y and z axes; omit z when x and y suffice
     */
    private static Variant.SimpleModelState pose(Orientation orientation)
    {
        for (Quadrant z : Quadrant.values())
            for (Quadrant x : Quadrant.values())
                for (Quadrant y : Quadrant.values())
                {
                    OctahedralGroup rotation = Quadrant.fromXYZAngles(x, y, z);
                    if (rotation.rotate(Direction.NORTH) == orientation.front() && rotation.rotate(Direction.UP) == orientation.top())
                        return new Variant.SimpleModelState(x, y, z, false);
                }
        throw new IllegalStateException("No block model rotation turns north and up into " + orientation);
    }
}
