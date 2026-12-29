package com.wintercogs.beyonddimensions.api.machine;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.Objects;

/**
 * A machine: its type and settings. The settings page, menu sync and configuration card operate on machines through this interface
 */
public interface Machine extends Configurable
{
    /**
     * Key for settings in the configuration
     */
    String SETTINGS = "settings";

    MachineType machineType();

    MachineSettings settings();

    /**
     * Replace and save settings: mark a block entity changed or write back to an item component
     */
    void setSettings(MachineSettings settings);

    /**
     * Whether this setting can be changed now
     */
    default boolean isSettingAvailable(MachineSetting<?> setting)
    {
        return true;
    }

    /**
     * Current setting value, or the machine type's default if none was saved
     */
    default <T> T setting(MachineSetting<T> setting)
    {
        MachineType.Entry<T> entry = machineType().entry(setting);
        return entry != null ? entry.valueIn(settings()) : settings().get(setting);
    }

    default <T> void setSetting(MachineSetting<T> setting, T value)
    {
        MachineSettings current = settings();
        MachineSettings next = current.with(setting, value);
        if (next != current)
            setSettings(next);
    }

    @Override
    default void exportConfig(CompoundTag config, HolderLookup.Provider registries)
    {
        config.put(SETTINGS, exportSettings(machineType(), settings()).toTag());
    }

    @Override
    default void applyConfig(CompoundTag config, HolderLookup.Provider registries)
    {
        MachineSettings next = applySettings(this, config);
        if (!next.equals(settings()))
            setSettings(next);
    }

    /**
     * Settings written to a configuration card: write the current value of each setting
     */
    static MachineSettings exportSettings(MachineType type, MachineSettings settings)
    {
        MachineSettings exported = MachineSettings.EMPTY;
        for (MachineType.Entry<?> entry : type.settings())
            exported = withCurrent(entry, settings, exported);
        return exported;
    }

    private static <T> MachineSettings withCurrent(MachineType.Entry<T> entry, MachineSettings from, MachineSettings into)
    {
        return into.with(entry.setting(), entry.valueIn(from));
    }

    /**
     * Merge currently editable and valid settings for this machine type from the configuration into machine's current settings
     */
    static MachineSettings applySettings(Machine machine, CompoundTag config)
    {
        MachineSettings next = machine.settings();
        if (!(config.get(SETTINGS) instanceof CompoundTag))
            return next;
        MachineSettings card = MachineSettings.fromTag(config.getCompoundOrEmpty(SETTINGS));
        for (MachineType.Entry<?> entry : machine.machineType().settings())
            next = copy(entry, card, next, machine);
        return next;
    }

    private static <T> MachineSettings copy(MachineType.Entry<T> entry, MachineSettings from, MachineSettings into, Machine machine)
    {
        MachineSetting<T> setting = entry.setting();
        if (!from.has(setting) || !machine.isSettingAvailable(setting))
            return into;
        T value = from.get(setting);
        return entry.accepts(value) && !Objects.equals(entry.valueIn(into), value) ? into.with(setting, value) : into;
    }
}
