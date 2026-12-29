package com.wintercogs.beyonddimensions.util;

import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey;
import com.wintercogs.beyonddimensions.common.init.BDFluids;
import com.wintercogs.beyonddimensions.common.item.XpExchangeItem;
import com.wintercogs.beyonddimensions.platform.FluidStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Network Hopper and Network Magnet collect XP and fluids from the world
 */
public final class WorldPickup
{
    private WorldPickup()
    {
    }

    /**
     * Convert XP orbs to XP fluid in the network. Vanilla merges equal-value XP orbs into one entity with count recording their number; leave any that do not fit in the entity.
     */
    public static void storeOrb(UnifiedStorage storage, ExperienceOrb orb)
    {
        if (orb.isRemoved() || orb.getValue() <= 0 || orb.count <= 0)
            return;
        FluidStackKey xp = new FluidStackKey(new FluidStack(BDFluids.XP_FLUID.source().get(), 1));
        long perOrb = (long) orb.getValue() * XpExchangeItem.getConversionRate();
        long all = perOrb * orb.count;
        long fits = (all - storage.insert(xp, all, true).amount()) / perOrb;
        // Rules may accept only fixed multiples, so check again after rounding
        if (fits <= 0L || !storage.insert(xp, fits * perOrb, true).isEmpty())
            return;
        orb.count -= (int) fits;
        if (orb.count <= 0)
            orb.discard();
        storage.insert(xp, fits * perOrb, false);
    }

    /**
     * Take the fluid from this block and return whether it was taken; some blocks reject bucket pickup, such as waterlogged barriers
     */
    public static boolean takeFluid(Level level, BlockPos pos)
    {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof BucketPickup pickup && !(state.getBlock() instanceof LiquidBlock))
            return !pickup.pickupBlock(null, level, pos, state).isEmpty();
        return level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL_IMMEDIATE);
    }
}
