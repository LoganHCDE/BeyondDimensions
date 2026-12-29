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
 * Open menus with data sent to the client. The client does not first close the old menu, so the cursor stays in place when switching directly between BD screens.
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
        if (!(player instanceof ServerPlayer serverPlayer) || provider == null)
            return;
        // Forge gets opening data before constructing the menu. Close the old menu and construct the new one early so data can come from it.
        if (serverPlayer.containerMenu != serverPlayer.inventoryMenu)
            serverPlayer.doCloseContainer();
        int containerId = serverPlayer.containerCounter % 100 + 1;
        AbstractContainerMenu menu = provider.createMenu(containerId, serverPlayer.getInventory(), serverPlayer);
        if (menu != null)
            serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, ignored) -> menu, provider.getDisplayName()),
                    buf -> data.accept(menu, new RegistryFriendlyByteBuf(buf, serverPlayer.registryAccess())));
    }
}
