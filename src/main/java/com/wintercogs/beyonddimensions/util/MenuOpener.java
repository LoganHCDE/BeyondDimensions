package com.wintercogs.beyonddimensions.util;

import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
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
 * Open menus with data sent to the client. All BD menus must open here; Fabric errors if they are opened directly.
 */
public final class MenuOpener
{
    private MenuOpener()
    {
    }

    /**
     * Open a menu that needs no extra data.
     */
    public static void open(Player player, @Nullable MenuProvider provider)
    {
        open(player, provider, (menu, buf) -> {
        });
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

    private record WithData(MenuProvider provider, BiConsumer<AbstractContainerMenu, RegistryFriendlyByteBuf> data) implements ExtendedMenuProvider<byte[]>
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
        public boolean shouldCloseCurrentScreen()
        {
            return provider.shouldCloseCurrentScreen();
        }

        @Override
        public byte[] getScreenOpeningData(@NotNull ServerPlayer player)
        {
            RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), player.registryAccess());
            try
            {
                data.accept(player.containerMenu, buffer);
                byte[] written = new byte[buffer.readableBytes()];
                buffer.readBytes(written);
                return written;
            }
            finally
            {
                buffer.release();
            }
        }
    }
}
