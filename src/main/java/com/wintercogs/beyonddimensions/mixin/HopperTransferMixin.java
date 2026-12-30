package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.api.capability.helper.unordered.ItemUnifiedStorageHandler;
import net.minecraft.world.entity.vehicle.minecart.MinecartHopper;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.VanillaInventoryCodeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = VanillaInventoryCodeHooks.class, remap = false)
abstract class HopperTransferMixin
{
    @ModifyVariable(method = "extractHook", at = @At("HEAD"), argsOnly = true)
    private static ResourceHandler<ItemResource> beyonddimensions$hopperSource(ResourceHandler<ItemResource> source, Hopper hopper)
    {
        if (source instanceof ItemUnifiedStorageHandler items && source.getClass() == ItemUnifiedStorageHandler.class
                && (hopper.getClass() == HopperBlockEntity.class || hopper.getClass() == MinecartHopper.class))
            return items.forHopper(hopper);
        return source;
    }
}
