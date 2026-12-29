package com.wintercogs.beyonddimensions.datagen.util;

import com.wintercogs.beyonddimensions.common.block.orientation.FacingRule;
import com.wintercogs.beyonddimensions.common.machine.RelativeSide;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.model.ModelTemplates;
import net.minecraft.client.data.models.model.TextureMapping;
import net.minecraft.client.data.models.model.TextureSlot;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

import static com.wintercogs.beyonddimensions.api.machine.MachineSetting.lowercase;

/**
 * Model, block states and item model for a full six-faced block, with a texture per face that resource packs can replace individually:
 * <pre>
 * textures/block/&lt;block id&gt;/&lt;face&gt;.png          appearance independent of state
 * textures/block/&lt;block id&gt;/&lt;appearance&gt;/&lt;face&gt;.png    one set per state-dependent appearance, such as on and off
 * </pre>
 * Face names are front, back, left, right, top and bottom relative to block facing (see {@link RelativeSide}); blocks without facing face north.
 * Models face north with the top up, then block states rotate them by facing, so changing {@link FacingRule} needs no change here.
 * <pre>{@code
 * sixFaced(blockModels, BDBlocks.NET_INTERFACE).build();
 * sixFaced(blockModels, BDBlocks.NET_FURNACE_BLOCK).appearance(state -> state.getValue(BaseNetFurnaceBlock.LIT) ? "on" : "off").build();
 * }</pre>
 */
public final class SixFacedBlock
{
    private final BlockModelGenerators blockModels;
    private final Block block;
    private final String id;
    private final Map<RelativeSide, Identifier> shared = new EnumMap<>(RelativeSide.class);
    private Function<BlockState, String> appearance = state -> "";
    private RelativeSide particle = RelativeSide.FRONT;

    SixFacedBlock(BlockModelGenerators blockModels, Block block)
    {
        this.blockModels = blockModels;
        this.block = block;
        this.id = BuiltInRegistries.BLOCK.getKey(block).getPath();
    }

    /**
     * Appearance changes with block state: name supplies the appearance name for each state, with textures and a model per appearance
     */
    public SixFacedBlock appearance(Function<BlockState, String> name)
    {
        this.appearance = name;
        return this;
    }

    /**
     * Use texture for this face in every appearance, for example to share a texture with another block
     */
    public SixFacedBlock face(RelativeSide side, Identifier texture)
    {
        shared.put(side, texture);
        return this;
    }

    /**
     * Face whose texture is used for breaking particles; the default is the front
     */
    public SixFacedBlock particle(RelativeSide side)
    {
        this.particle = side;
        return this;
    }

    public void build()
    {
        Map<String, Identifier> models = new HashMap<>();
        BDModelProvider.orientedBlock(blockModels, block, state -> models.computeIfAbsent(appearance.apply(state), this::model));
        blockModels.registerSimpleItemModel(block, models.get(appearance.apply(block.defaultBlockState())));
    }

    private String folder(String look)
    {
        return look.isEmpty() ? id : id + "/" + look;
    }

    private Material texture(String look, RelativeSide side)
    {
        return new Material(shared.getOrDefault(side, BDModelProvider.blockModel(folder(look) + "/" + lowercase(side))));
    }

    private Identifier model(String look)
    {
        TextureMapping textures = new TextureMapping()
                .put(TextureSlot.DOWN, texture(look, RelativeSide.BOTTOM))
                .put(TextureSlot.UP, texture(look, RelativeSide.TOP))
                .put(TextureSlot.NORTH, texture(look, RelativeSide.FRONT))
                .put(TextureSlot.SOUTH, texture(look, RelativeSide.BACK))
                .put(TextureSlot.EAST, texture(look, RelativeSide.LEFT))
                .put(TextureSlot.WEST, texture(look, RelativeSide.RIGHT))
                .put(TextureSlot.PARTICLE, texture(look, particle));
        return ModelTemplates.CUBE.create(BDModelProvider.blockModel(folder(look)), textures, blockModels.modelOutput);
    }
}
