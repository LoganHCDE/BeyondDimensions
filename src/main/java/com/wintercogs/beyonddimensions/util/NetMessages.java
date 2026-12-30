package com.wintercogs.beyonddimensions.util;

import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

/**
 * Messages about networks that several blocks, items and packets share
 */
public final class NetMessages
{
    private NetMessages()
    {
    }

    /**
     * What a player without a primary network has to do: join a network, or choose one of theirs after clearing the choice. Server only
     */
    public static Component noPrimaryNetwork(Player player)
    {
        if (DimensionsNet.getAllNetFromPlayer(player).isEmpty())
            return Component.translatable("msg.beyonddimensions.network_required");
        return Component.translatable("msg.beyonddimensions.primary_network_required", Component.keybind("key.beyonddimensions.open_primary_net_switcher_key"));
    }
}
