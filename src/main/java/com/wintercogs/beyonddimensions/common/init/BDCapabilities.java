package com.wintercogs.beyonddimensions.common.init;

import com.wintercogs.beyonddimensions.api.capability.helper.CapabilityHelper;
import com.wintercogs.beyonddimensions.common.block.entity.BaseNetFurnaceBlockEntity;
import com.wintercogs.beyonddimensions.common.block.entity.NetEnergyPathwayBlockEntity;
import com.wintercogs.beyonddimensions.common.block.entity.NetInterfaceBlockEntity;
import com.wintercogs.beyonddimensions.common.block.entity.NetPathwayBlockEntity;

/**
 * 把机器的存储暴露给其他模组。其他模组每次访问都重新查询，绑定或面配置改变后无需通知它们
 */
public final class BDCapabilities
{
    private BDCapabilities()
    {
    }

    /**
     * 在 {@link CapabilityHelper} 登记完所有存储类型之后调用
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
