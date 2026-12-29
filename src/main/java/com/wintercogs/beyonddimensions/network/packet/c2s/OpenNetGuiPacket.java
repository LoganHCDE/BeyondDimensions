package com.wintercogs.beyonddimensions.network.packet.c2s;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.client.gui.NetMenuType;
import com.wintercogs.beyonddimensions.common.init.BDDataComponents;
import com.wintercogs.beyonddimensions.common.init.BDMenus;
import com.wintercogs.beyonddimensions.common.item.NetTerminalItem;
import com.wintercogs.beyonddimensions.common.menu.DimensionsNetMenu;
import com.wintercogs.beyonddimensions.common.menu.SwitchMenuProvider;
import com.wintercogs.beyonddimensions.integration.ModPresence;
import com.wintercogs.beyonddimensions.integration.OtherModIds;
import com.wintercogs.beyonddimensions.integration.module.trinkets.TrinketsAccess;
import com.wintercogs.beyonddimensions.platform.PayloadContext;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.Utf8String;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

public record OpenNetGuiPacket(String uuid, NetMenuType target) implements CustomPacketPayload
{
    public static final Type<OpenNetGuiPacket> TYPE =
            new Type<>(BeyondDimensions.makeId("open_net_gui_packet"));

    public static final StreamCodec<ByteBuf, OpenNetGuiPacket> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8,
                    OpenNetGuiPacket::uuid,
                    new StreamCodec<ByteBuf, NetMenuType>()
                    {
                        @Override
                        public void encode(@NotNull ByteBuf buf, @NotNull NetMenuType netMenuType)
                        {
                            Utf8String.write(buf, netMenuType.toString(), 32000);
                        }

                        @Override
                        public @NotNull NetMenuType decode(@NotNull ByteBuf buf)
                        {
                            return NetMenuType.valueOf(Utf8String.read(buf, 32000));
                        }
                    },
                    OpenNetGuiPacket::target,
                    OpenNetGuiPacket::new
            );

    private void handleInServer(final PayloadContext context)
    {
        // Get player context
        Player player = context.player();

        DimensionsNet net = DimensionsNet.getPrimaryNetFromPlayer(player);
        if (net != null)
        {
            NetMenuType targetMenu = this.target();
            if (targetMenu == NetMenuType.NET_MENU)
            {
                DimensionsNetMenu.open(player, new SwitchMenuProvider(
                        (containerId, playerInventory, _player) -> new DimensionsNetMenu(BDMenus.Dimensions_Net_Menu.get(), containerId, playerInventory, net.getUnifiedStorage()),
                        Component.translatable("menu.title.beyonddimensions.dimensionnetmenu")
                ));
            }
            else if (targetMenu == NetMenuType.NET_TERMINAL)
            {
                ItemStack terminalStack = null;
                if (player.getItemInHand(InteractionHand.MAIN_HAND).getItem() instanceof NetTerminalItem)
                    terminalStack = player.getItemInHand(InteractionHand.MAIN_HAND);
                else if (player.getItemInHand(InteractionHand.OFF_HAND).getItem() instanceof NetTerminalItem)
                    terminalStack = player.getItemInHand(InteractionHand.OFF_HAND);
                else
                {
                    for (ItemStack itemStack : player.getInventory().getNonEquipmentItems())
                    {
                        if (itemStack.getItem() instanceof NetTerminalItem)
                        {
                            terminalStack = itemStack;
                            break;
                        }

                    }

                    if (terminalStack == null && ModPresence.isLoaded(OtherModIds.TRINKETS))
                    {
                        terminalStack = TrinketsAccess.findFirst(player, itemStack ->
                                itemStack.getItem() instanceof NetTerminalItem && itemStack.getOrDefault(BDDataComponents.NET_ID_DATA, -1) >= 0);
                    }
                }

                if (terminalStack != null)
                {
                    NetTerminalItem.contextMap.put(player, new NetTerminalItem.MenuTriggerContext(InteractionHand.MAIN_HAND, terminalStack));
                    DimensionsNetMenu.open(player, (NetTerminalItem) terminalStack.getItem());
                }
            }
        }
    }

    public static void handle(final OpenNetGuiPacket packet, final PayloadContext context)
    {
        packet.handleInServer(context);
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
