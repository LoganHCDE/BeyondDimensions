package com.wintercogs.beyonddimensions.mixin;

import dev.compixel.forge.theme.ColorEditorScreen;
import dev.compixel.ui.UiDesign;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = ColorEditorScreen.class, remap = false)
public interface ColorEditorAccessor
{
    @Accessor("design")
    UiDesign beyonddimensions$design();
}
