package com.wintercogs.beyonddimensions.integration.module.curios;

import com.wintercogs.beyonddimensions.common.init.BDItems;
import com.wintercogs.beyonddimensions.common.item.NetFeederItem;
import com.wintercogs.beyonddimensions.common.item.NetMagnetItem;
import com.wintercogs.beyonddimensions.common.item.NetRestockerItem;
import com.wintercogs.beyonddimensions.common.item.XpExchangeItem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import top.theillusivec4.curios.api.CuriosCapability;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurio;

public class CuriosCapAttach
{
    // Dynamically attach items as curios
    public static void registerCapabilities(final RegisterCapabilitiesEvent evt)
    {
        // Terminal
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
                BDItems.NET_TERMINAL_ITEM
        );
        // Magnet
        evt.registerItem(
                CuriosCapability.ITEM,
                (stack, context) -> new ICurio()
                {
                    @Override
                    public ItemStack getStack()
                    {
                        return stack;
                    }

                    @Override
                    public void curioTick(SlotContext slotContext)
                    {
                        if (!(slotContext.entity().level() instanceof ServerLevel serverLevel)) return;

                        if (stack.getItem() == BDItems.NET_MAGNET_ITEM.get())
                        {
                            NetMagnetItem item = (NetMagnetItem) stack.getItem();
                            item.inventoryTick(stack, serverLevel, slotContext.entity(), null);
                        }
                    }
                },
                BDItems.NET_MAGNET_ITEM
        );
        // Feeder
        evt.registerItem(
                CuriosCapability.ITEM,
                (stack, context) -> new ICurio()
                {
                    @Override
                    public ItemStack getStack()
                    {
                        return stack;
                    }

                    @Override
                    public void curioTick(SlotContext slotContext)
                    {
                        if (!(slotContext.entity().level() instanceof ServerLevel serverLevel)) return;
                        if (stack.getItem() == BDItems.NET_FEEDER_ITEM.get())
                        {
                            NetFeederItem item = (NetFeederItem) stack.getItem();
                            item.inventoryTick(stack, serverLevel, slotContext.entity(), null);
                        }
                    }
                },
                BDItems.NET_FEEDER_ITEM
        );
        // Network Restocker
        evt.registerItem(
                CuriosCapability.ITEM,
                (stack, context) -> new ICurio()
                {
                    @Override
                    public ItemStack getStack()
                    {
                        return stack;
                    }

                    @Override
                    public void curioTick(SlotContext slotContext)
                    {
                        if (!(slotContext.entity().level() instanceof ServerLevel serverLevel)) return;
                        if (stack.getItem() == BDItems.NET_RESTOCKER_ITEM.get())
                        {
                            NetRestockerItem item = (NetRestockerItem) stack.getItem();
                            item.inventoryTick(stack, serverLevel, slotContext.entity(), null);
                        }
                    }
                },
                BDItems.NET_RESTOCKER_ITEM
        );
        // XP Rod
        evt.registerItem(
                CuriosCapability.ITEM,
                (stack, context) -> new ICurio()
                {
                    @Override
                    public ItemStack getStack()
                    {
                        return stack;
                    }

                    @Override
                    public void curioTick(SlotContext slotContext)
                    {
                        if (!(slotContext.entity().level() instanceof ServerLevel serverLevel)) return;
                        if (stack.getItem() == BDItems.XP_EXCHANGE_ITEM.get())
                        {
                            XpExchangeItem item = (XpExchangeItem) stack.getItem();
                            item.inventoryTick(stack, serverLevel, slotContext.entity(), null);
                        }
                    }
                },
                BDItems.XP_EXCHANGE_ITEM
        );
    }
}
