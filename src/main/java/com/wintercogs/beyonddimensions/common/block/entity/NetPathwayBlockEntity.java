package com.wintercogs.beyonddimensions.common.block.entity;

import com.wintercogs.beyonddimensions.api.capability.helper.CapabilityHelper;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.util.CapCtx;
import com.wintercogs.beyonddimensions.api.util.USHandler;
import com.wintercogs.beyonddimensions.common.init.BDBlockEntities;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.NotNull;

public class NetPathwayBlockEntity extends NetedBlockEntity
{
    public NetPathwayBlockEntity(BlockPos pos, BlockState blockState)
    {
        super(BDBlockEntities.NET_PATHWAY_BLOCK_ENTITY.get(), pos, blockState);
    }

    @SuppressWarnings("unchecked")
    public static <A> void registerStorage(Identifier typeId, BlockApiLookup<A, Direction> lookup)
    {
        USHandler handler = CapabilityHelper.USHandlerMap.get(typeId);
        lookup.registerForBlockEntity((be, side) -> {
            DimensionsNet net = be.getNet(); // The base class already handles caching for getNet.
            if (net == null || handler == null)
                return null;
            return (A) handler.apply(net.getUnifiedStorage(), handler.isContextual() ? new CapCtx(be.level, be.getBlockPos(), be) : null);
        }, BDBlockEntities.NET_PATHWAY_BLOCK_ENTITY.get());
    }

    @Override
    protected void loadAdditional(@NotNull ValueInput input)
    {
        super.loadAdditional(input);
    }

    @Override
    protected void saveAdditional(@NotNull ValueOutput output)
    {
        super.saveAdditional(output);
    }

}
