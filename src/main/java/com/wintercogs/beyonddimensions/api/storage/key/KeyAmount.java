package com.wintercogs.beyonddimensions.api.storage.key;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import org.jetbrains.annotations.NotNull;

/**
 * A very lightweight record containing key and amount
 * <p>
 * Generally used only as an external read-only view
 */
public record KeyAmount(@NotNull IStackKey<?> key, long amount)
{
    private static final MapCodec<KeyAmount> TYPE_CODEC = RecordCodecBuilder.mapCodec(inst ->
            inst.group(
                    IStackKey.CODEC.fieldOf("key").forGetter(KeyAmount::key),
                    Codec.LONG.fieldOf("amount").forGetter(KeyAmount::amount)
            ).apply(inst, KeyAmount::new)
    );

    public static final Codec<KeyAmount> CODEC = TYPE_CODEC.codec();

    public static final StreamCodec<RegistryFriendlyByteBuf, KeyAmount> STREAM_CODEC =
            StreamCodec.composite(
                    IStackKey.STREAM_CODEC,
                    KeyAmount::key,
                    ByteBufCodecs.VAR_LONG,
                    KeyAmount::amount,
                    KeyAmount::new
            );

    public boolean isEmpty()
    {
        return amount <= 0L || key.isEmpty();
    }

    /**
     * Return a copy of the actual stack represented by this key-value pair; stacks without long counts may be capped at the int limit
     */
    public Object toStack()
    {
        return key.copyStackWithCount(amount);
    }
}
