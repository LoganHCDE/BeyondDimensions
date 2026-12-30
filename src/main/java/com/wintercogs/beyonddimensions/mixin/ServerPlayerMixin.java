package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.api.dimensionnet.PlayerMoves;
import com.wintercogs.beyonddimensions.common.init.BDCapabilities;
import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu;
import com.wintercogs.beyonddimensions.common.menu.InventoryWatch;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.util.Prediction;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ArmorStandItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.EndCrystalItem;
import net.minecraft.world.item.HangingEntityItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin implements InventoryWatch
{
    // Import saved work areas once when a player switches loaders.
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void beyonddimensions$readOtherLoaders(ValueInput input, CallbackInfo ci)
    {
        BDCapabilities.readOtherLoaders((ServerPlayer) (Object) this, input);
    }

    @Inject(method = "initMenu", at = @At("TAIL"))
    private void beyonddimensions$watchMoves(AbstractContainerMenu menu, CallbackInfo ci)
    {
        PlayerMoves.onMenuOpened((ServerPlayer) (Object) this, menu);
    }

    @Inject(method = "doCloseContainer", at = @At("HEAD"))
    private void beyonddimensions$onMenuClosing(CallbackInfo ci)
    {
        ServerPlayer player = (ServerPlayer) (Object) this;
        PlayerMoves.onMenuClosing(player, player.containerMenu);
    }

    @Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/util/Prediction;)Lnet/minecraft/world/entity/item/ItemEntity;", at = @At("RETURN"))
    private void beyonddimensions$onItemDropped(ItemStack stack, boolean thrownFromHand, Prediction prediction, CallbackInfoReturnable<ItemEntity> cir)
    {
        if (cir.getReturnValue() != null)
            PlayerMoves.onDrop((ServerPlayer) (Object) this, cir.getReturnValue());
    }

    // Placing a boat or throwing a trident transfers an item to an entity without calling drop().
    // Minecraft records the item use at the time of the action, even if the player has already switched slots.
    @Inject(method = "awardStat", at = @At("HEAD"))
    private void beyonddimensions$onEntityItemUsed(Stat<?> stat, int amount, CallbackInfo ci)
    {
        if (stat.getType() != Stats.ITEM_USED || amount <= 0)
            return;
        Object item = stat.getValue();
        if (item instanceof BoatItem || item instanceof MinecartItem || item instanceof TridentItem
                || item instanceof HangingEntityItem || item instanceof ArmorStandItem || item instanceof EndCrystalItem
                || item instanceof MobBucketItem || item instanceof SpawnEggItem)
            PlayerMoves.onItemGivenAway((ServerPlayer) (Object) this);
    }

    @Inject(method = "die", at = @At("HEAD"))
    private void beyonddimensions$onInventoryDropped(DamageSource source, CallbackInfo ci)
    {
        PlayerMoves.onItemGivenAway((ServerPlayer) (Object) this);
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
