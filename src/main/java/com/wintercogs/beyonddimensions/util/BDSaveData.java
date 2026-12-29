package com.wintercogs.beyonddimensions.util;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.wintercogs.beyonddimensions.api.storage.key.ErrorData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;

import java.util.List;

/**
 * Get NBT from {@link ValueInput}: storage handlers and machine settings still read and write {@link CompoundTag}
 */
public final class BDSaveData
{
    private static final MapCodec<CompoundTag> WHOLE = MapCodec.assumeMapUnsafe(CompoundTag.CODEC);

    /**
     * Replace stacks that cannot be read or written with error data in their original positions
     */
    public static final Codec<ItemStack> STACK_OR_ERROR = Codec.of(BDSaveData::encodeStack, Codec.withAlternative(
            Codec.withAlternative(ItemStack.OPTIONAL_CODEC, Codec.PASSTHROUGH.flatXmap(BDSaveData::parseOldStack, stack -> DataResult.error(() -> "Read only"))),
            Codec.PASSTHROUGH.xmap(unreadable -> ErrorData.wrapStack(unreadable.convert(NbtOps.INSTANCE).getValue()), stack -> new Dynamic<>(NbtOps.INSTANCE))));

    private BDSaveData()
    {
    }

    // If reading fails, try again as 1.21.1 data
    private static <T> DataResult<ItemStack> parseOldStack(Dynamic<T> stack)
    {
        Tag raw = stack.convert(NbtOps.INSTANCE).getValue();
        Tag updated = LegacyItemData.updateStack(raw, LegacyItemData.VERSION_1_21_1);
        return ItemStack.OPTIONAL_CODEC.parse(stack.getOps(), NbtOps.INSTANCE.convertTo(stack.getOps(), updated));
    }

    private static <T> DataResult<T> encodeStack(ItemStack stack, DynamicOps<T> ops, T prefix)
    {
        String reason;
        try
        {
            DataResult<T> result = ItemStack.OPTIONAL_CODEC.encode(stack, ops, prefix);
            if (result.isSuccess())
                return result;
            reason = result.error().map(DataResult.Error::message).orElse("unknown");
        }
        catch (RuntimeException e)
        {
            reason = e.toString();
        }
        return ItemStack.OPTIONAL_CODEC.encode(ErrorData.wrapUnsaved(stack, reason), ops, prefix);
    }

    /**
     * NBT under key, or empty NBT if absent
     */
    public static CompoundTag compound(ValueInput input, String key)
    {
        return input.read(key, CompoundTag.CODEC).orElseGet(CompoundTag::new);
    }

    /**
     * Whether input is a block entity written by 1.21.1. Only those block entity IDs have this suffix; see aliases in BDBlockEntities.
     */
    public static boolean isMachineFrom1211(ValueInput input)
    {
        return input.getStringOr("id", "").endsWith("_block_entity");
    }

    /**
     * Storage handler NBT under key; machines written by 1.21.1 record a data version used for conversion when reading
     */
    public static CompoundTag storage(ValueInput input, String key)
    {
        CompoundTag storage = compound(input, key);
        if (isMachineFrom1211(input))
            LegacyItemData.markVersion(storage, LegacyItemData.VERSION_1_21_1);
        return storage;
    }

    /**
     * Item stack list under key, written with data version version; replace unreadable stacks with error data
     */
    public static List<ItemStack> stacks(ValueInput input, String key, int version)
    {
        var ops = RegistryOps.create(NbtOps.INSTANCE, input.lookup());
        return whole(input).getListOrEmpty(key).stream()
                .map(stack -> STACK_OR_ERROR.parse(ops, LegacyItemData.updateStack(stack, version)).result().orElse(ItemStack.EMPTY))
                .toList();
    }

    /**
     * All contents of input
     */
    public static CompoundTag whole(ValueInput input)
    {
        return input.read(WHOLE).orElseGet(CompoundTag::new);
    }
}
