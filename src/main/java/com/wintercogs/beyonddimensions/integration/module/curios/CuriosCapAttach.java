package com.wintercogs.beyonddimensions.integration.module.curios;

import com.wintercogs.beyonddimensions.common.init.BDItems;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import top.theillusivec4.curios.api.CuriosCapability;
import top.theillusivec4.curios.api.type.capability.ICurio;

public class CuriosCapAttach
{
    // Dynamically attach items as curios. Curios ticks a worn stack like one in the inventory, so the devices need no tick of their own.
    public static void registerCapabilities(final RegisterCapabilitiesEvent evt)
    {
        evt.registerItem(
                CuriosCapability.ITEM,
                (stack, context) -> new ICurio()
                {
                    @Override
                    public ItemStack getStack()
                    {
                        return stack;
                    }
                },
                BDItems.NET_TERMINAL_ITEM,
                BDItems.NET_MAGNET_ITEM,
                BDItems.NET_FEEDER_ITEM,
                BDItems.NET_RESTOCKER_ITEM,
                BDItems.XP_EXCHANGE_ITEM
        );
    }
}
