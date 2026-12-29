package com.wintercogs.beyonddimensions.common.machine;

import net.minecraft.server.level.ServerLevel;
import com.wintercogs.beyonddimensions.common.machine.setting.RedStoneControlMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.Nullable;

// Overrides for item machines are optional.
// Overrides for block machines are required.
public interface BaseMachine extends IMachine
{
    // working should be called once per tick.
    @Override
    default void working()
    {
        if (shouldWork())
        {
            workStart();
            workContent();
            workEnd();
        }
    }

    @Override
    default void working(@NotNull ItemStack stack, @NotNull ServerLevel level, @NotNull Entity entity, @Nullable EquipmentSlot slot)
    {
        if (shouldWork(stack, level, entity, slot))
        {
            workStart(stack, level, entity, slot);
            workContent(stack, level, entity, slot);
            workEnd(stack, level, entity, slot);
        }
    }

    // Subclasses must combine their result with the parent's using AND unless the parent behavior is definitely unnecessary.
    @Override
    default boolean shouldWork()
    {
        // Increment step time before checking so the value represents the current tick.
        setStepTick(getStepTick() + 1); // Increment step time by 1.

        // Also allow triggering every tick when getTicksPerWork is 0.
        if (getStepTick() >= getTicksPerWork())
        {
            setStepTick(0); // Reset step time.
            RedStoneControlMode controlMode = getControlMode();
            if (controlMode == null)
                return true;
            switch (controlMode)
            {
                case IGNORE ->
                {
                    return true;
                }
                case NOT_WORKING ->
                {
                    return false;
                }
                case POWERED ->
                {
                    return hasRedStoneSignal();
                }
                case UNPOWERED ->
                {
                    return !hasRedStoneSignal();
                }
            }
            return false;
        }
        return false;
    }

    // Item shouldWork must handle step time itself.
    @Override
    default boolean shouldWork(@NotNull ItemStack stack, @NotNull ServerLevel level, @NotNull Entity entity, @Nullable EquipmentSlot slot)
    {
        RedStoneControlMode controlMode = getControlMode(stack);
        if (controlMode == null) // Prevent errors in the initial state.
            return true;
        switch (controlMode)
        {
            case IGNORE ->
            {
                return true;
            }
            case NOT_WORKING ->
            {
                return false;
            }
            case POWERED ->
            {
                return false;
            }
            case UNPOWERED ->
            {
                return true;
            }
        }
        return false;
    }

    RedStoneControlMode getControlMode();

    default RedStoneControlMode getControlMode(ItemStack stack)
    {
        return RedStoneControlMode.IGNORE;
    }

    boolean hasRedStoneSignal();

    default int getTicksPerWork()
    {
        return 0;
    }

    default int getTicksPerWork(@NotNull ItemStack stack, @NotNull ServerLevel level, @NotNull Entity entity, @Nullable EquipmentSlot slot)
    {
        return 0;
    }

    int getStepTick();

    void setStepTick(int newTick);

    default void workStart()
    {
    }

    default void workContent()
    {
    }

    default void workEnd()
    {
    }

    // Always check workStart.
    default void workStart(@NotNull ItemStack stack, @NotNull ServerLevel level, @NotNull Entity entity, @Nullable EquipmentSlot slot)
    {
    }

    default void workContent(@NotNull ItemStack stack, @NotNull ServerLevel level, @NotNull Entity entity, @Nullable EquipmentSlot slot)
    {
    }

    default void workEnd(@NotNull ItemStack stack, @NotNull ServerLevel level, @NotNull Entity entity, @Nullable EquipmentSlot slot)
    {
    }
}
