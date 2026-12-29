package com.wintercogs.beyonddimensions.common.init;

import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.api.machine.MachineType;
import com.wintercogs.beyonddimensions.api.machine.SettingEditor;
import com.wintercogs.beyonddimensions.api.registry.BDRegistries;
import com.wintercogs.beyonddimensions.common.machine.RelativeSide;
import com.wintercogs.beyonddimensions.common.machine.setting.HopperRangeMode;
import com.wintercogs.beyonddimensions.common.machine.setting.SideMode;
import net.minecraft.world.level.ItemLike;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * BD machine types; the settings page is generated in the order listed here
 */
public final class BDMachineTypes
{
    public static final DeferredRegister<MachineType> TYPES = DeferredRegister.create(BDRegistries.MACHINE_TYPE_KEY, BDConstants.MODID);

    public static final DeferredHolder<MachineType, MachineType> NET_INTERFACE = TYPES.register("net_interface",
            () -> withSides(MachineType.builder(BDBlocks.NET_INTERFACE), "ui.beyonddimensions.interface.pop.hint")
                    .setting(BDMachineSettings.REDSTONE)
                    .setting(BDMachineSettings.FUZZY)
                    .build());

    public static final DeferredHolder<MachineType, MachineType> NET_HOPPER = TYPES.register("net_hopper",
            () -> MachineType.builder(BDBlocks.NET_HOPPER_BLOCK)
                    .section("ui.beyonddimensions.machine.section.collect")
                    .setting(BDMachineSettings.REDSTONE)
                    .setting(BDMachineSettings.COLLECT_ITEMS)
                    .setting(BDMachineSettings.COLLECT_EXPERIENCE)
                    .setting(BDMachineSettings.COLLECT_FLUIDS)
                    .setting(BDMachineSettings.RANGE, entry -> entry.editor(rangeHints("hopper")))
                    .section("ui.beyonddimensions.machine.section.filter")
                    .setting(BDMachineSettings.FILTER)
                    .setting(BDMachineSettings.FILTER_FUZZY)
                    .setting(BDMachineSettings.COLLECT_COMPONENTS, entry -> entry.label("ui.beyonddimensions.machine.collect.components.short"))
                    .build());

    public static final DeferredHolder<MachineType, MachineType> NET_PUMP = TYPES.register("net_pump",
            () -> withFaces(MachineType.builder(BDBlocks.NET_PUMP_BLOCK), BDMachineTypes::pumpFace)
                    .setting(BDMachineSettings.FILTER)
                    .setting(BDMachineSettings.FILTER_FUZZY)
                    .setting(BDMachineSettings.REDSTONE)
                    .build());

    public static final DeferredHolder<MachineType, MachineType> NET_ENERGY_PATHWAY = TYPES.register("net_energy_pathway",
            () -> withSides(MachineType.builder(BDBlocks.NET_ENERGY_PATHWAY), "ui.beyonddimensions.energy.pop.hint")
                    .setting(BDMachineSettings.REDSTONE)
                    .build());

    public static final DeferredHolder<MachineType, MachineType> NET_FURNACE = TYPES.register("net_furnace",
            () -> furnace(BDBlocks.NET_FURNACE_BLOCK));

    public static final DeferredHolder<MachineType, MachineType> NET_BLAST_FURNACE = TYPES.register("net_blast_furnace",
            () -> furnace(BDBlocks.NET_BLAST_FURNACE_BLOCK));

    public static final DeferredHolder<MachineType, MachineType> NET_SMOKER = TYPES.register("net_smoker",
            () -> furnace(BDBlocks.NET_SMOKER_BLOCK));

    public static final DeferredHolder<MachineType, MachineType> NET_STOCK_EMITTER = TYPES.register("net_stock_emitter",
            () -> MachineType.builder(BDBlocks.NET_STOCK_EMITTER)
                    .setting(BDMachineSettings.EMIT)
                    .setting(BDMachineSettings.FUZZY)
                    .build());

