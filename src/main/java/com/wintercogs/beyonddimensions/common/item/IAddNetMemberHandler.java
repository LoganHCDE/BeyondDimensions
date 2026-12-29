package com.wintercogs.beyonddimensions.common.item;

import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public interface IAddNetMemberHandler
{
    default void acceptInvitation(ItemStack stack, DimensionsNet net, Player player)
    {
        DimensionsNet primary = DimensionsNet.getPrimaryNetFromPlayer(player);
        boolean changed = AddPlayerToNet(net, player);
        if (changed)
        {
            String message = net.isManager(player) ? "msg.beyonddimensions.became_manager" : "msg.beyonddimensions.joined_network";
            player.sendSystemMessage(Component.translatable(message, net.getNetworkName()));
        }
        if (primary != null && primary != net)
        {
            // Adding a member normally selects the joined network.
            DimensionsNet.setPrimaryNetForPlayer(player, primary);
            player.sendSystemMessage(Component.translatable("msg.beyonddimensions.switch_to_network", net.getNetworkName()));
        }
        else if (!changed && primary != null)
            player.sendSystemMessage(Component.translatable("msg.beyonddimensions.already_has_network"));
        if (changed)
            stack.consume(1, player);
    }

    default boolean AddPlayerToNet(DimensionsNet net, Player player)
    {
        if (net != null)
        {
            net.addPlayer(player.getUUID());
            return true;
        }

        return false;
    }
}
