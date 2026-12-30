package com.wintercogs.beyonddimensions.util;

import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey;
import com.wintercogs.beyonddimensions.common.init.BDFluids;
import com.wintercogs.beyonddimensions.common.item.XpExchangeItem;
import com.wintercogs.beyonddimensions.common.machine.setting.HopperRangeMode;
import com.wintercogs.beyonddimensions.platform.FluidStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;

/**
 * Network Hopper and Network Magnet collect XP and fluids from the world
 */
public final class WorldPickup
{
    // The pickup delay that ItemEntity.setNeverPickUp sets
    private static final int NEVER_PICK_UP = 32767;

    private WorldPickup()
    {
    }

    /**
     * Every block of the range in full: the same number of blocks on each side of the center, or the whole chunk
     */
    public static AABB area(HopperRangeMode range, Level level, BlockPos center)
    {
        int radius = switch (range)
        {
            case RADIUS_LOWEST -> 2;
            case RADIUS_LOW -> 3;
            case RADIUS_MID -> 5;
            case RADIUS_HIGH -> 7;
            case RADIUS_HIGHEST -> 10;
            case CHUNK_MODE -> 0;
        };
        if (range != HopperRangeMode.CHUNK_MODE)
            return new AABB(center).inflate(radius);
        ChunkPos chunk = ChunkPos.containing(center);
        return new AABB(chunk.getMinBlockX(), level.getMinY(), chunk.getMinBlockZ(),
                chunk.getMaxBlockX() + 1, level.getMaxY() + 1, chunk.getMaxBlockZ() + 1);
    }

    /**
     * Whether nobody can ever pick this item up. The give command shows such an item for one tick, and other mods use them as decoration, so taking one would create an item.
     */
    public static boolean isDisplayOnly(ItemEntity item)
    {
        return item.pickupDelay == NEVER_PICK_UP;
    }

    /**
     * Empty the drop before its items are stored. Storing them runs rules and listeners, and these may start another pickup of the same drop.
     */
    public static void reserve(ItemEntity item)
    {
        item.setItem(ItemStack.EMPTY);
    }

    /**
     * End a pickup started by {@link #reserve}: leave the rest on the ground, or remove the drop when nothing is left
     */
    public static void release(ItemEntity item, ItemStack original, ItemStack left)
    {
        item.setItem(left.isEmpty() ? original : left);
        if (left.isEmpty())
            item.discard();
        else if (item.isRemoved())
            item.level().addFreshEntity(new ItemEntity(item.level(), item.getX(), item.getY(), item.getZ(), left));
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
        storeTaken(storage, xp, fits * perOrb);
    }

    /**
     * Store what was just removed from the world. A rule may read the world and now refuse what it accepted before the removal, so the network keeps the rest anyway.
     */
    public static void storeTaken(UnifiedStorage storage, IStackKey<?> key, long amount)
    {
        long left = storage.insert(key, amount, false).amount();
        if (left > 0L)
            storage.putBack(key, left);
    }

    /**
     * The fluid in the world as a filter sees it: flowing fluid counts as its source fluid
     */
    public static FluidStackKey fluidOf(FluidState state)
    {
        Fluid fluid = state.getType() instanceof FlowingFluid flowing ? flowing.getSource().getType() : state.getType();
        return new FluidStackKey(new FluidStack(fluid, 1));
    }

    /**
     * Take the fluid from this block and return whether it was taken; some blocks reject bucket pickup, such as waterlogged barriers
     */
    public static boolean takeFluid(Level level, BlockPos pos)
    {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof BucketPickup pickup && !(state.getBlock() instanceof LiquidBlock))
            return !pickup.pickupBlock(null, level, pos, state).isEmpty();
        if (!(state.getBlock() instanceof LiquidBlock))
        {
            // Kelp and seagrass always hold water. Like a sponge, drop them first; leave solid blocks alone.
            if (!state.getCollisionShape(level, pos).isEmpty())
                return false;
            Block.dropResources(state, level, pos);
        }
        return level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL_IMMEDIATE);
    }
}
