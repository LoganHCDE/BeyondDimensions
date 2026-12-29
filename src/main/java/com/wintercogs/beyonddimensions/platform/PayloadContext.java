package com.wintercogs.beyonddimensions.platform;

import net.minecraft.world.entity.player.Player;

/**
 * 收到数据包时的上下文；处理器总在接收方的主线程运行
 */
public record PayloadContext(Player player)
{
}
