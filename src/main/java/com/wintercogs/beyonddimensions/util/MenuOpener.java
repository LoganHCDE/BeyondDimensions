package com.wintercogs.beyonddimensions.util;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Open a menu with data sent to the client. The {@link MenuProvider} writes opening data itself; wrap the original provider here.
 */
public final class MenuOpener
{
    private MenuOpener()
    {
    }

    /**
     * Open a block menu with its position
     */
    public static void open(Player player, @Nullable MenuProvider provider, BlockPos pos)
    {
        open(player, provider, buf -> buf.writeBlockPos(pos));
    }

    public static void open(Player player, @Nullable MenuProvider provider, Consumer<RegistryFriendlyByteBuf> data)
    {
        open(player, provider, (menu, buf) -> data.accept(buf));
    }

    /**
     * Use when opening data depends on the menu just constructed by the server
     */
    public static void open(Player player, @Nullable MenuProvider provider, BiConsumer<AbstractContainerMenu, RegistryFriendlyByteBuf> data)
    {
        if (provider != null)
            player.openMenu(new WithData(provider, data));
    }

    private record WithData(MenuProvider provider, BiConsumer<AbstractContainerMenu, RegistryFriendlyByteBuf> data) implements MenuProvider
    {
        @Override
        public @Nullable AbstractContainerMenu createMenu(int containerId, @NotNull Inventory inventory, @NotNull Player player)
        {
            return provider.createMenu(containerId, inventory, player);
        }

        @Override
        public @NotNull Component getDisplayName()
        {
            return provider.getDisplayName();
        }

        @Override
        public boolean shouldTriggerClientSideContainerClosingOnOpen()
        {
            return provider.shouldTriggerClientSideContainerClosingOnOpen();
        }

        @Override
        public void writeClientSideData(@NotNull ServerPlayer player, @NotNull AbstractContainerMenu menu, @NotNull RegistryFriendlyByteBuf buffer)
        {
            data.accept(menu, buffer);
        }
    }
}
