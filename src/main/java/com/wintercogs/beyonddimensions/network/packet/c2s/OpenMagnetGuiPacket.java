package com.wintercogs.beyonddimensions.network.packet.c2s;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.common.init.BDItems;
import com.wintercogs.beyonddimensions.common.menu.NetMagnetMenu;
import com.wintercogs.beyonddimensions.platform.PayloadContext;
import com.wintercogs.beyonddimensions.util.InventoryHelper;
import com.wintercogs.beyonddimensions.util.MenuOpener;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

public record OpenMagnetGuiPacket() implements CustomPacketPayload
{
    public static final Type<OpenMagnetGuiPacket> TYPE = new Type<>(BeyondDimensions.makeId("open_magnet_gui_packet"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenMagnetGuiPacket> STREAM_CODEC = new StreamCodec<>()
    {
        @Override
        public void encode(@NotNull RegistryFriendlyByteBuf byteBuf, @NotNull OpenMagnetGuiPacket packet)
        {
        }

        @Override
        public @NotNull OpenMagnetGuiPacket decode(@NotNull RegistryFriendlyByteBuf byteBuf)
        {
            return new OpenMagnetGuiPacket();
        }
    };

    private void handleInServer(final PayloadContext context)
    {
        Player player = context.player();
        DimensionsNet net = DimensionsNet.getPrimaryNetFromPlayer(player);

        if (net == null)
        {
            return;
        }

        ItemStack itemStack = InventoryHelper.findItemInPlayerInventory(player, BDItems.NET_MAGNET_ITEM.get());
        if (itemStack == null)
        {
            return;
        }

        MenuOpener.open(player, new SimpleMenuProvider(
                (containerId, inventory, ignoredPlayer) -> new NetMagnetMenu(containerId, inventory, itemStack),
                Component.translatable("menu.title.beyonddimensions.magnet_menu")
        ));
    }

    public static void handle(final OpenMagnetGuiPacket packet, final PayloadContext context)
    {
        packet.handleInServer(context);
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
