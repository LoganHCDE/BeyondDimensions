package com.wintercogs.beyonddimensions.network.packet.c2s;

import com.wintercogs.beyonddimensions.util.MenuOpener;
import net.minecraft.world.SimpleMenuProvider;
import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.common.menu.PrimaryNetSwitcherMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.network.CustomPayloadEvent;
import org.jetbrains.annotations.NotNull;

public record OpenPrimaryNetSwitcherPacket() implements CustomPacketPayload
{
    public static final Type<OpenPrimaryNetSwitcherPacket> TYPE = new Type<>(BeyondDimensions.makeId("open_primary_net_switcher_packet"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenPrimaryNetSwitcherPacket> STREAM_CODEC = new StreamCodec<>()
    {
        @Override
        public void encode(RegistryFriendlyByteBuf byteBuf, OpenPrimaryNetSwitcherPacket packet)
        {
        }

        @Override
        public OpenPrimaryNetSwitcherPacket decode(RegistryFriendlyByteBuf byteBuf)
        {
            return new OpenPrimaryNetSwitcherPacket();
        }
    };

    private void handleInServer(final CustomPayloadEvent.Context context)
    {
        Player player = context.getSender();
        MenuOpener.open(player, new SimpleMenuProvider(
                (containerId, playerInventory, ignoredPlayer) -> new PrimaryNetSwitcherMenu(containerId, playerInventory),
                Component.translatable("menu.title.beyonddimensions.primary_net_switcher")
        ), buf -> {
        });
    }

    public static void handle(final OpenPrimaryNetSwitcherPacket packet, final CustomPayloadEvent.Context context)
    {
        context.enqueueWork(() -> packet.handleInServer(context));
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
