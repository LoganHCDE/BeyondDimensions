package dev.compixel.forge;

import dev.compixel.platform.internal.ComposeRuntime;
import dev.compixel.platform.internal.KotlinRuntime;
import dev.compixel.platform.internal.SkikoNatives;
import dev.compixel.ui.ore.internal.CompixelFont;
import net.fabricmc.api.ClientModInitializer;

/** Client entry point. Kotlin itself comes from Fabric Language Kotlin, which fabric.mod.json requires. */
public final class CompixelClient implements ClientModInitializer {
    public static final String MOD_ID = "compixel";

    @Override
    public void onInitializeClient() {
        var kotlinIssue = KotlinRuntime.check();
        if (kotlinIssue != null) throw new IllegalStateException(kotlinIssue.displayMessage(), kotlinIssue.cause());
        ComposeRuntime.requireAvailable();
        SkikoNatives.install();
        CompixelFont.preload();
        ClientBootstrap.INSTANCE.register();
    }
}
