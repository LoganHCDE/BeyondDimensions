package com.wintercogs.beyonddimensions.platform;

import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

/**
 * Menu types with data sent on opening. {@link com.wintercogs.beyonddimensions.util.MenuOpener} writes the data, and the client reads it in the same order.
 */
public final class MenuTypes
{
    private MenuTypes()
    {
    }

    public interface Factory<T extends AbstractContainerMenu>
    {
        T create(int containerId, Inventory inventory, RegistryFriendlyByteBuf data);
    }

    public static <T extends AbstractContainerMenu> MenuType<T> create(Factory<T> factory)
    {
        return new ExtendedMenuType<T, byte[]>((containerId, inventory, data) ->
                factory.create(containerId, inventory, new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(data), inventory.player.registryAccess())),
                ByteBufCodecs.BYTE_ARRAY);
    }
}
