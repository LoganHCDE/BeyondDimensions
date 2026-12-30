package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.common.init.BDBlocks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayerGameMode.class)
abstract class SpectatorMenuMixin
{
    // Vanilla opens a bare provider for spectators. These menus need the normal access checks and loader opening data.
    @Inject(method = "useItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getMenuProvider(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/MenuProvider;"),
            cancellable = true)
    private void beyonddimensions$viewMenu(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
                                          BlockHitResult hit, CallbackInfoReturnable<InteractionResult> result)
    {
        if (!player.isSpectator() || player.isShiftKeyDown()) return;
        var state = level.getBlockState(hit.getBlockPos());
        if (state.is(BDBlocks.NET_TERMINAL_BLOCK.get()) || state.is(BDBlocks.NET_CONTROL.get())
                || state.is(BDBlocks.NET_INTERFACE.get()) || state.is(BDBlocks.NET_ENERGY_PATHWAY.get())
                || state.is(BDBlocks.NET_PUMP_BLOCK.get()) || state.is(BDBlocks.NET_HOPPER_BLOCK.get())
                || state.is(BDBlocks.NET_FURNACE_BLOCK.get()) || state.is(BDBlocks.NET_BLAST_FURNACE_BLOCK.get())
                || state.is(BDBlocks.NET_SMOKER_BLOCK.get()) || state.is(BDBlocks.NET_STOCK_EMITTER.get()))
            result.setReturnValue(state.useWithoutItem(level, player, hit));
    }
}
