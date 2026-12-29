package com.wintercogs.beyonddimensions.common.menu;

import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuConstructor;
import org.jetbrains.annotations.NotNull;

/**
 * Switch directly between BD screens. Vanilla closes the old menu on the client before opening a new one, releasing and recentering the cursor.
 * Here the server ends the old menu directly, leaving the cursor in place.
 */
public record SwitchMenuProvider(MenuConstructor constructor, Component title) implements MenuProvider
{
    @Override
    public AbstractContainerMenu createMenu(int containerId, @NotNull Inventory inventory, @NotNull Player player)
    {
        return constructor.createMenu(containerId, inventory, player);
    }

    @Override
    public @NotNull Component getDisplayName()
    {
        return title;
    }

    @Override
    public boolean shouldTriggerClientSideContainerClosingOnOpen()
    {
        return false;
    }
}
