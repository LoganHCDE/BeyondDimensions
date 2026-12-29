package com.wintercogs.beyonddimensions;

import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import com.wintercogs.beyonddimensions.common.menu.widget.StorageSort;
import com.wintercogs.beyonddimensions.config.ClientConfigRuntime;
import com.wintercogs.beyonddimensions.config.ServerConfigRuntime;
import com.wintercogs.beyonddimensions.integration.IntegrationSwitches;
import com.wintercogs.beyonddimensions.integration.OtherModIds;
import net.minecraft.resources.Identifier;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The startup config holds the integration switches, which need a game restart. The client config holds screen preferences and state.
 * The server config holds the game rules, which the loader sends to clients when they join. The common config is empty for now.
 */
public class Config
{

    public final Config.StartUpConfig startUpConfig = new Config.StartUpConfig();
    public final Config.ClientConfig clientConfig = new Config.ClientConfig();
    public final Config.CommonConfig commonConfig = new Config.CommonConfig();
    public final Config.ServerConfig serverConfig = new Config.ServerConfig();

    public static Config INSTANCE;

    private Config(FMLJavaModLoadingContext context)
    {
        // Forge has no startup config. IntegrationSwitches reads the file directly when loading mods; this only generates it.
        context.registerConfig(ModConfig.Type.COMMON, startUpConfig.spec, BDConstants.MODID + "-startup.toml");
        context.registerConfig(ModConfig.Type.CLIENT, clientConfig.spec);
        context.registerConfig(ModConfig.Type.COMMON, commonConfig.spec);
        context.registerConfig(ModConfig.Type.SERVER, serverConfig.spec);
        // Reloading fires when server configuration syncs to the client
        ModConfigEvent.Loading.getBus(context.getModBusGroup()).addListener(evt -> onLoaded(evt.getConfig()));
        ModConfigEvent.Reloading.getBus(context.getModBusGroup()).addListener(evt -> onLoaded(evt.getConfig()));
    }

    private void onLoaded(ModConfig config)
    {
        if (config.getSpec() == clientConfig.spec)
        {
            clientConfig.onLoaded();
        }
        if (config.getSpec() == commonConfig.spec)
        {
            commonConfig.onLoaded();
        }
        if (config.getSpec() == serverConfig.spec)
        {
            serverConfig.onLoaded();
        }
    }

    public static void register(FMLJavaModLoadingContext context)
    {
        INSTANCE = new Config(context);
    }

    public static class StartUpConfig
    {
        public final ForgeConfigSpec spec;

        public final ForgeConfigSpec.BooleanValue INTEGRATIONS_ENABLE_ALL;
        public final ForgeConfigSpec.ConfigValue<List<? extends String>> INTEGRATIONS_DISABLED_MODULES;
        public final Map<String, ForgeConfigSpec.BooleanValue> INTEGRATION_MODULES;

        public StartUpConfig()
        {
            ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

            builder.comment(
                    "Which mod integrations to load. Changes take effect after a game restart.",
                    "Note: some integrations register blocks, items or storage types. For those, client and server must use the same setting, and their content in existing worlds is not loaded while they are off."
            ).push(IntegrationSwitches.SECTION_INTEGRATIONS);

            INTEGRATIONS_ENABLE_ALL = builder
                    .comment("Main switch. When false, the next game start loads no integrations at all, including recipe viewers and accessory slots.")
                    .define(IntegrationSwitches.KEY_ENABLE_ALL, true);

            INTEGRATIONS_DISABLED_MODULES = builder
                    .comment("More integrations to turn off, by mod ID. This also works for integrations that addons register. \"*\" turns off all of them.")
                    .defineListAllowEmpty(
                            IntegrationSwitches.KEY_DISABLED_MODULES,
                            List.of(),
                            StartUpConfig::isValidModId
                    );

            builder.comment("One switch for each built-in integration. Integrations that depend on a disabled one are turned off with it.")
                    .push(IntegrationSwitches.SECTION_MODULES);
            Map<String, ForgeConfigSpec.BooleanValue> moduleSwitches = new LinkedHashMap<>();
            for (String modId : OtherModIds.ALL_MODULES)
            {
                moduleSwitches.put(modId, builder
                        .define(modId, true));
            }
            INTEGRATION_MODULES = Collections.unmodifiableMap(moduleSwitches);
            builder.pop();

            builder.pop();

            this.spec = builder.build();
        }

