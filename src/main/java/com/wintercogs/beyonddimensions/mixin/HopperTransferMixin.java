package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.api.capability.helper.unordered.ItemUnifiedStorageHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.fabricmc.fabric.api.transfer.v1.item.ContainerStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.vehicle.minecart.MinecartHopper;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Predicate;

@Mixin(value = StorageUtil.class, remap = false)
abstract class HopperTransferMixin
{
    @WrapOperation(method = "move", at = @At(value = "INVOKE",
            target = "Lnet/fabricmc/fabric/api/transfer/v1/storage/Storage;nonEmptyViews()Ljava/lang/Iterable;"))
    private static Iterable<?> beyonddimensions$hopperViews(Storage<?> source, Operation<Iterable<?>> original,
                                                            Storage<?> from, Storage<?> to, Predicate<?> filter,
                                                            long amount, TransactionContext transaction)
    {
        if (amount == 1 && transaction == null && source == from
                && source instanceof ItemUnifiedStorageHandler items && source.getClass() == ItemUnifiedStorageHandler.class
                && to instanceof ContainerStorageAccessor target
                && target.beyonddimensions$container() instanceof Hopper hopper
                && (hopper.getClass() == HopperBlockEntity.class || hopper.getClass() == MinecartHopper.class) && to == ContainerStorage.of(hopper, Direction.UP))
            return items.hopperViews(hopper);
        return original.call(source);
    }
}
