package com.wintercogs.beyonddimensions.common.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.LongArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.RegisterCommandsEvent;
import org.jetbrains.annotations.Nullable;

@Mod.EventBusSubscriber(modid = BDConstants.MODID)
public final class ServerCommands
{
    private ServerCommands()
    {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event)
    {
        event.getDispatcher().register(
                Commands.literal("bdtools")
                        .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                        .then(
                                Commands.literal("network")
                                        // --------------------
                                        // Set owner.
                                        // --------------------
                                        .then(
                                                Commands.literal("setOwner")
                                                        .then(
                                                                Commands.argument("netId", IntegerArgument.integer(0))
                                                                        .executes(ctx -> setOwner(
                                                                                ctx.getSource(),
                                                                                IntegerArgument.getInteger(ctx, "netId"),
                                                                                null
                                                                        ))
                                                                        .then(
                                                                                Commands.argument("player", EntityArgument.player())
                                                                                        .executes(ctx -> setOwner(
                                                                                                ctx.getSource(),
                                                                                                IntegerArgument.getInteger(ctx, "netId"),
                                                                                                EntityArgument.getPlayer(ctx, "player")
                                                                                        ))
                                                                        )
                                                        )
                                        )

                                        // --------------------
                                        // Add or remove manager.
                                        // --------------------
                                        .then(
                                                Commands.literal("addManager")
                                                        .then(
                                                                Commands.argument("netId", IntegerArgument.integer(0))
                                                                        .then(
                                                                                Commands.argument("player", EntityArgument.player())
                                                                                        .executes(ctx -> addManager(
                                                                                                ctx.getSource(),
                                                                                                IntegerArgument.getInteger(ctx, "netId"),
                                                                                                EntityArgument.getPlayer(ctx, "player")
                                                                                        ))
                                                                        )
                                                        )
                                        )
                                        .then(
                                                Commands.literal("removeManager")
                                                        .then(
                                                                Commands.argument("netId", IntegerArgument.integer(0))
                                                                        .then(
                                                                                Commands.argument("player", EntityArgument.player())
                                                                                        .executes(ctx -> removeManager(
                                                                                                ctx.getSource(),
                                                                                                IntegerArgument.getInteger(ctx, "netId"),
                                                                                                EntityArgument.getPlayer(ctx, "player")
                                                                                        ))
                                                                        )
                                                        )
                                        )

                                        // --------------------
                                        // Add or remove player.
                                        // --------------------
                                        .then(
                                                Commands.literal("addPlayer")
                                                        .then(
                                                                Commands.argument("netId", IntegerArgument.integer(0))
                                                                        .then(
                                                                                Commands.argument("player", EntityArgument.player())
                                                                                        .executes(ctx -> addPlayer(
                                                                                                ctx.getSource(),
                                                                                                IntegerArgument.getInteger(ctx, "netId"),
                                                                                                EntityArgument.getPlayer(ctx, "player")
                                                                                        ))
                                                                        )
                                                        )
                                        )
                                        .then(
                                                Commands.literal("removePlayer")
                                                        .then(
                                                                Commands.argument("netId", IntegerArgument.integer(0))
                                                                        .then(
                                                                                Commands.argument("player", EntityArgument.player())
                                                                                        .executes(ctx -> removePlayer(
                                                                                                ctx.getSource(),
                                                                                                IntegerArgument.getInteger(ctx, "netId"),
                                                                                                EntityArgument.getPlayer(ctx, "player")
                                                                                        ))
                                                                        )
                                                        )
                                        )

                                        // --------------------
                                        // Create a network for a player who has no primary network.
                                        // --------------------
                                        .then(
                                                Commands.literal("create")
                                                        .then(
                                                                Commands.argument("player", EntityArgument.player())
                                                                        // /bdtools network create <player>
                                                                        .executes(ctx -> createNetForPlayer(
                                                                                ctx.getSource(),
                                                                                EntityArgument.getPlayer(ctx, "player"),
                                                                                null,
                                                                                null
                                                                        ))
                                                                        // /bdtools network create <player> <slotCapacity>
                                                                        .then(
                                                                                Commands.argument("slotCapacity", LongArgument.longArg(1))
                                                                                        .executes(ctx -> createNetForPlayer(
                                                                                                ctx.getSource(),
                                                                                                EntityArgument.getPlayer(ctx, "player"),
                                                                                                LongArgument.getLong(ctx, "slotCapacity"),
                                                                                                null
                                                                                        ))
                                                                                        // /bdtools network create <player> <slotCapacity> <slotMaxSize>
                                                                                        .then(
                                                                                                Commands.argument("slotMaxSize", IntegerArgument.integer(1))
                                                                                                        .executes(ctx -> createNetForPlayer(
                                                                                                                ctx.getSource(),
                                                                                                                EntityArgument.getPlayer(ctx, "player"),
                                                                                                                LongArgument.getLong(ctx, "slotCapacity"),
                                                                                                                IntegerArgument.getInteger(ctx, "slotMaxSize")
                                                                                                        ))
                                                                                        )
                                                                        )
                                                        )
                                        )

                                        // --------------------
                                        // Delete a network by ID or player.
                                        // --------------------
                                        .then(
                                                Commands.literal("deleteNet")
                                                        .then(
                                                                Commands.argument("netId", IntegerArgument.integer(0))
                                                                        .executes(ctx -> deleteNetById(
                                                                                ctx.getSource(),
                                                                                IntegerArgument.getInteger(ctx, "netId")
                                                                        ))
                                                        )
                                        )
                                        .then(
                                                Commands.literal("deleteNetByPlayer")
                                                        .then(
                                                                Commands.argument("player", EntityArgument.player())
                                                                        .executes(ctx -> deleteNetByPlayer(
                                                                                ctx.getSource(),
                                                                                EntityArgument.getPlayer(ctx, "player")
                                                                        ))
                                                        )
                                        )
                        )
        );
    }