        private static boolean isValidModId(Object value)
        {
            return value instanceof String id && !id.isBlank();
        }
    }

    public static class ClientConfig
    {
        public final ForgeConfigSpec spec;

        public final ForgeConfigSpec.BooleanValue DISABLE_MULTI_NETWORK_SWITCHING;
        public final ForgeConfigSpec.BooleanValue SCREEN_TRANSITIONS;

        public final ForgeConfigSpec.EnumValue<StorageSort> STORAGE_SORT;
        public final ForgeConfigSpec.BooleanValue STORAGE_USE_SECONDARY_SORT;
        public final ForgeConfigSpec.EnumValue<StorageSort> STORAGE_SECONDARY_SORT;
        public final ForgeConfigSpec.BooleanValue STORAGE_REVERSE;
        public final ForgeConfigSpec.IntValue STORAGE_ROWS;
        public final ForgeConfigSpec.IntValue STORAGE_COLUMNS;
        public final ForgeConfigSpec.IntValue STORAGE_UI_SCALE;
        public final ForgeConfigSpec.IntValue STORAGE_AUTO_MIN_ROWS;
        public final ForgeConfigSpec.BooleanValue STORAGE_KEEP_SEARCH;
        public final ForgeConfigSpec.ConfigValue<String> STORAGE_SEARCH;
        public final ForgeConfigSpec.BooleanValue STORAGE_RIGHT_CLICK_MENU;
        public final ForgeConfigSpec.BooleanValue STORAGE_DROP_KEY;
        public final ForgeConfigSpec.ConfigValue<String> STORAGE_WORKBENCH;
        public final ForgeConfigSpec.BooleanValue STORAGE_WORKBENCH_SHOWN;

        public final ForgeConfigSpec.BooleanValue CRAFTING_RETURN_TO_STORAGE;
        public final ForgeConfigSpec.BooleanValue CRAFTING_KEEP_GRID;

