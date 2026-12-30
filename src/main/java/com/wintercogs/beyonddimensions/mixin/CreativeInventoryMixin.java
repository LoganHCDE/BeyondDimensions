package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.client.CreativeEdits;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.BitSet;

@Mixin(CreativeModeInventoryScreen.class)
abstract class CreativeInventoryMixin implements CreativeEdits
{
    @Unique private final BitSet beyonddimensions$editedSlots = new BitSet();

    // Refresh the previous slot values before the picker can send stale differences as creative edits.
    @Inject(method = "init", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/InventoryMenu;addSlotListener(Lnet/minecraft/world/inventory/ContainerListener;)V"))
    private void beyonddimensions$refreshSlots(CallbackInfo ci)
    {
        Minecraft.getInstance().player.inventoryMenu.broadcastChanges();
    }

    @Override
    public BitSet beyonddimensions$editedSlots()
    {
        return beyonddimensions$editedSlots;
    }
}
