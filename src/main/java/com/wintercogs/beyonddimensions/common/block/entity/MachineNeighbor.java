package com.wintercogs.beyonddimensions.common.block.entity;

import com.google.common.collect.Multimap;
import com.wintercogs.beyonddimensions.api.capability.helper.CapabilityHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.entity.ShelfBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.items.wrapper.SidedInvWrapper;
import org.jetbrains.annotations.Nullable;

/** Prefer Forge handlers. Some vanilla blocks expose only the inventory used by hoppers. */
record MachineNeighbor(Level level, BlockPos pos, Direction side)
{
    void collect(Multimap<Identifier, Object> handlers)
    {
        BlockEntity block = level.getBlockEntity(pos);
        if (block instanceof NetedBlockEntity)
            return;
        CapabilityHelper.BlockCapabilityMap.forEach((type, capability) -> {
            Object handler = block == null ? null : block.getCapability(capability, side).orElse(null);
            if (handler == null && capability == ForgeCapabilities.ITEM_HANDLER)
                handler = vanillaItems(block);
            if (handler == null && capability == ForgeCapabilities.FLUID_HANDLER)
            {
                var state = level.getBlockState(pos);
                if (state.is(Blocks.CAULDRON) || state.is(Blocks.WATER_CAULDRON) || state.is(Blocks.LAVA_CAULDRON))
                    handler = new Cauldron(level, pos);
            }
            if (handler != null)
                handlers.put(type, handler);
        });
    }

    @Nullable IItemHandler items()
    {
        BlockEntity block = level.getBlockEntity(pos);
        if (block instanceof NetedBlockEntity)
            return null;
        IItemHandler handler = block == null ? null : block.getCapability(ForgeCapabilities.ITEM_HANDLER, side).orElse(null);
        return handler != null ? handler : vanillaItems(block);
    }

    private @Nullable IItemHandler vanillaItems(@Nullable BlockEntity block)
    {
        var state = level.getBlockState(pos);
        if (state.is(Blocks.COMPOSTER) && state.getBlock() instanceof WorldlyContainerHolder holder)
            return new SidedInvWrapper(holder.getContainer(state, level, pos), side);
        if (block instanceof DecoratedPotBlockEntity || block instanceof JukeboxBlockEntity || block instanceof ShelfBlockEntity)
            return block instanceof WorldlyContainer sided ? new SidedInvWrapper(sided, side) : new InvWrapper((Container) block);
        return null;
    }

    // Exchange whole buckets only. A partial water level cannot be represented exactly in millibuckets.
    private record Cauldron(Level level, BlockPos pos) implements IFluidHandler
    {
        private static final int BUCKET = FluidType.BUCKET_VOLUME;

        @Override
        public int getTanks()
        {
            return 1;
        }

        @Override
        public int getTankCapacity(int tank)
        {
            return tank == 0 ? BUCKET : 0;
        }

        @Override
        public FluidStack getFluidInTank(int tank)
        {
            if (tank != 0) return FluidStack.EMPTY;
            var state = level.getBlockState(pos);
            if (state.is(Blocks.LAVA_CAULDRON))
                return new FluidStack(Fluids.LAVA, BUCKET);
            if (state.is(Blocks.WATER_CAULDRON) && state.getValue(LayeredCauldronBlock.LEVEL) == LayeredCauldronBlock.MAX_FILL_LEVEL)
                return new FluidStack(Fluids.WATER, BUCKET);
            return FluidStack.EMPTY;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack)
        {
            return tank == 0 && (stack.isFluidEqual(new FluidStack(Fluids.WATER, BUCKET))
                    || stack.isFluidEqual(new FluidStack(Fluids.LAVA, BUCKET)));
        }

        @Override
        public int fill(FluidStack resource, FluidAction action)
        {
            if (resource.getAmount() < BUCKET || !isFluidValid(0, resource) || !level.getBlockState(pos).is(Blocks.CAULDRON))
                return 0;
            var full = resource.getFluid() == Fluids.LAVA ? Blocks.LAVA_CAULDRON.defaultBlockState()
                    : Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, LayeredCauldronBlock.MAX_FILL_LEVEL);
            return action.simulate() || level.setBlockAndUpdate(pos, full) ? BUCKET : 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action)
        {
            return resource.isFluidEqual(getFluidInTank(0)) ? drain(resource.getAmount(), action) : FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action)
        {
            FluidStack fluid = getFluidInTank(0);
            if (maxDrain < BUCKET || fluid.isEmpty())
                return FluidStack.EMPTY;
            return action.simulate() || level.setBlockAndUpdate(pos, Blocks.CAULDRON.defaultBlockState()) ? fluid : FluidStack.EMPTY;
        }
    }
}
