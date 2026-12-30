package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.common.init.BDCapabilities;
import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu;
import com.wintercogs.beyonddimensions.common.menu.InventoryWatch;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin implements InventoryWatch
{
    // Import saved work areas once when a player switches loaders.
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void beyonddimensions$readOtherLoaders(ValueInput input, CallbackInfo ci)
    {
        BDCapabilities.readOtherLoaders((ServerPlayer) (Object) this, input);
    }

    @Unique private int beyonddimensions$watchTicks;
    @Unique private int beyonddimensions$confirmTicks;
    @Unique private int beyonddimensions$droppedSlots;

    @Inject(method = "doCloseContainer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;removed(Lnet/minecraft/world/entity/player/Player;)V",
            shift = At.Shift.AFTER))
    private void beyonddimensions$watchInventory(CallbackInfo ci)
    {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (player.containerMenu instanceof BDBaseMenu)
            beyonddimensions$watchTicks = 200;
        else if (beyonddimensions$watchTicks > 0 && player.containerMenu == player.inventoryMenu)
            beyonddimensions$replyAfterClose = true;
    }

    @Unique private boolean beyonddimensions$replyAfterClose;

    // A reply to the active menu can arrive after the client closed it. Wait until
    // vanilla has copied the remote slots before sending the final inventory.
    @Inject(method = "doCloseContainer", at = @At("RETURN"))
    private void beyonddimensions$replyAfterClose(CallbackInfo ci)
    {
        if (!beyonddimensions$replyAfterClose) return;
        beyonddimensions$replyAfterClose = false;
        // The chest may have stayed open past the original watch. Confirm drops and edits that cross this reply.
        beyonddimensions$watchTicks = Math.max(beyonddimensions$watchTicks, 60);
        ((ServerPlayer) (Object) this).inventoryMenu.sendAllDataToRemote();
    }

    @Override
    public void beyonddimensions$confirmCreativeEdit()
    {
        if (beyonddimensions$watchTicks > 0) beyonddimensions$confirmTicks = 5;
    }

    // Q has no state ID. Vanilla marks the drop as already seen, even if an older
    // inventory update is still on its way. Confirm each affected slot after the burst.
    @Inject(method = "drop(Z)V", at = @At("RETURN"))
    private void beyonddimensions$rememberDrop(boolean all, CallbackInfo ci)
    {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (beyonddimensions$watchTicks == 0 && !(player.containerMenu instanceof BDBaseMenu)) return;
        beyonddimensions$droppedSlots |= 1 << player.getInventory().getSelectedSlot();
        beyonddimensions$confirmTicks = 5;
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void beyonddimensions$confirmInventory(CallbackInfo ci)
    {
        if (beyonddimensions$watchTicks > 0) beyonddimensions$watchTicks--;
        if (beyonddimensions$confirmTicks == 0 || --beyonddimensions$confirmTicks != 0) return;
        ServerPlayer player = (ServerPlayer) (Object) this;
        // A pending chest click must see a new revision for the chest itself.
        // Updating the inventory alone would undo the click on the client.
        if (player.containerMenu != player.inventoryMenu && !(player.containerMenu instanceof BDBaseMenu))
        {
            beyonddimensions$droppedSlots = 0;
            beyonddimensions$replyAfterClose = true;
            player.containerMenu.sendAllDataToRemote();
            return;
        }
        var inventory = player.getInventory();
        var menu = player.inventoryMenu;
        // Only the full inventory update protects newer creative edits.
        if (player.hasInfiniteMaterials())
        {
            beyonddimensions$droppedSlots = 0;
            menu.sendAllDataToRemote();
            return;
        }
        while (beyonddimensions$droppedSlots != 0)
        {
            int slot = Integer.numberOfTrailingZeros(beyonddimensions$droppedSlots);
            beyonddimensions$droppedSlots &= ~(1 << slot);
            menu.findSlot(inventory, slot).ifPresent(index -> player.connection.send(
                    new ClientboundContainerSetSlotPacket(menu.containerId, menu.incrementStateId(), index, inventory.getItem(slot))));
        }
    }
}
