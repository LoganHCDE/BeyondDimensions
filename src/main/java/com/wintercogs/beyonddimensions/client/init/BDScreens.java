package com.wintercogs.beyonddimensions.client.init;

import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.core.registries.ClientRegistries;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.client.ui.machine.*;
import com.wintercogs.beyonddimensions.client.ui.network.NetControlScreen;
import com.wintercogs.beyonddimensions.client.ui.network.PrimaryNetScreen;
import com.wintercogs.beyonddimensions.client.ui.storage.InterfaceScreen;
import com.wintercogs.beyonddimensions.client.ui.storage.StorageScreen;
import com.wintercogs.beyonddimensions.common.init.BDMenus;
import com.wintercogs.beyonddimensions.common.menu.*;
import com.wintercogs.beyonddimensions.common.menu.DimensionsNetMenu;
import net.minecraft.client.gui.screens.MenuScreens;

public class BDScreens
{
    private static final DeferredRegister<MenuScreens.ScreenConstructor<?, ?>> SCREENS = DeferredRegister.create(ClientRegistries.MENU_SCREEN, BDConstants.MODID);

    public static void register(BusGroup modBus)
    {
        // All three storage menus share one screen
        screen(BDMenus.Dimensions_Net_Menu, StorageScreen::new);
        screen(BDMenus.Dimensions_Net_Terminal_Menu, (MenuScreens.ScreenConstructor<DimensionsNetMenu, StorageScreen>) StorageScreen::new);
        screen(BDMenus.Net_Interface_Menu, InterfaceScreen::new);
        screen(BDMenus.Net_Energy_Menu, EnergyScreen::new);
        screen(BDMenus.Net_Pump_Menu, PumpScreen::new);
        screen(BDMenus.Net_Hopper_Menu, HopperScreen::new);
        screen(BDMenus.Net_Furnace_Menu, FurnaceScreen::new);
        screen(BDMenus.Net_Magnet_Menu, MagnetScreen::new);
        screen(BDMenus.Net_Feeder_Menu, FeederScreen::new);
        screen(BDMenus.Net_Restocker_Menu, RestockerScreen::new);
        screen(BDMenus.Net_Stock_Emitter_Menu, StockEmitterScreen::new);
        screen(BDMenus.Xp_Exchange_Menu, XpExchangeScreen::new);
        screen(BDMenus.Net_Control_Menu, NetControlScreen::new);
        screen(BDMenus.Primary_Net_Switcher_Menu, PrimaryNetScreen::new);
        SCREENS.register(modBus);
    }

    // Look up screens by menu type registry name.
    private static <M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> void screen(
            RegistryObject<? extends MenuType<? extends M>> menu, MenuScreens.ScreenConstructor<M, U> constructor)
    {
        SCREENS.register(menu.getId().getPath(), () -> constructor);
    }
}
