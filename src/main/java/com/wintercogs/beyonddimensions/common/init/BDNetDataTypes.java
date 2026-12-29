package com.wintercogs.beyonddimensions.common.init;

import com.wintercogs.beyonddimensions.api.dimensionnet.data.NetDataType;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.api.registry.BDRegistries;
import com.wintercogs.beyonddimensions.common.menu.state.EnergyHistory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * BD data attached to each dimensional network, advanced by the per-tick task in {@link BDNetTasks}
 */
public final class BDNetDataTypes
{
    public static final DeferredRegister<NetDataType<?>> TYPES = DeferredRegister.create(BDRegistries.NET_DATA_TYPE_KEY, BDConstants.MODID);

    /**
     * Recent energy history for the energy pathway UI; held in memory only, retaining the original network's history on merge
     */
    public static final DeferredHolder<NetDataType<?>, NetDataType<EnergyHistory>> ENERGY_HISTORY = TYPES.register("energy_history",
            () -> NetDataType.builder(EnergyHistory::new).merge((kept, absorbed) -> kept).build());

    private BDNetDataTypes()
    {
    }

    public static void register(IEventBus modBus)
    {
        TYPES.register(modBus);
    }
}
