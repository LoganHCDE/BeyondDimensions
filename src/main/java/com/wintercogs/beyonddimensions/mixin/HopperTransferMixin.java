package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.api.capability.helper.unordered.ItemUnifiedStorageHandler;
import net.minecraft.world.entity.vehicle.minecart.MinecartHopper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.VanillaInventoryCodeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = VanillaInventoryCodeHooks.class, remap = false)
abstract class HopperTransferMixin
{
    @ModifyVariable(method = "extractHook", at = @At("STORE"), ordinal = 0)
    private static IItemHandler beyonddimensions$hopperSource(IItemHandler source, Level level, Hopper hopper)
    {
        if (source instanceof ItemUnifiedStorageHandler items && source.getClass() == ItemUnifiedStorageHandler.class
                && (hopper.getClass() == HopperBlockEntity.class || hopper.getClass() == MinecartHopper.class))
            return items.forHopper(hopper);
        return source;
    }
}
