package com.wintercogs.beyonddimensions.mixin;

import net.minecraft.world.entity.item.ItemEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.UUID;

@Mixin(ItemEntity.class)
public interface ItemEntityAccessor
{
    @Accessor("target")
    @Nullable UUID beyonddimensions$getTarget();
}
