package com.wintercogs.beyonddimensions.util;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;

import java.util.UUID;

public class PlayerNameHelper
{
    public static final String UNKNOWN_PLAYER = "Unknown";

    /**
     * Look up a player name by uuid
     * <p>Check online player data first.</p>
     * <p>Then check cached data.</p>
     *
     * @param uuid         player id
     * @param infoProvider server providing the data
     * @return player name
     */
    public static String getPlayerNameByUUID(UUID uuid, MinecraftServer infoProvider)
    {

        // Online lookup
        ServerPlayer onlinePlayer = infoProvider.getPlayerList().getPlayer(uuid);
        if (onlinePlayer != null)
        {
            return onlinePlayer.getGameProfile().name();
        }

        // Cache lookup
        // profileResolver performs network lookups on the current thread, so read only local usercache.json here
        return infoProvider.services().nameToIdCache().get(uuid).map(NameAndId::name).orElseGet(() -> "#" + uuid.toString().substring(28));
    }
}
