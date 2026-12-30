package com.wintercogs.beyonddimensions.mixin;

import net.minecraft.world.Container;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.fabricmc.fabric.impl.transfer.item.ContainerStorageImpl", remap = false)
public interface ContainerStorageAccessor
{
    @Accessor("container")
    Container beyonddimensions$container();
}
