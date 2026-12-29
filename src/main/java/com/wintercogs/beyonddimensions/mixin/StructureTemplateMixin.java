package com.wintercogs.beyonddimensions.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.wintercogs.beyonddimensions.common.machine.MachineSides;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Fabric has no hook for a block entity placed by a mirrored structure; NeoForge calls applyStructureRotation there
 */
@Mixin(StructureTemplate.class)
public abstract class StructureTemplateMixin
{
    @WrapOperation(method = "placeInWorld", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/entity/BlockEntity;loadWithComponents(Lnet/minecraft/world/level/storage/ValueInput;)V"))
    private void beyonddimensions$mirrorSides(BlockEntity placed, ValueInput input, Operation<Void> original,
                                              @Local(argsOnly = true) StructurePlaceSettings settings)
    {
        original.call(placed, input);
        MachineSides.structurePlaced(placed, settings.getMirror());
    }
}
