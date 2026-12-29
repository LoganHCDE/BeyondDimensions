package com.wintercogs.beyonddimensions.common.init;

import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.common.menu.*;
import com.wintercogs.beyonddimensions.platform.DeferredHolder;
import com.wintercogs.beyonddimensions.platform.DeferredRegister;
import com.wintercogs.beyonddimensions.platform.MenuTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;

public class BDMenus
{
    public static final DeferredRegister<MenuType<?>> MENU_TYPES = DeferredRegister.create(Registries.MENU, BDConstants.MODID);
    public static final DeferredHolder<MenuType<?>, MenuType<DimensionsNetMenu>> Dimensions_Net_Menu = MENU_TYPES.register("dimensions_net_menu", () -> MenuTypes.create(DimensionsNetMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<NetControlMenu>> Net_Control_Menu = MENU_TYPES.register("net_control_menu", () -> MenuTypes.create(NetControlMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<NetEnergyMenu>> Net_Energy_Menu = MENU_TYPES.register("net_energy_menu", () -> MenuTypes.create(NetEnergyMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<NetInterfaceBaseMenu>> Net_Interface_Menu = MENU_TYPES.register("net_interface_menu", () -> MenuTypes.create(NetInterfaceBaseMenu::fromNetwork));
    public static final DeferredHolder<MenuType<?>, MenuType<DimensionsNetTerminalMenu>> Dimensions_Net_Terminal_Menu = MENU_TYPES.register("dimensions_net_terminal_menu", () -> MenuTypes.create(DimensionsNetTerminalMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<NetPumpMenu>> Net_Pump_Menu = MENU_TYPES.register("net_pump_menu", () -> MenuTypes.create(NetPumpMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<NetHopperMenu>> Net_Hopper_Menu = MENU_TYPES.register("net_hopper_menu", () -> MenuTypes.create(NetHopperMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<NetFurnaceMenu>> Net_Furnace_Menu = MENU_TYPES.register("net_furnace_menu", () -> MenuTypes.create(NetFurnaceMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<NetMagnetMenu>> Net_Magnet_Menu = MENU_TYPES.register("net_magnet_menu", () -> MenuTypes.create(NetMagnetMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<NetFeederMenu>> Net_Feeder_Menu = MENU_TYPES.register("net_feeder_menu", () -> MenuTypes.create(NetFeederMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<NetRestockerMenu>> Net_Restocker_Menu = MENU_TYPES.register("net_restocker_menu", () -> MenuTypes.create(NetRestockerMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<NetStockEmitterMenu>> Net_Stock_Emitter_Menu = MENU_TYPES.register("net_stock_emitter_menu", () -> MenuTypes.create(NetStockEmitterMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<XpExchangeMenu>> Xp_Exchange_Menu = MENU_TYPES.register("xp_exchange_menu", () -> MenuTypes.create(XpExchangeMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<PrimaryNetSwitcherMenu>> Primary_Net_Switcher_Menu = MENU_TYPES.register("primary_net_switcher_menu", () -> MenuTypes.create(PrimaryNetSwitcherMenu::new));

    public static void register()
    {
        MENU_TYPES.register();
    }
}
