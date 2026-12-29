package com.wintercogs.beyonddimensions.util;

import net.minecraft.network.protocol.game.ClientboundSetExperiencePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;

/**
 * Exact experience points of a player. Vanilla only stores the level and a float progress, and its own methods carry a large change through that float,
 * which creates or loses points at high levels.
 */
public class XpUtil
{
    // Conservatively limit player level to prevent changes bypassing totalExperience from pushing XP formulas out of bounds.
    public static final int MAX_SAFE_EXPERIENCE_LEVEL = 21863;
    // Above this level the formulas would no longer fit in a long
    private static final int MAX_FORMULA_LEVEL = 500_000_000;

    /**
     * Limit the XP granted before deducting fluid to protect vanilla totalExperience addition and level calculation.
     */
    public static int clampXpToGive(Player player, long requestedXp)
    {
        if (requestedXp <= 0 || player.experienceLevel < 0
                || player.experienceLevel >= MAX_SAFE_EXPERIENCE_LEVEL
                || player.totalExperience < 0
                || !Float.isFinite(player.experienceProgress)
                || player.experienceProgress < 0f || player.experienceProgress > 1f)
            return 0;

        long totalRoom = (long) Integer.MAX_VALUE - player.totalExperience;
        return (int) Math.clamp(requestedXp, 0L, Math.min(xpBelow(player, MAX_SAFE_EXPERIENCE_LEVEL), totalRoom));
    }

    /**
     * XP that can safely be granted to raise the player by this many levels, keeping the level progress.
     */
    public static int xpToGiveForLevels(Player player, int levels)
    {
        int available = clampXpToGive(player, Integer.MAX_VALUE);
        if (available == 0 || levels <= 0)
            return 0;
        int target = (int) Math.min((long) player.experienceLevel + levels, MAX_SAFE_EXPERIENCE_LEVEL);
        return (int) Math.clamp(Math.round(pointsAt(target, progress(player)) - points(player)), 0L, (long) available);
    }

    /**
     * XP to take to lower the player by this many levels, keeping the level progress. A player with fewer levels gives everything.
     */
    public static int xpToTakeForLevels(Player player, int levels)
    {
        if (levels <= 0)
            return 0;
        int target = player.experienceLevel - levels;
        double left = target < 0 ? 0 : pointsAt(target, progress(player));
        return (int) Math.clamp((long) Math.floor(points(player) - left), 0L, (long) Integer.MAX_VALUE);
    }

    /**
     * Whole XP points the player has above the start of this level.
     */
    public static long xpAbove(Player player, int level)
    {
        return Math.max(0L, (long) Math.floor(points(player) - totalXpAtLevel(level)));
    }

    /**
     * Whole XP points the player needs to reach at least this level.
     */
    public static long xpBelow(Player player, int level)
    {
        return Math.max(0L, (long) Math.ceil(totalXpAtLevel(level) - points(player)));
    }

    /**
     * Change the player's XP by exactly this many points. The fluid has already moved, so no event may cancel or scale the change.
     */
    public static void changeExperience(Player player, int change)
    {
        if (change == 0)
            return;
        double points = Math.max(0, points(player) + change);
        int oldLevel = player.experienceLevel;
        int low = 0;
        int high = Math.min(MAX_FORMULA_LEVEL, Math.max(oldLevel, MAX_SAFE_EXPERIENCE_LEVEL));
        while (low < high)
        {
            int middle = low + (high - low + 1) / 2;
            if (totalXpAtLevel(middle) <= points)
                low = middle;
            else
                high = middle - 1;
        }
        float progress = (float) ((points - totalXpAtLevel(low)) / xpCostToNextLevel(low));
        if (progress >= 1f)
        {
            low++;
            progress = 0f;
        }

        player.increaseScore(change);
        player.experienceLevel = low;
        player.experienceProgress = progress;
        player.totalExperience = (int) Math.clamp((long) player.totalExperience + change, 0L, (long) Integer.MAX_VALUE);
        // The server sends XP on its own only when totalExperience changes, which stays 0 for levels given by a command
        if (player instanceof ServerPlayer serverPlayer && serverPlayer.connection != null)
            serverPlayer.connection.send(new ClientboundSetExperiencePacket(progress, player.totalExperience, low));
        // Same sound as in vanilla every five levels
        if (low / 5 > oldLevel / 5)
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_LEVELUP, player.getSoundSource(),
                    Math.min(1f, low / 30f) * 0.75f, 1f);
    }

    // ---- Internal helpers ----

    /**
     * All XP points of the player. The float progress cannot hold every whole number of points, so a value right next to one counts as that number.
     */
    private static double points(Player player)
    {
        double points = pointsAt(player.experienceLevel, progress(player));
        double whole = Math.rint(points);
        return Math.abs(points - whole) <= Math.max(0.001, xpCostToNextLevel(player.experienceLevel) * 2e-7) ? whole : points;
    }

    private static double pointsAt(int level, double progress)
    {
        return totalXpAtLevel(level) + progress * xpCostToNextLevel(level);
    }

    private static double progress(Player player)
    {
        return Float.isFinite(player.experienceProgress) ? Math.clamp(player.experienceProgress, 0f, 1f) : 0;
    }

    /**
     * Total XP needed from level 0 to reach this level
     */
    private static long totalXpAtLevel(int level)
    {
        long l = Math.clamp(level, 0, MAX_FORMULA_LEVEL);
        if (l <= 16)
            return l * l + 6L * l;
        // Integer arithmetic avoids floating-point error
        if (l <= 31)
            return (5L * l * l - 81L * l + 720L) / 2L;
        return (9L * l * l - 325L * l + 4440L) / 2L;
    }

    /**
     * XP needed to go from this level to the next
     */
    private static long xpCostToNextLevel(int level)
    {
        long l = Math.clamp(level, 0, MAX_FORMULA_LEVEL);
        if (l <= 15)
            return 2L * l + 7L;
        if (l <= 30)
            return 5L * l - 38L;
        return 9L * l - 158L;
    }
}
