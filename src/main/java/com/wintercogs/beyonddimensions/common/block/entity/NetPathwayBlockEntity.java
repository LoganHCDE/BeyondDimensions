package com.wintercogs.beyonddimensions.common.block.entity;

import org.jetbrains.annotations.Nullable;
import net.minecraft.resources.Identifier;
import net.minecraftforge.common.capabilities.Capability;
import com.wintercogs.beyonddimensions.api.capability.helper.CapabilityHelper;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.util.CapCtx;
import com.wintercogs.beyonddimensions.api.util.USHandler;
import com.wintercogs.beyonddimensions.common.init.BDBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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

    @Override
    protected @Nullable Object createHandler(Capability<?> type, @Nullable Direction side)
    {
        Identifier typeId = CapabilityHelper.typeOf(type);
        USHandler handler = typeId == null ? null : CapabilityHelper.USHandlerMap.get(typeId);
        DimensionsNet net = getNet(); // getNet already handles caching in the base class
        if (handler == null || net == null)
            return null;
        return handler.apply(net.getUnifiedStorage(), handler.isContextual() ? new CapCtx(level, getBlockPos(), this) : null);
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
