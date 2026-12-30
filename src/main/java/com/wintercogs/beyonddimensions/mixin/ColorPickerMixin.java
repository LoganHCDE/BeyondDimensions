package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.client.ui.base.BdNarration;
import com.wintercogs.beyonddimensions.client.ui.theme.BdDesign;
import dev.compixel.ui.ore.input.OreColorPickerKt;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = OreColorPickerKt.class, remap = false)
abstract class ColorPickerMixin
{
    // The palette omits the alpha byte for opaque colors. Accept its own labels in the editor.
    @ModifyVariable(method = "parseColorHex", at = @At("HEAD"), argsOnly = true)
    private static String beyonddimensions$opaqueRgb(String text, String input, boolean alpha)
    {
        if (alpha && text.length() == (text.startsWith("#") ? 7 : 6)
                && Minecraft.getInstance().gui.screen() instanceof ColorEditorAccessor editor
                && (editor.beyonddimensions$design() == BdDesign.INSTANCE || editor.beyonddimensions$design() instanceof BdNarration))
            return text + "FF";
        return text;
    }
}
