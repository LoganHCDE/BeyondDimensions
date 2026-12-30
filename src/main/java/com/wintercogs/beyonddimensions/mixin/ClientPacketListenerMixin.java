package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.client.CreativeEdits;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import java.util.ArrayList;
import java.util.List;

@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin
{
    // Vanilla also copies late container slots into the creative inventory's
    // remote state. A terminal index can be far outside the inventory.
    @Inject(method = "handleContainerSetSlot", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/game/ClientboundContainerSetSlotPacket;getItem()Lnet/minecraft/world/item/ItemStack;"))
    private void beyonddimensions$checkCreativeSlot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci)
    {
        if (!(Minecraft.getInstance().gui.screen() instanceof CreativeEdits screen)) return;
        if (packet.getContainerId() != 0)
            ci.cancel();
        else if (packet.getSlot() >= 0)
            // Pickups and commands update individual inventory slots even while the picker is open.
            screen.beyonddimensions$editedSlots().clear(packet.getSlot());
    }

    // The creative cursor exists only on the client. A snapshot in flight when
    // the picker opened also predates the edits made in that screen.
    @ModifyArgs(method = "handleContainerContent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/InventoryMenu;initializeContents(ILjava/util/List;Lnet/minecraft/world/item/ItemStack;)V"))
    private void beyonddimensions$keepCreativeEdits(Args args)
    {
        Minecraft minecraft = Minecraft.getInstance();
        if (!(minecraft.gui.screen() instanceof CreativeEdits screen)) return;
        var menu = minecraft.player.inventoryMenu;
        args.set(2, menu.getCarried());
        var edits = screen.beyonddimensions$editedSlots();
        if (edits.isEmpty()) return;
        List<ItemStack> items = new ArrayList<>(args.<List<ItemStack>>get(1));
        edits.stream().filter(i -> i < items.size()).forEach(i -> items.set(i, menu.getSlot(i).getItem()));
        args.set(1, items);
    }
}