        public ClientConfig()
        {
            ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

            DISABLE_MULTI_NETWORK_SWITCHING = builder
                    .comment("Turns off switching between several networks.")
                    .define("disable_multi_network_switching", false);

            builder.comment("How Beyond Dimensions screens look.").push("appearance");
            SCREEN_TRANSITIONS = builder
                    .comment("Play opening and closing animations of Beyond Dimensions screens. Takes effect the next time a screen opens.")
                    .define("screen_transitions", true);
            builder.pop();

            builder.comment("The storage screen. Changes made on that screen are saved here.").push("storage");
            STORAGE_SORT = builder
                    .comment("The main sort order.")
                    .defineEnum("sort", StorageSort.NAME);
            STORAGE_USE_SECONDARY_SORT = builder
                    .comment("Whether to use a second sort order.")
                    .define("use_secondary_sort", true);
            STORAGE_SECONDARY_SORT = builder
                    .comment("The second sort order, for entries that are equal in the main one.")
                    .defineEnum("secondary_sort", StorageSort.INSERTED_TIME);
            STORAGE_REVERSE = builder
                    .comment("Whether to reverse the order.")
                    .define("reverse", false);
            STORAGE_ROWS = builder
                    .comment("Preferred number of rows. The screen shows fewer when it is not tall enough.")
                    .defineInRange("rows", 5, 2, 99);
            STORAGE_COLUMNS = builder
                    .comment("Preferred number of columns. The screen shows fewer when it is not wide enough.")
                    .defineInRange("columns", 9, 9, 99);
            STORAGE_UI_SCALE = builder
                    .comment("UI scale of the storage screen only: 0 is automatic, -1 follows the game, and a positive number is a fixed scale.")
                    .defineInRange("ui_scale", 0, -1, 16);
            STORAGE_AUTO_MIN_ROWS = builder
                    .comment("The number of rows that automatic scaling tries to keep visible, at least 2. The scale is always a whole number of 1 or more.")
                    .defineInRange("auto_min_rows", 3, 2, 99);
            STORAGE_KEEP_SEARCH = builder
                    .comment("Whether to keep the search text after the screen closes.")
                    .define("keep_search", false);
            STORAGE_SEARCH = builder
                    .comment("The search text that was kept.")
                    .define("search", "");
            STORAGE_RIGHT_CLICK_MENU = builder
                    .comment("Right-clicking a stored resource with an empty cursor opens a menu to take an exact amount or add it to a category. When off, it takes half a stack as in vanilla.")
                    .define("right_click_menu", false);
            STORAGE_DROP_KEY = builder
                    .comment("Whether the drop key drops items from storage slots. With the vanilla whole-stack modifier it drops a stack.")
                    .define("drop_key", true);
            STORAGE_WORKBENCH = builder
                    .comment("The workbench shown in the work area. Choose it with the drop-down list at the top left of the work area.")
                    .define("workbench", "beyonddimensions:crafting");
            STORAGE_WORKBENCH_SHOWN = builder
                    .comment("Whether the work area is expanded.")
                    .define("workbench_shown", true);
            builder.pop();

            builder.comment("The crafting grid.").push("crafting");
            CRAFTING_RETURN_TO_STORAGE = builder
                    .comment("When the screen closes or the grid is cleared, items go back to storage first. When off, they go to the inventory first.")
                    .define("return_to_storage", false);
            CRAFTING_KEEP_GRID = builder
                    .comment("Whether items stay in the crafting grid after the screen closes. The server saves the grid for each player.")
                    .define("keep_grid", false);
            builder.pop();

            this.spec = builder.build();
        }

        public void onLoaded()
        {
            ClientConfigRuntime.disableMultiNetworkSwitching = DISABLE_MULTI_NETWORK_SWITCHING.get();
            ClientConfigRuntime.screenTransitions = SCREEN_TRANSITIONS.get();

            ClientConfigRuntime.storageSort = STORAGE_SORT.get();
            ClientConfigRuntime.storageUseSecondarySort = STORAGE_USE_SECONDARY_SORT.get();
            ClientConfigRuntime.storageSecondarySort = STORAGE_SECONDARY_SORT.get();
            ClientConfigRuntime.storageReverse = STORAGE_REVERSE.get();
            ClientConfigRuntime.storageRows = STORAGE_ROWS.get();
            ClientConfigRuntime.storageColumns = STORAGE_COLUMNS.get();
            ClientConfigRuntime.storageUiScale = STORAGE_UI_SCALE.get();
            ClientConfigRuntime.storageAutoMinRows = STORAGE_AUTO_MIN_ROWS.get();
            ClientConfigRuntime.storageKeepSearch = STORAGE_KEEP_SEARCH.get();
            ClientConfigRuntime.storageSearch = STORAGE_SEARCH.get();
            ClientConfigRuntime.storageRightClickMenu = STORAGE_RIGHT_CLICK_MENU.get();
            ClientConfigRuntime.storageDropKey = STORAGE_DROP_KEY.get();
            ClientConfigRuntime.storageWorkbench = STORAGE_WORKBENCH.get();
            ClientConfigRuntime.storageWorkbenchShown = STORAGE_WORKBENCH_SHOWN.get();

            ClientConfigRuntime.craftingReturnToStorage = CRAFTING_RETURN_TO_STORAGE.get();
            ClientConfigRuntime.craftingKeepGrid = CRAFTING_KEEP_GRID.get();

        }
    }

    public static class CommonConfig
    {
        public final ForgeConfigSpec spec;

        public CommonConfig()
        {
            ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

            this.spec = builder.build();
        }

        public void onLoaded()
        {
        }
    }

