package dev.compixel.forge.drawing;

import net.minecraft.client.Minecraft;

/** Advances after TextureManager.tick, using the same running-level condition as Minecraft. */
public final class NativeDrawingClock {
    private static long tick;

    public static long tick() {
        return tick;
    }

    public static void afterTick() {
        var level = Minecraft.getInstance().level;
        if (level == null || level.tickRateManager().runsNormally()) tick++;
    }
}
