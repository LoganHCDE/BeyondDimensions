package com.wintercogs.beyonddimensions.util;

import net.minecraft.world.entity.player.Player;

public class XpUtil
{
    // Conservatively limit player level to prevent changes bypassing totalExperience from pushing XP formulas out of bounds.
    public static final int MAX_SAFE_EXPERIENCE_LEVEL = 21863;

    /**
     * Limit the XP granted before deducting fluid to protect vanilla totalExperience addition and level calculation.
     * Vanilla updates level progress using float, so a later operation may need to make up rounding error near the target.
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
        long levelRoom = xpToReachAtLeast(levelAsDouble(player), MAX_SAFE_EXPERIENCE_LEVEL);
        return (int) Math.clamp(requestedXp, 0L, Math.min(levelRoom, totalRoom));
    }

    /**
     * Get XP that can safely be granted when manually adding a specified number of levels; check player state first, then calculate the level difference.
     */
    public static int xpToGiveForLevels(Player player, int levels)
    {
        int available = clampXpToGive(player, Integer.MAX_VALUE);
        if (available == 0 || levels <= 0)
            return 0;

        double currentLevel = levelAsDouble(player);
        double targetLevel = Math.min(currentLevel + levels, MAX_SAFE_EXPERIENCE_LEVEL);
        return (int) Math.clamp(xpBetweenLevels(currentLevel, targetLevel), 0L, (long) available);
    }

    /**
     * Read the player's level and progress as a double (such as 35.4).
     */
    public static double levelAsDouble(Player player)
    {
        int level = player.experienceLevel;
        float progress = player.experienceProgress;
        if (progress < 0f) progress = 0f;
        if (progress > 1f) progress = 1f;
        return level + (double) progress;
    }

    /**
     * Calculate the XP difference between two fractional levels (toLevel - fromLevel), returning a long.
     * <p>Return 0 if either input is negative.</p>
     * <p>Round to the nearest integer XP.</p>
     */
    public static long xpBetweenLevels(double fromLevel, double toLevel)
    {
        if (fromLevel < 0 || toLevel < 0)
        {
            System.err.println("[XpUtils] Level must be non-negative.");
            return 0L;
        }
        double diff = totalXpAtFractionalLevel(toLevel) - totalXpAtFractionalLevel(fromLevel);
        return Math.round(diff);
    }

    // ---- Internal helpers ----

    /**
     * Total XP needed from level 0 to reach integer level L. L >= 0
     */
    private static long totalXpAtIntegerLevel(int L)
    {
        if (L <= 0) return 0L;

        if (L <= 16)
        {
            // T(L) = L^2 + 6L
            return (long) L * L + 6L * L;
        }
        else if (L <= 31)
        {
            // T(L) = (5L^2 - 81L + 720) / 2; use integer arithmetic to avoid floating-point error
            long num = 5L * L * L - 81L * L + 720L;
            return num / 2L;
        }
        else
        {
            // T(L) = (9L^2 - 325L + 4440) / 2
            long num = 9L * L * L - 325L * L + 4440L;
            return num / 2L;
        }
    }

    /**
     * XP needed to go from fromLevel to at least targetLevel (integer level, progress >= 0), rounded up.
     */
    public static long xpToReachAtLeast(double fromLevel, int targetLevel)
    {
        if (fromLevel < 0 || targetLevel < 0) return 0L;
        double diff = totalXpAtIntegerLevel(targetLevel) - totalXpAtFractionalLevel(fromLevel);
        if (diff <= 0) return 0L;
        return (long) Math.ceil(diff - 1e-9); // Subtract a tiny amount to avoid misclassifying 0.999999
    }

    /**
     * XP above targetLevel at zero progress, rounded down, for extraction.
     */
    public static long xpExcessAbove(double fromLevel, int targetLevel)
    {
        if (fromLevel < 0 || targetLevel < 0) return 0L;
        double diff = totalXpAtFractionalLevel(fromLevel) - totalXpAtIntegerLevel(targetLevel);
        if (diff <= 0) return 0L;
        return (long) Math.floor(diff + 1e-9); // Add a tiny amount to offset floating-point error
    }

    /**
     * XP needed to go from level L to L+1 (L is an integer level).
     */
    private static int xpCostToNextLevel(int L)
    {
        if (L <= 15)
        {
            return 2 * L + 7;
        }
        else if (L <= 30)
        {
            return 5 * L - 38;
        }
        else
        {
            return 9 * L - 158;
        }
    }

    /**
     * Total XP accumulated to reach fractional level x (x>=0), as a double.
     */
    private static double totalXpAtFractionalLevel(double x)
    {
        // Split into integer and fractional parts
        int base = (int) Math.floor(x);
        double frac = x - base; // [0,1)
        long baseTotal = totalXpAtIntegerLevel(base);
        int cost = xpCostToNextLevel(base);
        // Convert the fractional part linearly using the XP from the current level to the next
        return baseTotal + frac * cost;
    }
}
