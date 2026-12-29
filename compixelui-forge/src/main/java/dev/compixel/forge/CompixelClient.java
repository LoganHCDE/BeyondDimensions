package dev.compixel.forge;

import dev.compixel.platform.internal.ComposeRuntime;
import dev.compixel.platform.internal.KotlinRuntime;
import dev.compixel.platform.internal.SkikoNatives;
import dev.compixel.ui.ore.internal.CompixelFont;
import net.minecraftforge.fml.ModLoadingException;
import net.minecraftforge.fml.ModLoadingStage;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/** Client entry point. Forge has one mod class per mod id, so {@link CompixelCommon} calls this on a client. */
final class CompixelClient {
    static void start(FMLJavaModLoadingContext context) {
        var kotlinIssue = KotlinRuntime.check();
        if (kotlinIssue != null)
            throw new ModLoadingException(
                    context.getContainer().getModInfo(),
                    ModLoadingStage.CONSTRUCT,
                    kotlinIssue.displayMessage(),
                    kotlinIssue.cause());
        ComposeRuntime.requireAvailable();
        SkikoNatives.install();
        CompixelFont.preload();
        ClientBootstrap.INSTANCE.register(context);
    }

    private CompixelClient() {}
}
