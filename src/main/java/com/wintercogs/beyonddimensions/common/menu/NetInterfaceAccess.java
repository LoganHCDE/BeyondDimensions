package com.wintercogs.beyonddimensions.common.menu;

import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.machine.Machine;
import com.wintercogs.beyonddimensions.api.machine.MachineSetting;
import com.wintercogs.beyonddimensions.api.machine.MachineType;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.StackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.common.init.BDMachineSettings;
import com.wintercogs.beyonddimensions.common.init.BDMachineTypes;
import com.wintercogs.beyonddimensions.common.machine.MachineSides;
import com.wintercogs.beyonddimensions.common.machine.setting.FuzzyMode;
import com.wintercogs.beyonddimensions.common.machine.setting.PopMode;
import com.wintercogs.beyonddimensions.common.machine.setting.RedStoneControlMode;
import com.wintercogs.beyonddimensions.config.ServerConfigRuntime;
import com.wintercogs.beyonddimensions.util.ResourceTransfer;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * Network Interface: the block and interfaces in Create moving structures
 */
public interface NetInterfaceAccess extends Machine
{
    String FLAGS = "flags";

    StackHandler getStackHandler();

    StackHandler getFakeStackHandler();

    @Override
    default MachineType machineType()
    {
        return BDMachineTypes.NET_INTERFACE.get();
    }

    default PopMode getPopMode()
    {
        return setting(BDMachineSettings.POP.get());
    }

    default void setPopMode(PopMode popMode)
    {
        setSetting(BDMachineSettings.POP.get(), popMode);
    }

    default FuzzyMode getFuzzyMode()
    {
        return setting(BDMachineSettings.FUZZY.get());
    }

    default void setFuzzyMode(FuzzyMode fuzzyMode)
    {
        setSetting(BDMachineSettings.FUZZY.get(), fuzzyMode);
    }

    default RedStoneControlMode getControlMode()
    {
        return setting(BDMachineSettings.REDSTONE.get());
    }

    default void setControlMode(RedStoneControlMode controlMode)
    {
        setSetting(BDMachineSettings.REDSTONE.get(), controlMode);
    }

    /**
     * Whether side configuration and active ejection can be changed; interfaces in moving structures have no fixed neighbors and cannot be changed
     */
    default boolean canConfigureSides()
    {
        return true;
    }

    @Override
    default boolean isSettingAvailable(MachineSetting<?> setting)
    {
        return canConfigureSides() || !MachineSides.isSideSetting(machineType(), setting);
    }

    @Override
    default void exportConfig(CompoundTag config, HolderLookup.Provider registries)
    {
        Machine.super.exportConfig(config, registries);
        config.put(FLAGS, getFakeStackHandler().serializeNBT(registries));
    }

    @Override
    default void applyConfig(CompoundTag config, HolderLookup.Provider registries)
    {
        Machine.super.applyConfig(config, registries);
        if (config.get(FLAGS) instanceof CompoundTag)
            getFakeStackHandler().deserializeNBT(registries, config.getCompoundOrEmpty(FLAGS));
        onMenuDataChanged();
    }

    boolean isMenuValid();

    void onMenuDataChanged();

    static boolean transferToNet(DimensionsNet net, StackHandler stackHandler, StackHandler fakeStackHandler, int slotCount, FuzzyMode fuzzyMode, BooleanSupplier removed)
    {
        if (net == null) return false;
        // Apply configured resource type restrictions to the resource that finally enters the network, including resources produced by conversion rules.
        Predicate<IStackKey<?>> admits = ServerConfigRuntime.hasInterfaceInputTypeRestrictions()
                ? key -> !ServerConfigRuntime.isInterfaceInputTypeBlocked(key.getTypeId())
                : null;
        boolean changed = false;
        for (int i = 0; i < slotCount; i++)
        {
            KeyAmount flag = fakeStackHandler.getStackBySlot(i);
            if (matchesFlag(flag, stackHandler.getStackBySlot(i), fuzzyMode))
                continue;

            KeyAmount stack = stackHandler.getStackBySlot(i);
            if (stack.isEmpty())
                continue;
            UnifiedStorage storage = net.getUnifiedStorage();
            int slot = i;
            KeyAmount moved = ResourceTransfer.move(stack.key(), stack.amount(),
                    (key, amount, simulate) -> stackHandler.extract(slot, amount, simulate),
                    (key, amount) -> storage.putBack(key, removed.getAsBoolean() ? amount : stackHandler.insert(slot, key, amount, false).amount()),
                    offer -> offer.amount() - storage.insert(offer.key(), offer.amount(), true, admits).amount(),
                    taken -> storage.insert(taken.key(), taken.amount(), false, admits).amount());
            changed |= !moved.isEmpty();
        }
        return changed;
    }

    // Whether the slot holds what its flag asks for; with fuzzy matching every variant counts
    private static boolean matchesFlag(KeyAmount flag, KeyAmount stack, FuzzyMode fuzzyMode)
    {
        if (flag.isEmpty() || stack.isEmpty())
            return false;
        return fuzzyMode == FuzzyMode.ENABLE ? flag.key().isSame(stack.key()) : flag.key().isSameTypeSameComponents(stack.key());
    }

    static boolean transferFromNet(DimensionsNet net, StackHandler stackHandler, StackHandler fakeStackHandler, int slotCount, FuzzyMode fuzzyMode, BooleanSupplier removed)
    {
        if (net == null) return false;
        boolean changed = false;
        for (int i = 0; i < slotCount; i++)
        {
            KeyAmount flag = fakeStackHandler.getStackBySlot(i);
            if (flag.isEmpty()) continue;

            KeyAmount current = stackHandler.getStackBySlot(i);
            if (!current.isEmpty() && !matchesFlag(flag, current, fuzzyMode))
                continue;

            long currentAmount = current.isEmpty() ? 0 : current.amount();
            IStackKey<?> wanted = current.isEmpty() ? flag.key() : current.key();
            long missing = wanted.getVanillaMaxStackSize() - currentAmount;
            if (missing <= 0) continue;
            int slot = i;
            // A populated slot only receives the same resource; choose variants by fuzzy matching only for an empty slot.
            KeyAmount moved = net.getUnifiedStorage().extractInto(wanted, missing, current.isEmpty() && fuzzyMode == FuzzyMode.ENABLE,
                    offer -> removed.getAsBoolean() ? 0L : offer.amount() - stackHandler.insert(slot, offer.key(), offer.amount(), true).amount(),
                    // A storage rule may break the machine while the network hands out the resource; it then goes back to the network.
                    taken -> removed.getAsBoolean() ? taken.amount() : stackHandler.insert(slot, taken.key(), taken.amount(), false).amount());
            changed |= !moved.isEmpty();
        }
        return changed;
    }
}
