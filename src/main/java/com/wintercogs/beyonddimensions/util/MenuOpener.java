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
 * 打开菜单并附带发给客户端的数据。BD 的菜单都要经过这里打开，直接打开时 Fabric 会报错
 */
public final class MenuOpener
{
    private MenuOpener()
    {
    }

    /**
     * 打开不需要附带数据的菜单
     */
    public static void open(Player player, @Nullable MenuProvider provider)
    {
        open(player, provider, (menu, buf) -> {
        });
    }

    /**
     * 打开方块的菜单，附带方块位置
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
     * 打开数据取决于服务端刚构造出来的菜单时使用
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
