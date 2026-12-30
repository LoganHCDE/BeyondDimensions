package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.client.CreativeEdits;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.BitSet;

@Mixin(CreativeModeInventoryScreen.class)
abstract class CreativeInventoryMixin implements CreativeEdits
{
    @Unique private final BitSet beyonddimensions$editedSlots = new BitSet();

    @Override
    public BitSet beyonddimensions$editedSlots()
    {
        return beyonddimensions$editedSlots;
    }
}
