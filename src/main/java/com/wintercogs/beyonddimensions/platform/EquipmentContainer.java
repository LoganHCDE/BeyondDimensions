package com.wintercogs.beyonddimensions.platform;

import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * Equipment on a living entity in {@link EquipmentSlot#VALUES} order
 */
public record EquipmentContainer(LivingEntity entity) implements Container
{
    @Override
    public int getContainerSize()
    {
        return EquipmentSlot.VALUES.size();
    }

    @Override
    public boolean isEmpty()
    {
        return EquipmentSlot.VALUES.stream().allMatch(slot -> entity.getItemBySlot(slot).isEmpty());
    }

    @Override
    public @NotNull ItemStack getItem(int slot)
    {
        return entity.getItemBySlot(EquipmentSlot.VALUES.get(slot));
    }

    @Override
    public @NotNull ItemStack removeItem(int slot, int amount)
    {
        return getItem(slot).split(amount);
    }

    @Override
    public @NotNull ItemStack removeItemNoUpdate(int slot)
    {
        ItemStack stack = getItem(slot);
        setItem(slot, ItemStack.EMPTY);
        return stack;
    }

    @Override
    public void setItem(int slot, @NotNull ItemStack stack)
    {
        entity.setItemSlot(EquipmentSlot.VALUES.get(slot), stack);
    }

    @Override
    public boolean canPlaceItem(int slot, @NotNull ItemStack stack)
    {
        EquipmentSlot equipment = EquipmentSlot.VALUES.get(slot);
        return equipment.getType() == EquipmentSlot.Type.HAND || entity.isEquippableInSlot(stack, equipment);
    }

    @Override
    public void setChanged()
    {
    }

    @Override
    public boolean stillValid(@NotNull Player player)
    {
        return entity.isAlive();
    }

    @Override
    public void clearContent()
    {
        for (int slot = 0; slot < getContainerSize(); slot++)
            setItem(slot, ItemStack.EMPTY);
    }
}
