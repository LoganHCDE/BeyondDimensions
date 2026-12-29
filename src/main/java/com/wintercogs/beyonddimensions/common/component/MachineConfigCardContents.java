package com.wintercogs.beyonddimensions.common.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.wintercogs.beyonddimensions.api.machine.MachineType;
import com.wintercogs.beyonddimensions.api.registry.BDRegistries;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Configuration saved by a configuration card: machine type and the configuration exported by that machine
 */
public record MachineConfigCardContents(Identifier machineType, CompoundTag config)
{
    public static final Codec<MachineConfigCardContents> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Identifier.CODEC.fieldOf("machine").forGetter(MachineConfigCardContents::machineType),
            CompoundTag.CODEC.fieldOf("config").forGetter(MachineConfigCardContents::config)
    ).apply(instance, MachineConfigCardContents::new));

    public static final StreamCodec<ByteBuf, MachineConfigCardContents> STREAM_CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC, MachineConfigCardContents::machineType,
            ByteBufCodecs.COMPOUND_TAG, MachineConfigCardContents::config,
            MachineConfigCardContents::new);

    public MachineConfigCardContents
    {
        config = config.copy();
    }

    @Override
    public CompoundTag config()
    {
        return config.copy();
    }

    /**
     * Machine type recorded on the card; null if the corresponding mod has been removed
     */
    public @Nullable MachineType type()
    {
        return BDRegistries.MACHINE_TYPES.get().getValue(machineType);
    }
}
