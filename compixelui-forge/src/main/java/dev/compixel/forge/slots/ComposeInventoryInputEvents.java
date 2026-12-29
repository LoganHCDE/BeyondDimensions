package dev.compixel.forge.slots;

import dev.compixel.forge.ComposeInventoryScreen;
import net.minecraftforge.client.event.ScreenEvent;

/** Compose text fields own their keyboard input before recipe-viewer/container shortcuts run. */
public final class ComposeInventoryInputEvents {
    /** Returns whether the event is cancelled. */
    public static boolean keyPressed(ScreenEvent.KeyPressed.Pre event) {
        return event.getScreen() instanceof ComposeInventoryScreen<?> screen
                && screen.getHasTextInputFocus()
                && screen.keyPressed(event.getInfo());
    }

    private ComposeInventoryInputEvents() {}
}