    public static final DeferredHolder<MachineType, MachineType> NET_MAGNET = TYPES.register("net_magnet",
            () -> MachineType.builder(BDItems.NET_MAGNET_ITEM)
                    .section("ui.beyonddimensions.machine.section.collect")
                    .setting(BDMachineSettings.WORKING)
                    .setting(BDMachineSettings.COLLECT_ITEMS)
                    .setting(BDMachineSettings.COLLECT_EXPERIENCE)
                    .setting(BDMachineSettings.COLLECT_FLUIDS)
                    .setting(BDMachineSettings.RANGE, entry -> entry.editor(rangeHints("magnet")))
                    .section("ui.beyonddimensions.machine.section.filter")
                    .setting(BDMachineSettings.FILTER)
                    .setting(BDMachineSettings.FILTER_FUZZY)
                    .setting(BDMachineSettings.COLLECT_COMPONENTS, entry -> entry.label("ui.beyonddimensions.machine.collect.components.short"))
                    .section("ui.beyonddimensions.machine.section.destination")
                    .setting(BDMachineSettings.PICKUP_TARGET)
                    .build());

    public static final DeferredHolder<MachineType, MachineType> NET_FEEDER = TYPES.register("net_feeder",
            () -> MachineType.builder(BDItems.NET_FEEDER_ITEM)
                    .setting(BDMachineSettings.WORKING)
                    .setting(BDMachineSettings.FEEDING)
                    .build());

    public static final DeferredHolder<MachineType, MachineType> NET_RESTOCKER = TYPES.register("net_restocker",
            () -> MachineType.builder(BDItems.NET_RESTOCKER_ITEM)
                    .setting(BDMachineSettings.WORKING)
                    .setting(BDMachineSettings.FUZZY)
                    .setting(BDMachineSettings.RECEIVE, entry -> entry.label("ui.beyonddimensions.restocker.recycle")
                            .hint("ui.beyonddimensions.restocker.recycle.hint"))
                    .build());

    private BDMachineTypes()
    {
    }

    private static MachineType furnace(Supplier<? extends ItemLike> block)
    {
        return withSides(MachineType.builder(block), "ui.beyonddimensions.furnace.pop.hint")
                .setting(BDMachineSettings.RECEIVE)
                .setting(BDMachineSettings.SORT)
                .setting(BDMachineSettings.REDSTONE)
                .build();
    }

    // Input and output for six sides. Each machine declares these first, placing side configuration at the top of the settings page.
    private static MachineType.Builder withFaces(MachineType.Builder builder, UnaryOperator<MachineType.EntryBuilder<SideMode>> face)
    {
        for (RelativeSide side : RelativeSide.values())
            builder.setting(BDMachineSettings.side(side), face);
        return builder;
    }

    // Six sides and active ejection; popHint explains what this machine type ejects.
    private static MachineType.Builder withSides(MachineType.Builder builder, String popHint)
    {
        return withFaces(builder, UnaryOperator.identity()).setting(BDMachineSettings.POP, entry -> entry.hint(popHint));
    }

    // The Network Pump extracts only from input sides. Each side can only be input or disabled; all six default to input.
    private static MachineType.EntryBuilder<SideMode> pumpFace(MachineType.EntryBuilder<SideMode> entry)
    {
        return entry.defaultValue(SideMode.INPUT).editor(base -> ((SettingEditor.Choice<SideMode>) base).withOptions(List.of(SideMode.INPUT, SideMode.NONE)));
    }

    // Actual collection ranges differ by machine; option descriptions are supplied per machine.
    private static UnaryOperator<SettingEditor<HopperRangeMode>> rangeHints(String machine)
    {
        return base -> ((SettingEditor.Choice<HopperRangeMode>) base)
                .withHints(mode -> "ui.beyonddimensions.machine.range." + machine + "." + BDMachineSettings.rangeName(mode));
    }

    public static void register(IEventBus modBus)
    {
        TYPES.register(modBus);
    }
}
