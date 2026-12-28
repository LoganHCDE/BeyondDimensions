package com.wintercogs.beyonddimensions.common.init;

import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.common.menu.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.registries.DeferredRegister;

public class BDMenus
{
    public static final DeferredRegister<MenuType<?>> MENU_TYPES = DeferredRegister.create(Registries.MENU, BDConstants.MODID);
    public static final RegistryObject<MenuType<DimensionsNetMenu>> Dimensions_Net_Menu = MENU_TYPES.register("dimensions_net_menu", () -> IForgeMenuType.create(DimensionsNetMenu::new));
    public static final RegistryObject<MenuType<NetControlMenu>> Net_Control_Menu = MENU_TYPES.register("net_control_menu", () -> IForgeMenuType.create(NetControlMenu::new));
    public static final RegistryObject<MenuType<NetEnergyMenu>> Net_Energy_Menu = MENU_TYPES.register("net_energy_menu", () -> IForgeMenuType.create(NetEnergyMenu::new));
    public static final RegistryObject<MenuType<NetInterfaceBaseMenu>> Net_Interface_Menu = MENU_TYPES.register("net_interface_menu", () -> IForgeMenuType.create(NetInterfaceBaseMenu::fromNetwork));
    public static final RegistryObject<MenuType<DimensionsNetTerminalMenu>> Dimensions_Net_Terminal_Menu = MENU_TYPES.register("dimensions_net_terminal_menu", () -> IForgeMenuType.create(DimensionsNetTerminalMenu::new));
    public static final RegistryObject<MenuType<NetPumpMenu>> Net_Pump_Menu = MENU_TYPES.register("net_pump_menu", () -> IForgeMenuType.create(NetPumpMenu::new));
    public static final RegistryObject<MenuType<NetHopperMenu>> Net_Hopper_Menu = MENU_TYPES.register("net_hopper_menu", () -> IForgeMenuType.create(NetHopperMenu::new));
    public static final RegistryObject<MenuType<NetFurnaceMenu>> Net_Furnace_Menu = MENU_TYPES.register("net_furnace_menu", () -> IForgeMenuType.create(NetFurnaceMenu::new));
    public static final RegistryObject<MenuType<NetMagnetMenu>> Net_Magnet_Menu = MENU_TYPES.register("net_magnet_menu", () -> IForgeMenuType.create(NetMagnetMenu::new));
    public static final RegistryObject<MenuType<NetFeederMenu>> Net_Feeder_Menu = MENU_TYPES.register("net_feeder_menu", () -> IForgeMenuType.create(NetFeederMenu::new));
    public static final RegistryObject<MenuType<NetRestockerMenu>> Net_Restocker_Menu = MENU_TYPES.register("net_restocker_menu", () -> IForgeMenuType.create(NetRestockerMenu::new));
    public static final RegistryObject<MenuType<NetStockEmitterMenu>> Net_Stock_Emitter_Menu = MENU_TYPES.register("net_stock_emitter_menu", () -> IForgeMenuType.create(NetStockEmitterMenu::new));
    public static final RegistryObject<MenuType<XpExchangeMenu>> Xp_Exchange_Menu = MENU_TYPES.register("xp_exchange_menu", () -> IForgeMenuType.create(XpExchangeMenu::new));
    public static final RegistryObject<MenuType<PrimaryNetSwitcherMenu>> Primary_Net_Switcher_Menu = MENU_TYPES.register("primary_net_switcher_menu", () -> IForgeMenuType.create(PrimaryNetSwitcherMenu::new));

    public static void register(BusGroup eventBus)
    {
        MENU_TYPES.register(eventBus);
    }
}
