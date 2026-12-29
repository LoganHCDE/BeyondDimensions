package com.wintercogs.beyonddimensions.common.init;

import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.api.machine.MachineSetting;
import com.wintercogs.beyonddimensions.api.machine.SettingEditor;
import com.wintercogs.beyonddimensions.api.registry.BDRegistries;
import com.wintercogs.beyonddimensions.common.machine.MachineSides;
import com.wintercogs.beyonddimensions.common.machine.RelativeSide;
import com.wintercogs.beyonddimensions.common.machine.setting.*;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.Tag;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.wintercogs.beyonddimensions.api.machine.MachineSetting.lowercase;

/**
 * BD machine settings; addon machines can also use them directly
 */
public final class BDMachineSettings
{
    public static final DeferredRegister<MachineSetting<?>> SETTINGS = DeferredRegister.create(BDRegistries.MACHINE_SETTING_KEY, BDConstants.MODID);

    private static final String MACHINE = "ui.beyonddimensions.machine.";
    private static final String SIDE = "ui.beyonddimensions.side.";
    private static final List<String> RANGE_NAMES = List.of("lowest", "low", "mid", "high", "highest", "chunk");

    /**
     * Redstone control for block machines
     */
    public static final DeferredHolder<MachineSetting<?>, MachineSetting<RedStoneControlMode>> REDSTONE = SETTINGS.register("redstone",
            () -> MachineSetting.enumeration(RedStoneControlMode.class, RedStoneControlMode.IGNORE)
                    .label(MACHINE + "redstone")
                    .editor(SettingEditor.buttons(List.of(RedStoneControlMode.values()), mode -> MACHINE + "redstone." + lowercase(mode)))
                    .legacyKey("control_mode")
                    .build());

    /**
     * Master switch for item machines: items cannot sense redstone, so they only work or stop
     */
    public static final DeferredHolder<MachineSetting<?>, MachineSetting<RedStoneControlMode>> WORKING = SETTINGS.register("working",
            () -> MachineSetting.enumeration(RedStoneControlMode.class, RedStoneControlMode.IGNORE)
                    .label(MACHINE + "working")
                    .editor(SettingEditor.toggle(RedStoneControlMode.IGNORE, RedStoneControlMode.NOT_WORKING))
                    .legacyComponent(BDDataComponents.CONTROL_MODE)
                    .build());

    /**
     * Whether to push contents to adjacent containers
     */
    public static final DeferredHolder<MachineSetting<?>, MachineSetting<PopMode>> POP = SETTINGS.register("pop",
            () -> MachineSetting.enumeration(PopMode.class, PopMode.STOP)
                    .label(MACHINE + "pop")
                    .editor(SettingEditor.toggle(PopMode.OPEN, PopMode.STOP))
                    .legacyKey("pop_mode")
                    .legacyKey("popMode")
                    // Earlier versions saved this as a boolean.
                    .legacy(tag -> tag.get("popMode") instanceof ByteTag
                            ? Optional.of(tag.getBooleanOr("popMode", false) ? PopMode.OPEN : PopMode.STOP)
                            : Optional.empty())
                    .build());

    /**
     * Match by item type without comparing components
     */
    public static final DeferredHolder<MachineSetting<?>, MachineSetting<FuzzyMode>> FUZZY = SETTINGS.register("fuzzy",
            () -> MachineSetting.enumeration(FuzzyMode.class, FuzzyMode.DISABLE)
                    .label(MACHINE + "fuzzy")
                    .hint(MACHINE + "fuzzy.hint")
                    .editor(SettingEditor.toggle(FuzzyMode.ENABLE, FuzzyMode.DISABLE))
                    .legacyKey("fuzzy_mode")
                    .legacyComponent(BDDataComponents.FUZZY_MODE)
                    .build());

    /**
     * Whether filter slots match by type without comparing components; enabled by default because filter slots have always matched this way
     */
    public static final DeferredHolder<MachineSetting<?>, MachineSetting<FuzzyMode>> FILTER_FUZZY = SETTINGS.register("filter_fuzzy",
            () -> MachineSetting.enumeration(FuzzyMode.class, FuzzyMode.ENABLE)
                    .label(MACHINE + "fuzzy")
                    .hint(MACHINE + "fuzzy.hint")
                    .editor(SettingEditor.toggle(FuzzyMode.ENABLE, FuzzyMode.DISABLE))
                    .build());

