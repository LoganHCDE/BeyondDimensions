package com.wintercogs.beyonddimensions.client.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.wintercogs.beyonddimensions.util.TooltipHelper;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

/**
 * The client keeps every command whose first word it knows, so it must not use the server's /bdtools
 */
public final class ClientCommands
{

    public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher)
    {
        dispatcher.register(
                net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal("bdtoolsclient").then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal("searchCache").then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal("clear").executes(context -> {
                    TooltipHelper.clearCache();
                    context.getSource().sendFeedback(Component.literal("Tooltip cache cleared."));
                    return Command.SINGLE_SUCCESS;
                })))
        );
    }
}
