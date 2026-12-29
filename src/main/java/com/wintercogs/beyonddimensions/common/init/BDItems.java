package com.wintercogs.beyonddimensions.common.init;

import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.api.ids.BDItemIds;
import com.wintercogs.beyonddimensions.common.item.*;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.NotNull;

import java.util.function.Function;

public class BDItems
{
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BDConstants.MODID);

    // Dimension creator
    public static final DeferredItem<@NotNull Item> NET_CREATER = registerItem(BDItemIds.NET_CREATER, NetCreater::new);

    // Network member inviter
    public static final DeferredItem<@NotNull Item> NET_MEMBER_INVITER = registerItem(BDItemIds.NET_MEMBER_INVITER, NetMemberInviter::new);

    // Network manager inviter
    public static final DeferredItem<@NotNull Item> NET_MANAGER_INVITER = registerItem(BDItemIds.NET_MANAGER_INVITER, NetManagerInviter::new);

    // Unstable Space-Time Fragment
    public static final DeferredItem<@NotNull Item> UNSTABLE_SPACE_TIME_FRAGMENT = registerItem(BDItemIds.UNSTABLE_SPACE_TIME_FRAGMENT, UnstableSpaceTimeFragment::new);

    // Stable Space-Time Fragment
    public static final DeferredItem<@NotNull Item> STABLE_SPACE_TIME_FRAGMENT = registerSimpleItem(BDItemIds.STABLE_SPACE_TIME_FRAGMENT);

    // Stable Space-Time Frame
    public static final DeferredItem<@NotNull Item> SPACE_TIME_STABLE_FRAME = registerSimpleItem(BDItemIds.SPACE_TIME_STABLE_FRAME);

    // Shattered Space-Time Crystal
    public static final DeferredItem<@NotNull Item> SHATTERED_SPACE_TIME_CRYSTALLIZATION = registerSimpleItem(BDItemIds.SHATTERED_SPACE_TIME_CRYSTALLIZATION);

    // Space-Time Ingot
    public static final DeferredItem<@NotNull Item> SPACE_TIME_BAR = registerSimpleItem(BDItemIds.SPACE_TIME_BAR);

    // Item terminal
    public static final DeferredItem<@NotNull Item> NET_TERMINAL_ITEM = registerItem(BDItemIds.NET_TERMINAL_ITEM, NetTerminalItem::new);

    // Network Gifter
    public static final DeferredItem<@NotNull Item> NET_GIFTER = registerItem(BDItemIds.NET_GIFTER, NetGifter::new);

    // Network Destructor Charm
    public static final DeferredItem<@NotNull Item> NET_DESTROYER = registerItem(BDItemIds.NET_DESTROYER, NetDestroyer::new);

    // Compressed Matter Orb
    public static final DeferredItem<@NotNull Item> MATTER_COMPRESS_BALL = registerItem(BDItemIds.MATTER_COMPRESS_BALL, MatterCompressionBall::new);

    // Network Magnet
    public static final DeferredItem<@NotNull Item> NET_MAGNET_ITEM = registerItem(BDItemIds.NET_MAGNET_ITEM, NetMagnetItem::new);

    // Network Feeder
    public static final DeferredItem<@NotNull Item> NET_FEEDER_ITEM = registerItem(BDItemIds.NET_FEEDER_ITEM, NetFeederItem::new);

    // Network Restocker
    public static final DeferredItem<@NotNull Item> NET_RESTOCKER_ITEM = registerItem(BDItemIds.NET_RESTOCKER_ITEM, NetRestockerItem::new);

    // XP Rod
    public static final DeferredItem<@NotNull Item> XP_EXCHANGE_ITEM = registerItem(BDItemIds.XP_EXCHANGE_ITEM, XpExchangeItem::new);

    // Machine Configuration Talisman
    public static final DeferredItem<@NotNull Item> MACHINE_CONFIG_CARD = registerItem(BDItemIds.MACHINE_CONFIG_CARD,
            properties -> new MachineConfigCardItem(properties.stacksTo(1)));

    // Error Data wraps storage resources that cannot be read; it is absent from the creative inventory.
    public static final DeferredItem<@NotNull Item> ERROR_DATA = registerItem(BDItemIds.ERROR_DATA, ErrorDataItem::new);


    // ---- Test items ----
    // Random item generator
    public static final DeferredItem<@NotNull Item> TEST_ITEM_GENERATE = registerItem(BDItemIds.TEST_ITEM_GENERATE, TestItem_ItemGenerate::new);

    private static <T extends Item> DeferredItem<T> registerItem(String name, Function<Item.Properties, T> factory)
    {
        return ITEMS.registerItem(name, factory);
    }

    private static DeferredItem<@NotNull Item> registerSimpleItem(String name)
    {
        return registerItem(name, Item::new);
    }

    public static void register(IEventBus eventBus)
    {
        ITEMS.register(eventBus);
    }
}