    /**
     * Filter slot mode: ignore, allowlist, or denylist
     */
    public static final DeferredHolder<MachineSetting<?>, MachineSetting<FilterMode>> FILTER = SETTINGS.register("filter",
            () -> MachineSetting.enumeration(FilterMode.class, FilterMode.BLACK)
                    .label(MACHINE + "filter")
                    .editor(SettingEditor.buttons(List.of(FilterMode.values()), mode -> MACHINE + "filter." + lowercase(mode)))
                    .legacyKey("filter_type")
                    .legacyComponent(BDDataComponents.FILTER_MODE)
                    .build());

    /**
     * Whether to store products in the dimensional network (items that do not match templates for the restocker)
     */
    public static final DeferredHolder<MachineSetting<?>, MachineSetting<ReceiveMode>> RECEIVE = SETTINGS.register("receive",
            () -> MachineSetting.enumeration(ReceiveMode.class, ReceiveMode.STOP)
                    .label("ui.beyonddimensions.furnace.receive")
                    .hint("ui.beyonddimensions.furnace.receive.hint")
                    .editor(SettingEditor.toggle(ReceiveMode.OPEN, ReceiveMode.STOP))
                    .legacyKey("receive_mode")
                    .legacyComponent(BDDataComponents.RECEIVE_MODE)
                    .build());

    /**
     * Whether to distribute ingredients evenly across columns
     */
    public static final DeferredHolder<MachineSetting<?>, MachineSetting<AutoSortMode>> SORT = SETTINGS.register("sort",
            () -> MachineSetting.enumeration(AutoSortMode.class, AutoSortMode.STOP)
                    .label("ui.beyonddimensions.furnace.sorting")
                    .hint("ui.beyonddimensions.furnace.sorting.hint")
                    .editor(SettingEditor.toggle(AutoSortMode.OPEN, AutoSortMode.STOP))
                    .legacyKey("sort_mode")
                    .build());

    public static final DeferredHolder<MachineSetting<?>, MachineSetting<HopperItemMode>> COLLECT_ITEMS = SETTINGS.register("collect_items",
            () -> MachineSetting.enumeration(HopperItemMode.class, HopperItemMode.ALLOW)
                    .label(MACHINE + "collect.items")
                    .editor(SettingEditor.chip(HopperItemMode.ALLOW, HopperItemMode.DENY, MACHINE + "collect.items.short"))
                    .legacyKey("hopper_item_model")
                    .legacyComponent(BDDataComponents.HOPPER_ITEM_MODE)
                    .build());

    public static final DeferredHolder<MachineSetting<?>, MachineSetting<HopperXpMode>> COLLECT_EXPERIENCE = SETTINGS.register("collect_experience",
            () -> MachineSetting.enumeration(HopperXpMode.class, HopperXpMode.DENY)
                    .label(MACHINE + "collect.experience")
                    .editor(SettingEditor.chip(HopperXpMode.ALLOW, HopperXpMode.DENY, MACHINE + "collect.experience.short"))
                    .legacyKey("hopper_xp_mode")
                    .legacyComponent(BDDataComponents.HOPPER_XP_MODE)
                    .build());

    public static final DeferredHolder<MachineSetting<?>, MachineSetting<HopperFluidMode>> COLLECT_FLUIDS = SETTINGS.register("collect_fluids",
            () -> MachineSetting.enumeration(HopperFluidMode.class, HopperFluidMode.DENY)
                    .label(MACHINE + "collect.fluids")
                    .editor(SettingEditor.chip(HopperFluidMode.ALLOW, HopperFluidMode.DENY, MACHINE + "collect.fluids.short"))
                    .legacyKey("hopper_fluid_mode")
                    .legacyComponent(BDDataComponents.HOPPER_FLUID_MODE)
                    .build());

    public static final DeferredHolder<MachineSetting<?>, MachineSetting<HopperNBTMode>> COLLECT_COMPONENTS = SETTINGS.register("collect_components",
            () -> MachineSetting.enumeration(HopperNBTMode.class, HopperNBTMode.DENY)
                    .label(MACHINE + "collect.components")
                    .hint(MACHINE + "collect.components.hint")
                    .editor(SettingEditor.toggle(HopperNBTMode.ALLOW, HopperNBTMode.DENY))
                    .legacyKey("hopper_nbt_mode")
                    .legacyComponent(BDDataComponents.HOPPER_NBT_MODE)
                    .build());

