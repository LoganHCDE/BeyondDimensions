package com.wintercogs.beyonddimensions.integration.module.trinkets;

import com.wintercogs.beyonddimensions.common.init.BDItems;
import com.wintercogs.beyonddimensions.integration.IIntegrationModule;
import com.wintercogs.beyonddimensions.integration.OtherModIds;
import eu.pb4.trinkets.api.TrinketSlotAccess;
import eu.pb4.trinkets.api.callback.TrinketCallback;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.function.Supplier;

/**
 * data/trinkets/tags/item determines which slots can hold items; this makes equipped devices work normally.
 */
public class TrinketsIntegrationModule implements IIntegrationModule
{
    private static final TrinketCallback WORKING = new TrinketCallback()
    {
        @Override
        public void tick(ItemStack stack, TrinketSlotAccess slot, LivingEntity entity)
        {
            if (entity.level() instanceof ServerLevel level)
                stack.getItem().inventoryTick(stack, level, entity, null);
        }
    };

    @Override
    public String modId()
    {
        return OtherModIds.TRINKETS;
    }

    @Override
    public void onInitialize()
    {
        List<Supplier<? extends Item>> devices = List.of(BDItems.NET_MAGNET_ITEM, BDItems.NET_FEEDER_ITEM,
                BDItems.NET_RESTOCKER_ITEM, BDItems.XP_EXCHANGE_ITEM);
        for (Supplier<? extends Item> device : devices)
            TrinketCallback.setCallback(device.get(), WORKING);
    }
}
