package com.wintercogs.beyonddimensions.client.init;

import com.wintercogs.beyonddimensions.client.ui.machine.*;
import com.wintercogs.beyonddimensions.client.ui.network.NetControlScreen;
import com.wintercogs.beyonddimensions.client.ui.network.PrimaryNetScreen;
import com.wintercogs.beyonddimensions.client.ui.storage.InterfaceScreen;
import com.wintercogs.beyonddimensions.client.ui.storage.StorageScreen;
import com.wintercogs.beyonddimensions.common.init.BDMenus;
import com.wintercogs.beyonddimensions.common.menu.*;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.core.WritableRegistry;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

import java.util.function.Supplier;

public class BDScreens
{
    public static void register()
    {
        // All three storage menus share one screen
        register(BDMenus.Dimensions_Net_Menu, StorageScreen::new);
        register(BDMenus.Dimensions_Net_Terminal_Menu, StorageScreen::new);
        register(BDMenus.Net_Interface_Menu, InterfaceScreen::new);
        register(BDMenus.Net_Energy_Menu, EnergyScreen::new);
        register(BDMenus.Net_Pump_Menu, PumpScreen::new);
        register(BDMenus.Net_Hopper_Menu, HopperScreen::new);
        register(BDMenus.Net_Furnace_Menu, FurnaceScreen::new);
        register(BDMenus.Net_Magnet_Menu, MagnetScreen::new);
        register(BDMenus.Net_Feeder_Menu, FeederScreen::new);
        register(BDMenus.Net_Restocker_Menu, RestockerScreen::new);
        register(BDMenus.Net_Stock_Emitter_Menu, StockEmitterScreen::new);
        register(BDMenus.Xp_Exchange_Menu, XpExchangeScreen::new);
        register(BDMenus.Net_Control_Menu, NetControlScreen::new);
        register(BDMenus.Primary_Net_Switcher_Menu, PrimaryNetScreen::new);
    }

    private static <M extends AbstractContainerMenu, S extends Screen & MenuAccess<M>> void register(Supplier<? extends MenuType<? extends M>> menu, MenuScreens.ScreenConstructor<M, S> screen)
    {
        MenuScreens.register((WritableRegistry<MenuScreens.ScreenConstructor<?, ?>>) BuiltInClientRegistries.MENU_SCREEN, menu.get(), screen);
    }
}