    /**
     * Collection range; actual ranges differ by machine and the machine type supplies option descriptions
     */
    public static final DeferredHolder<MachineSetting<?>, MachineSetting<HopperRangeMode>> RANGE = SETTINGS.register("range",
            () -> MachineSetting.enumeration(HopperRangeMode.class, HopperRangeMode.RADIUS_MID)
                    .label(MACHINE + "range")
                    .editor(SettingEditor.cycle(List.of(HopperRangeMode.values()), mode -> MACHINE + "range." + rangeName(mode)))
                    .legacyKey("hopper_range_mode")
                    .legacyComponent(BDDataComponents.HOPPER_RANGE_MODE)
                    .build());

    /**
     * When the feeder feeds
     */
    public static final DeferredHolder<MachineSetting<?>, MachineSetting<FeederMode>> FEEDING = SETTINGS.register("feeding",
            () -> MachineSetting.enumeration(FeederMode.class, FeederMode.NORMAL)
                    .label("ui.beyonddimensions.feeder.mode")
                    .editor(SettingEditor.cycle(List.of(FeederMode.values()), mode -> "ui.beyonddimensions.feeder.mode." + lowercase(mode))
                            .withHints(mode -> "ui.beyonddimensions.feeder.mode." + lowercase(mode) + ".hint"))
                    .legacyComponent(BDDataComponents.FEEDER_MODE)
                    .build());

    /**
     * Destination for items collected by the magnet; defaults to network only, preserving the destination of old magnets
     */
    public static final DeferredHolder<MachineSetting<?>, MachineSetting<PickupTarget>> PICKUP_TARGET = SETTINGS.register("pickup_target",
            () -> MachineSetting.enumeration(PickupTarget.class, PickupTarget.NETWORK_ONLY)
                    .label(MACHINE + "pickup_target")
                    .editor(SettingEditor.cycle(List.of(PickupTarget.values()), target -> MACHINE + "pickup_target." + lowercase(target))
                            .withHints(target -> MACHINE + "pickup_target." + lowercase(target) + ".hint"))
                    .build());

    /**
     * Stock Emitter signal condition
     */
    public static final DeferredHolder<MachineSetting<?>, MachineSetting<EmitMode>> EMIT = SETTINGS.register("emit",
            () -> MachineSetting.enumeration(EmitMode.class, EmitMode.AT_LEAST)
                    .label("ui.beyonddimensions.emitter.mode")
                    .editor(SettingEditor.buttons(List.of(EmitMode.values()), mode -> "ui.beyonddimensions.emitter.mode." + lowercase(mode)))
                    .build());

    /**
     * Input and output for each of the six sides relative to the front; see {@link MachineSides}
     */
    private static final Map<RelativeSide, DeferredHolder<MachineSetting<?>, MachineSetting<SideMode>>> SIDES = new EnumMap<>(RelativeSide.class);

    static
    {
        for (RelativeSide side : RelativeSide.values())
            SIDES.put(side, SETTINGS.register("side_" + lowercase(side), () -> sideSetting(side)));
    }

    private BDMachineSettings()
    {
    }

    /**
     * Input and output of side relative to the front. When a machine type lists all six sides, the settings page combines them into a diagram with a cycling cell for each side.
     */
    public static DeferredHolder<MachineSetting<?>, MachineSetting<SideMode>> side(RelativeSide side)
    {
        return SIDES.get(side);
    }

    private static MachineSetting<SideMode> sideSetting(RelativeSide side)
    {
        return MachineSetting.enumeration(SideMode.class, SideMode.BOTH)
                .label(SIDE + lowercase(side))
                .editor(SettingEditor.cycle(List.of(SideMode.values()), mode -> SIDE + "mode." + lowercase(mode)))
                .build();
    }

    /**
     * Collection range format in language keys
     */
    public static String rangeName(HopperRangeMode mode)
    {
        return RANGE_NAMES.get(mode.ordinal());
    }

    public static void register(IEventBus modBus)
    {
        SETTINGS.register(modBus);
    }
}
