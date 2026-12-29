package com.wintercogs.beyonddimensions.platform;

import net.minecraft.world.entity.player.Player;

/**
 * Context for a received packet; handlers always run on the receiver's main thread.
 */
public record PayloadContext(Player player)
{
}
