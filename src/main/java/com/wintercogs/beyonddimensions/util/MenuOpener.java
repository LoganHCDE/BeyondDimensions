package com.wintercogs.beyonddimensions.util;

import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * 打开菜单并附带发给客户端的数据。不会先让客户端关闭旧菜单，从一个 BD 界面直接换到另一个时指针留在原处
 */
public final class MenuOpener
{
    private MenuOpener()
    {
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
        if (!(player instanceof ServerPlayer serverPlayer) || provider == null)
            return;
        // Forge 先取打开数据再构造菜单；这里提前结束旧菜单并构造好新菜单，数据就能取自它
        if (serverPlayer.containerMenu != serverPlayer.inventoryMenu)
            serverPlayer.doCloseContainer();
        int containerId = serverPlayer.containerCounter % 100 + 1;
        AbstractContainerMenu menu = provider.createMenu(containerId, serverPlayer.getInventory(), serverPlayer);
        if (menu != null)
            serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, ignored) -> menu, provider.getDisplayName()),
                    buf -> data.accept(menu, new RegistryFriendlyByteBuf(buf, serverPlayer.registryAccess())));
    }
}