    // Helper functions

    private static @Nullable ServerPlayer resolveSourcePlayerOrNull(CommandSourceStack source)
    {
        try
        {
            return source.getPlayer();
        }
        catch (Exception ignored)
        {
            return null;
        }
    }

    private static DimensionsNet getNetOrFail(int netId) throws CommandSyntaxException
    {
        DimensionsNet net = DimensionsNet.getNetFromId(netId);
        if (net == null)
        {
            throw new SimpleCommandExceptionType(Component.literal("ID does not correspond to any network (or it was deleted).")).create();
        }
        return net;
    }

    // Command execution

    private static int setOwner(CommandSourceStack source, int netId, @Nullable ServerPlayer targetOrNull) throws CommandSyntaxException
    {
        DimensionsNet net = getNetOrFail(netId);

        ServerPlayer target = (targetOrNull != null) ? targetOrNull : resolveSourcePlayerOrNull(source);
        if (target == null)
        {
            throw new SimpleCommandExceptionType(Component.literal("This command must specify a player when run from console.")).create();
        }

        net.setOwner(target.getUUID());

        source.sendSuccess(
                () -> Component.literal("Set network owner: netId=" + netId + ", player=" + target.getGameProfile().name()),
                true
        );
        return Command.SINGLE_SUCCESS;
    }

    private static int addManager(CommandSourceStack source, int netId, ServerPlayer target) throws CommandSyntaxException
    {
        DimensionsNet net = getNetOrFail(netId);

        net.addManager(target.getUUID());

        source.sendSuccess(
                () -> Component.literal("Added manager: netId=" + netId + ", player=" + target.getGameProfile().name()),
                true
        );
        return Command.SINGLE_SUCCESS;
    }

    private static int removeManager(CommandSourceStack source, int netId, ServerPlayer target) throws CommandSyntaxException
    {
        DimensionsNet net = getNetOrFail(netId);

        if (net.isOwner(target) || !net.isManager(target))
        {
            throw new SimpleCommandExceptionType(Component.literal(target.getGameProfile().name() + (net.isOwner(target) ? " owns network " : " is not a manager of network ") + netId)).create();
        }
        net.removeManager(target.getUUID());

        source.sendSuccess(
                () -> Component.literal("Removed manager (downgraded to member): netId=" + netId + ", player=" + target.getGameProfile().name()),
                true
        );
        return Command.SINGLE_SUCCESS;
    }

