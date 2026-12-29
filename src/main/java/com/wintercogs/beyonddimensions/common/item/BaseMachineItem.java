package com.wintercogs.beyonddimensions.common.item;

import com.wintercogs.beyonddimensions.api.machine.MachineItem;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.init.BDDataComponents;
import com.wintercogs.beyonddimensions.common.init.BDMachineSettings;
import com.wintercogs.beyonddimensions.common.machine.BaseMachine;
import com.wintercogs.beyonddimensions.common.machine.setting.RedStoneControlMode;
import com.wintercogs.beyonddimensions.util.LegacyItemData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Item machines: settings are stored on the item by machine type ({@link MachineItem}); filter slots and other slots are in ISTACK_SLOTS
 */
public abstract class BaseMachineItem extends NetedItem implements BaseMachine, MachineItem
{
    private static final String SLOTS = "slots";

    public BaseMachineItem(Properties properties)
    {
        super(properties);
    }

    @Override
    public void inventoryTick(@NotNull ItemStack stack, @NotNull ServerLevel level, @NotNull Entity entity, @Nullable EquipmentSlot slot)
    {
        super.inventoryTick(stack, level, entity, slot);

        checkComponents(stack);

        // Spectators pick up nothing and change nothing
        // A dead player loses what a worn device puts into the inventory
        if (level.isClientSide() || !entity.isAlive() || entity instanceof Player player && player.isSpectator()) return;

        // Also allow triggering every tick when getTicksPerWork is 0.
        if (getTicksPerWork(stack, level, entity, slot) <= 0)
            working(stack, level, entity, slot);
        else if (level.getGameTime() % getTicksPerWork(stack, level, entity, slot) == 0)
            working(stack, level, entity, slot);
    }

    /**
     * Add missing components; settings need not be added because unsaved settings use defaults
     */
    public void checkComponents(ItemStack stack)
    {
    }

    /**
     * Empty ISTACK_SLOTS with capacity slots
     */
    protected static void ensureSlots(ItemStack stack, int capacity)
    {
        if (!stack.has(BDDataComponents.ISTACK_SLOTS.get()))
            stack.set(BDDataComponents.ISTACK_SLOTS.get(), new ArrayList<>(Collections.nCopies(capacity, new KeyAmount(ItemStackKey.EMPTY, 0))));
    }

    /**
     * The configuration card also copies slots (filters and templates)
     */
    @Override
    public void exportConfig(ItemStack stack, CompoundTag config, HolderLookup.Provider registries)
    {
        MachineItem.super.exportConfig(stack, config, registries);
        List<KeyAmount> slots = stack.get(BDDataComponents.ISTACK_SLOTS.get());
        if (slots != null)
            KeyAmount.CODEC.listOf().encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), slots)
                    .result().ifPresent(tag -> {
                        config.put(SLOTS, tag);
                        LegacyItemData.markVersion(config, LegacyItemData.currentVersion());
                    });
    }

    @Override
    public void applyConfig(ItemStack stack, CompoundTag config, HolderLookup.Provider registries)
    {
        MachineItem.super.applyConfig(stack, config, registries);
        if (config.contains(SLOTS))
            KeyAmount.CODEC.listOf().parse(registries.createSerializationContext(NbtOps.INSTANCE), config.get(SLOTS))
                    .result().ifPresent(slots -> stack.set(BDDataComponents.ISTACK_SLOTS.get(), new ArrayList<>(slots)));
    }

    @Override
    public void workStart(@NotNull ItemStack stack, @NotNull ServerLevel level, @NotNull Entity entity, @Nullable EquipmentSlot slot)
    {
        BaseMachine.super.workStart(stack, level, entity, slot);
    }

    @Override
    public RedStoneControlMode getControlMode()
    {
        return RedStoneControlMode.IGNORE;
    }

    @Override
    public RedStoneControlMode getControlMode(ItemStack stack)
    {
        return settings(stack).get(BDMachineSettings.WORKING.get());
    }

    @Override
    public boolean hasRedStoneSignal()
    {
        return false;
    }

    @Override
    public int getStepTick()
    {
        return 0;
    }

    @Override
    public void setStepTick(int newTick)
    {

    }
}
