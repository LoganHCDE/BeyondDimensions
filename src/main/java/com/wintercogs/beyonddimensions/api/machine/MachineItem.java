package com.wintercogs.beyonddimensions.api.machine;

import com.wintercogs.beyonddimensions.common.init.BDDataComponents;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/**
 * Item machine: settings are stored on the item stack in the {@link BDDataComponents#MACHINE_SETTINGS} component.
 * Use {@link #machine} to obtain the corresponding {@link Machine}
 */
public interface MachineItem
{
    MachineType machineType();

    /**
     * Stack settings. Older items stored each setting in a separate component; read those if the new component is absent
     */
    default MachineSettings settings(ItemStack stack)
    {
        MachineSettings settings = stack.get(BDDataComponents.MACHINE_SETTINGS.get());
        if (settings != null)
            return settings;
        MachineSettings legacy = MachineSettings.EMPTY;
        for (MachineType.Entry<?> entry : machineType().settings())
            legacy = readLegacy(entry.setting(), stack, legacy);
        return legacy;
    }

    /**
     * Write back to the stack and remove old setting components for this machine type
     */
    default void setSettings(ItemStack stack, MachineSettings settings)
    {
        stack.set(BDDataComponents.MACHINE_SETTINGS.get(), settings);
        for (MachineType.Entry<?> entry : machineType().settings())
            for (DataComponentType<?> legacy : entry.setting().legacyComponents())
                stack.remove(legacy);
    }

    default boolean isSettingAvailable(ItemStack stack, MachineSetting<?> setting)
    {
        return true;
    }

    default void exportConfig(ItemStack stack, CompoundTag config, HolderLookup.Provider registries)
    {
        config.put(Machine.SETTINGS, Machine.exportSettings(machineType(), settings(stack)).toTag());
    }

    default void applyConfig(ItemStack stack, CompoundTag config, HolderLookup.Provider registries)
    {
        Machine machine = machine(stack);
        MachineSettings next = Machine.applySettings(machine, config);
        if (!next.equals(settings(stack)))
            setSettings(stack, next);
    }

    /**
     * This stack as a machine
     */
    default Machine machine(ItemStack stack)
    {
        return new StackMachine(this, stack);
    }

    private static <T> MachineSettings readLegacy(MachineSetting<T> setting, ItemStack stack, MachineSettings into)
    {
        return setting.readLegacy(stack).map(value -> into.with(setting, value)).orElse(into);
    }

    /**
     * Item stack as a machine: reads and writes act directly on the stack
     */
    record StackMachine(MachineItem item, ItemStack stack) implements Machine
    {
        @Override
        public MachineType machineType()
        {
            return item.machineType();
        }

        @Override
        public MachineSettings settings()
        {
            return item.settings(stack);
        }

        @Override
        public void setSettings(MachineSettings settings)
        {
            item.setSettings(stack, settings);
        }

        @Override
        public boolean isSettingAvailable(MachineSetting<?> setting)
        {
            return item.isSettingAvailable(stack, setting);
        }

        @Override
        public void exportConfig(CompoundTag config, HolderLookup.Provider registries)
        {
            item.exportConfig(stack, config, registries);
        }

        @Override
        public void applyConfig(CompoundTag config, HolderLookup.Provider registries)
        {
            item.applyConfig(stack, config, registries);
        }
    }
}