    private static int addPlayer(CommandSourceStack source, int netId, ServerPlayer target) throws CommandSyntaxException
    {
        DimensionsNet net = getNetOrFail(netId);

        net.addPlayer(target.getUUID());

        source.sendSuccess(
                () -> Component.literal("Added player to network: netId=" + netId + ", player=" + target.getGameProfile().name()),
                true
        );
        return Command.SINGLE_SUCCESS;
    }

    private static int removePlayer(CommandSourceStack source, int netId, ServerPlayer target) throws CommandSyntaxException
    {
        DimensionsNet net = getNetOrFail(netId);

        if (net.isOwner(target) || !net.getPlayers().contains(target.getUUID()))
        {
            throw new SimpleCommandExceptionType(Component.literal(target.getGameProfile().name() + (net.isOwner(target) ? " owns network " : " is not a member of network ") + netId)).create();
        }
        net.removePlayer(target.getUUID());

        source.sendSuccess(
                () -> Component.literal("Removed player from network: netId=" + netId + ", player=" + target.getGameProfile().name()),
                true
        );
        return Command.SINGLE_SUCCESS;
    }

    /**
     * Create a network for the specified player, who must have no primary network.
     */
    private static int createNetForPlayer(CommandSourceStack source,
                                          ServerPlayer target,
                                          @Nullable Long slotCapacityOverride,
                                          @Nullable Integer slotMaxSizeOverride) throws CommandSyntaxException
    {
        // The player must not already have a primary network.
        DimensionsNet existing = DimensionsNet.getPrimaryNetFromPlayer(target);
        if (existing != null)
        {
            throw new SimpleCommandExceptionType(Component.literal("Player already has a network: player=" + target.getGameProfile().name() + ", netId=" + existing.getId())).create();
        }

        long slotCapacity = (slotCapacityOverride != null)
                ? slotCapacityOverride
                : Long.MAX_VALUE;

        int slotMaxSize = (slotMaxSizeOverride != null)
                ? slotMaxSizeOverride
                : Integer.MAX_VALUE;

        DimensionsNet created = DimensionsNet.createNewNetForPlayer(target, slotCapacity, slotMaxSize);
        if (created == null)
        {
            throw new SimpleCommandExceptionType(Component.literal("Failed to create network.")).create();
        }

        source.sendSuccess(
                () -> Component.literal("Created network: netId=" + created.getId()
                        + ", owner=" + target.getGameProfile().name()
                        + ", slotCapacity=" + slotCapacity
                        + ", slotMaxSize=" + slotMaxSize),
                true
        );
        return Command.SINGLE_SUCCESS;
    }

    private static int deleteNetById(CommandSourceStack source, int netId) throws CommandSyntaxException
    {
        if (DimensionsNet.forgetLostNet(source.getServer(), netId))
        {
            source.sendSuccess(() -> Component.literal("Removed network from the list: netId=" + netId + ". It could not be loaded. Its file was not changed."), true);
            return Command.SINGLE_SUCCESS;
        }

        DimensionsNet net = getNetOrFail(netId);

        net.destroySelf();
        if (!net.deleted) return 0;

        source.sendSuccess(
                () -> Component.literal("Deleted network: netId=" + netId + " (marked deleted)."),
                true
        );
        return Command.SINGLE_SUCCESS;
    }

    private static int deleteNetByPlayer(CommandSourceStack source, ServerPlayer target) throws CommandSyntaxException
    {
        DimensionsNet net = DimensionsNet.getPrimaryNetFromPlayer(target);
        if (net == null)
        {
            throw new SimpleCommandExceptionType(Component.translatableWithFallback(
                    "msg.beyonddimensions.no_primary_network", "%s has no primary network.", target.getGameProfile().name())).create();
        }

        int netId = net.getId();
        net.destroySelf();
        if (!net.deleted) return 0;

        source.sendSuccess(
                () -> Component.literal("Deleted the network that the player belongs to: player=" + target.getGameProfile().name() + ", netId=" + netId + "."),
                true
        );
        return Command.SINGLE_SUCCESS;
    }
}
