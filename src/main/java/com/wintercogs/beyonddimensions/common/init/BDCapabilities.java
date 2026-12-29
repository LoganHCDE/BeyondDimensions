package com.wintercogs.beyonddimensions.common.init;

import com.wintercogs.beyonddimensions.api.capability.helper.CapabilityHelper;
import com.wintercogs.beyonddimensions.common.block.entity.BaseNetFurnaceBlockEntity;
import com.wintercogs.beyonddimensions.common.block.entity.NetEnergyPathwayBlockEntity;
import com.wintercogs.beyonddimensions.common.block.entity.NetInterfaceBlockEntity;
import com.wintercogs.beyonddimensions.common.block.entity.NetPathwayBlockEntity;

/**
 * Expose machine storage to other mods. They query on each access, so no notification is needed when binding or side configuration changes.
 */
public final class BDCapabilities
{
    private BDCapabilities()
    {
    }

    /**
     * Call after {@link CapabilityHelper} registers all storage types.
     */
    public static void register()
    {
        BaseNetFurnaceBlockEntity.registerItemStorage(BDBlockEntities.NET_FURNACE_BLOCK_ENTITY.get());
        BaseNetFurnaceBlockEntity.registerItemStorage(BDBlockEntities.NET_BLAST_FURNACE_BLOCK_ENTITY.get());
        BaseNetFurnaceBlockEntity.registerItemStorage(BDBlockEntities.NET_SMOKER_BLOCK_ENTITY.get());
        CapabilityHelper.BlockCapabilityMap.forEach(NetInterfaceBlockEntity::registerStorage);
        CapabilityHelper.BlockCapabilityMap.forEach(NetPathwayBlockEntity::registerStorage);
        NetEnergyPathwayBlockEntity.registerEnergyStorage();
    }
}
