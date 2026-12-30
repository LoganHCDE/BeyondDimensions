package com.wintercogs.beyonddimensions.network.packet.c2s;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.client.gui.NetMenuType;
import com.wintercogs.beyonddimensions.common.init.BDMenus;
import com.wintercogs.beyonddimensions.common.item.NetTerminalItem;
import com.wintercogs.beyonddimensions.common.item.NetedItem;
import com.wintercogs.beyonddimensions.common.menu.DimensionsNetMenu;
import com.wintercogs.beyonddimensions.common.menu.SwitchMenuProvider;
import com.wintercogs.beyonddimensions.integration.ModPresence;
import com.wintercogs.beyonddimensions.integration.OtherModIds;
import com.wintercogs.beyonddimensions.integration.module.curios.CuriosAccess;
import com.wintercogs.beyonddimensions.util.NetMessages;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.Utf8String;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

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

    private void handleInClient(final IPayloadContext context)
    {

    }

    private void handleInServer(final IPayloadContext context)
    {
        // Get player context
        Player player = context.player();

        DimensionsNet net = DimensionsNet.getPrimaryNetFromPlayer(player);
        NetMenuType targetMenu = this.target();
        if (targetMenu == NetMenuType.NET_MENU)
        {
            if (net == null)
            {
                player.sendSystemMessage(NetMessages.noPrimaryNetwork(player));
                return;
            }
            DimensionsNetMenu.open(player, new SwitchMenuProvider(
                    (containerId, playerInventory, _player) -> new DimensionsNetMenu(BDMenus.Dimensions_Net_Menu.get(), containerId, playerInventory, net.getUnifiedStorage()),
                    Component.translatable("menu.title.beyonddimensions.dimensionnetmenu")
            ));
        }
        else if (targetMenu == NetMenuType.NET_TERMINAL)
        {
            // Take the first terminal that works; one without a network must not hide it
            ItemStack terminalStack = null;
            ItemStack unusable = null;
            List<ItemStack> carried = new ArrayList<>(List.of(player.getMainHandItem(), player.getOffhandItem()));
            carried.addAll(player.getInventory().getNonEquipmentItems());
            if (ModPresence.isLoaded(OtherModIds.CURIOS))
                carried.addAll(CuriosAccess.findAll(player, itemStack -> itemStack.getItem() instanceof NetTerminalItem));
            for (ItemStack itemStack : carried)
            {
                if (!(itemStack.getItem() instanceof NetTerminalItem))
                    continue;
                if (NetedItem.getNet(itemStack) != null)
                {
                    terminalStack = itemStack;
                    break;
                }
                unusable = itemStack;
            }

            if (terminalStack != null)
            {
                NetTerminalItem.contextMap.put(player, new NetTerminalItem.MenuTriggerContext(InteractionHand.MAIN_HAND, terminalStack));
                DimensionsNetMenu.open(player, (NetTerminalItem) terminalStack.getItem());
            }
            else if (unusable != null)
            {
                player.sendSystemMessage(NetedItem.missingNetworkMessage(unusable));
            }
        }
    }

    public static void handle(final OpenNetGuiPacket packet, final IPayloadContext context)
    {
        if (packet != null)
        {
            PacketFlow direction = context.flow();
            if (direction == PacketFlow.CLIENTBOUND)
            {
                context.enqueueWork(() -> packet.handleInClient(context));
            }
            else if (direction == PacketFlow.SERVERBOUND)
            {
                context.enqueueWork(() -> packet.handleInServer(context));
            }
        }
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
