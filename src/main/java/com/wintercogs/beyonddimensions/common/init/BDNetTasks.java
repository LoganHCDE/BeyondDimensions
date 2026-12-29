package com.wintercogs.beyonddimensions.common.init;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.dimensionnet.NetTickTasks;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EnergyStackKey;
import com.wintercogs.beyonddimensions.common.dimensionnet.CrystalTimer;

/**
 * BD tasks run on every dimensional network each tick
 */
public final class BDNetTasks
{
    private BDNetTasks()
    {
    }

    public static void register()
    {
        // Record network energy levels for the energy pathway UI.
        NetTickTasks.register(BeyondDimensions.makeId("energy_history"), net -> net.getOrCreateData(BDNetDataTypes.ENERGY_HISTORY.get())
                .record(net.getUnifiedStorage().getStackByKey(EnergyStackKey.INSTANCE).amount()));
        NetTickTasks.register(BeyondDimensions.makeId("shattered_crystal"), CrystalTimer::generateCrystal);
    }
}
