package com.wintercogs.beyonddimensions.common.dimensionnet;

import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.init.BDItems;
import com.wintercogs.beyonddimensions.common.init.BDNetTasks;
import com.wintercogs.beyonddimensions.config.ServerConfigRuntime;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Timer for network generation of Shattered Space-Time Crystals: generate one on each configured multiple of overworld game time, without storing data
 */
public final class CrystalTimer
{
    private CrystalTimer()
    {
    }

    /**
     * Generate Shattered Space-Time Crystals for the network at the configured interval, or none if it is 0; registered as a per-tick task by {@link BDNetTasks}
     */
    public static void generateCrystal(DimensionsNet net)
    {
        int interval = ServerConfigRuntime.crystalGenerateTime;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        // Game time stops when frozen (/tick freeze), so stopping at a multiple would generate one every tick.
        if (interval <= 0 || server == null || !server.tickRateManager().runsNormally())
            return;
        if (server.overworld().getGameTime() % (interval * 20L) != 0)
            return;
        ItemStack stack = new ItemStack(BDItems.SHATTERED_SPACE_TIME_CRYSTALLIZATION.get(), 1);
        net.getUnifiedStorage().insert(new ItemStackKey(stack), stack.getCount(), false);
    }
}
