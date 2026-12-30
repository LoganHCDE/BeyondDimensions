package com.wintercogs.beyonddimensions.mixin;

import com.mojang.datafixers.DataFixer;
import com.wintercogs.beyonddimensions.util.LegacyItemData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Carry the source version into mod data before Minecraft discards the file header. */
@Mixin(DataFixTypes.class)
public abstract class StorageDataVersionMixin
{
    @Inject(method = "update(Lcom/mojang/datafixers/DataFixer;Lnet/minecraft/nbt/CompoundTag;II)Lnet/minecraft/nbt/CompoundTag;", at = @At("RETURN"))
    private void beyonddimensions$rememberVersion(DataFixer fixer, CompoundTag original, int version, int target, CallbackInfoReturnable<CompoundTag> cir)
    {
        if (version >= target || version < LegacyItemData.VERSION_1_21_1)
            return;
        DataFixTypes type = (DataFixTypes) (Object) this;
        CompoundTag tag = cir.getReturnValue();
        if (type == DataFixTypes.SAVED_DATA_COMMAND_STORAGE)
        {
            if (tag.get("data") instanceof CompoundTag data && data.get("unified_storage") instanceof CompoundTag storage)
                LegacyItemData.markMissingVersion(storage, version);
        }
        else if (type == DataFixTypes.CHUNK)
        {
            for (Tag entry : tag.getListOrEmpty("block_entities"))
            {
                if (!(entry instanceof CompoundTag block))
                    continue;
                LegacyItemData.markItemVersions(block, version);
                if (!block.getStringOr("id", "").startsWith("beyonddimensions:"))
                    continue;
                if (block.contains("craft_items") && !block.contains("craft_items_version"))
                    block.putInt("craft_items_version", version);
                for (Tag child : block.values())
                    if (child instanceof CompoundTag storage && storage.contains("stacks"))
                        LegacyItemData.markMissingVersion(storage, version);
            }
        }
        else if (type == DataFixTypes.PLAYER || type == DataFixTypes.ENTITY_CHUNK)
            LegacyItemData.markItemVersions(tag, version);
    }
}
