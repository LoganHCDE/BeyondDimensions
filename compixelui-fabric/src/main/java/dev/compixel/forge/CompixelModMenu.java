package dev.compixel.forge;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.compixel.forge.theme.ColorEditorScreen;
import dev.compixel.ui.ore.theme.OreDesign;

/** Mod Menu's configure button opens the color editor for CompixelUI's own Ore schemes. */
public final class CompixelModMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> new ColorEditorScreen(parent, new OreDesign());
    }
}
