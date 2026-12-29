package com.wintercogs.beyonddimensions.integration.module.ae2.me;

import appeng.api.storage.cells.ICellHandler;
import appeng.api.storage.cells.ISaveProvider;
import appeng.api.storage.cells.StorageCell;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.common.init.BDDataComponents;
import com.wintercogs.beyonddimensions.integration.module.ae2.item.NetAEStorageCell;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

public class CellHandler implements ICellHandler
{
    public static final CellHandler INSTANCE = new CellHandler();

    // AE2 asks again on every poll of an IO Port. Each inventory copies and follows the whole network, so all cells of a network share one.
    private final Map<UnifiedStorage, WeakReference<NetStorageCell>> inventories = new WeakHashMap<>();

    @Override
    public boolean isCell(ItemStack itemstack)
    {
        return itemstack.getItem() instanceof NetAEStorageCell;
    }

    // host notifies storage changes, which we do not need
    @Override
    public @Nullable StorageCell getCellInventory(ItemStack itemstack, @Nullable ISaveProvider host)
    {
        if (!itemstack.has(BDDataComponents.NET_ID_DATA))
            return null;

        int netId = itemstack.getOrDefault(BDDataComponents.NET_ID_DATA, -1);
        if (netId < 0) return null;

        DimensionsNet net = DimensionsNet.getNetFromId(netId);
        if (net == null) return null;

        UnifiedStorage storage = net.getUnifiedStorage();
        synchronized (inventories)
        {
            WeakReference<NetStorageCell> known = inventories.get(storage);
            NetStorageCell cell = known == null ? null : known.get();
            if (cell == null)
            {
                cell = new NetStorageCell(storage);
                inventories.put(storage, new WeakReference<>(cell));
            }
            return cell;
        }
    }
}