    public static class ServerConfig
    {
        public final ForgeConfigSpec spec;

        public final ForgeConfigSpec.BooleanValue INTERFACE_RECEIVE;
        public final ForgeConfigSpec.BooleanValue INTERFACE_OUTPUT;
        public final ForgeConfigSpec.BooleanValue INTERFACE_PUSH_OUT;
        public final ForgeConfigSpec.IntValue INTERFACE_CAPACITY;
        public final ForgeConfigSpec.ConfigValue<List<? extends String>> INTERFACE_BLOCKED_INPUT_TYPES;

        public final ForgeConfigSpec.LongValue FRAGMENT_TRANSFER_TIME;
        public final ForgeConfigSpec.IntValue CRYSTAL_GENERATE_TIME;

        public ServerConfig()
        {
            ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

            builder.comment("The Network Interface.").push("interface");
            INTERFACE_RECEIVE = builder
                    .comment("Whether Network Interfaces may send resources into the network.")
                    .define("receive", true);
            INTERFACE_OUTPUT = builder
                    .comment("Whether Network Interfaces may take marked resources from the network.")
                    .define("output", true);
            INTERFACE_PUSH_OUT = builder
                    .comment("Whether Network Interfaces may push their contents into nearby containers.")
                    .define("push_out", true);
            INTERFACE_CAPACITY = builder
                    .comment("How many slots of a Network Interface can be used.")
                    .comment("A change applies to interfaces that are placed or loaded afterwards. Players who are online get the new value when they rejoin.")
                    .comment("Note: change this only when you need to. A later version will replace this option, and existing worlds will keep working.")
                    .defineInRange("capacity", 27, 1, 27);
            INTERFACE_BLOCKED_INPUT_TYPES = builder
                    .comment("IDs of the resource types that Network Interfaces may not send into the network. An empty list allows all of them.")
                    .comment("Common resource type IDs:")
                    .comment("Items: beyonddimensions:stack_type/item")
                    .comment("Fluids: beyonddimensions:stack_type/fluid")
                    .comment("Energy: beyonddimensions:stack_type/energy")
                    .comment("Example, to block both fluids and energy: [\"beyonddimensions:stack_type/fluid\", \"beyonddimensions:stack_type/energy\"]")
                    .comment("To find other IDs, look at what getTypeId() returns in the matching IStackKey implementation, or at its static ID constant.")
                    .defineListAllowEmpty(
                            "blocked_input_types",
                            List.of(),
                            ServerConfig::isValidResourceLocation
                    );
            builder.pop();

            builder.comment("Space-time materials.").push("space_time");
            FRAGMENT_TRANSFER_TIME = builder
                    .comment("Time a fragment takes to convert, in seconds.")
                    .defineInRange("fragment_transfer_time", 3600L, 1L, Long.MAX_VALUE);
            CRYSTAL_GENERATE_TIME = builder
                    .comment("Time between generated crystals, in seconds. 0 turns generation off.")
                    .defineInRange("crystal_generate_time", 600, 0, Integer.MAX_VALUE);
            builder.pop();

            this.spec = builder.build();
        }

        public void onLoaded()
        {
            ServerConfigRuntime.interfaceReceive = INTERFACE_RECEIVE.get();
            ServerConfigRuntime.interfaceOutput = INTERFACE_OUTPUT.get();
            ServerConfigRuntime.interfacePushOut = INTERFACE_PUSH_OUT.get();
            ServerConfigRuntime.interfaceCapacity = INTERFACE_CAPACITY.get();
            ServerConfigRuntime.setInterfaceBlockedInputStackTypes(INTERFACE_BLOCKED_INPUT_TYPES.get());

            ServerConfigRuntime.fragmentTransferTime = FRAGMENT_TRANSFER_TIME.get();
            ServerConfigRuntime.crystalGenerateTime = CRYSTAL_GENERATE_TIME.get();
        }

        private static boolean isValidResourceLocation(Object value)
        {
            return value instanceof String id && Identifier.tryParse(id) != null;
        }
    }
}
