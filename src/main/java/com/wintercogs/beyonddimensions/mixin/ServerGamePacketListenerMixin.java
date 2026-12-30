package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.common.menu.InventoryWatch;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerMixin
{
    @Shadow public ServerPlayer player;

    // Saved hotbars load without a screen. A pending inventory update may predate that edit.
    @Inject(method = "handleSetCreativeModeSlot", at = @At("TAIL"))
    private void beyonddimensions$afterCreativeEdit(ServerboundSetCreativeModeSlotPacket packet, CallbackInfo ci)
    {
        if (player.hasInfiniteMaterials())
            ((InventoryWatch) player).beyonddimensions$confirmCreativeEdit();
    }
}
