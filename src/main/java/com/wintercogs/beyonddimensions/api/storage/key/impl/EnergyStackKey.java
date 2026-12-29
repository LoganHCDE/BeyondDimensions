package com.wintercogs.beyonddimensions.api.storage.key.impl;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.longtype.EnergyType;
import com.wintercogs.beyonddimensions.api.storage.key.IStackRender;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.render.EnergyStackKeyRender;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.stream.Stream;

public class EnergyStackKey extends LongStackKey<EnergyType>
{

    public static final Identifier ID = BeyondDimensions.makeId("stack_type/energy");

    /**
     * The singleton instance (no empty/non-empty distinction)
     */
    public static final EnergyStackKey INSTANCE = new EnergyStackKey();

    /**
     * Fieldless new format: decode returns the singleton directly and encode writes no keys
     */
    public static final MapCodec<EnergyStackKey> TYPE_CODEC = new MapCodec<>()
    {
        @Override
        public <T> DataResult<EnergyStackKey> decode(com.mojang.serialization.DynamicOps<T> ops,
                                                     com.mojang.serialization.MapLike<T> input)
        {
            return DataResult.success(EnergyStackKey.INSTANCE);
        }

        @Override
        public <T> com.mojang.serialization.RecordBuilder<T> encode(EnergyStackKey value,
                                                                    com.mojang.serialization.DynamicOps<T> ops,
                                                                    com.mojang.serialization.RecordBuilder<T> prefix)
        {
            return prefix; // Write no fields
        }

        @Override
        public <T> java.util.stream.Stream<T> keys(com.mojang.serialization.DynamicOps<T> ops)
        {
            return java.util.stream.Stream.empty();
        }
    };

    public static final Codec<EnergyStackKey> CODEC = TYPE_CODEC.codec();

    private EnergyStackKey()
    {
        this.stack = new EnergyType(0);
    }

    // ---- Required IStackKey implementation ----

    @Override
    public MapCodec<EnergyStackKey> codec()
    {
        return TYPE_CODEC;
    }

    @Override
    public @Nullable KeyAmount fromStackObject(Object stack)
    {
        if (stack instanceof EnergyType energyType)
            return new KeyAmount(EnergyStackKey.INSTANCE, energyType.getStackCount());
        return null;
    }

    @Override
    public Identifier getTypeID()
    {
        return ID;
    }

    @Override
    public long getVanillaMaxStackSize()
    {
        return 1000000;
    }

    /**
     * Allow conversion from EnergyType or a number (amount is meaningless) to the same Key instance
     */
    @Override
    public @Nullable EnergyStackKey fromSourceObject(Object key, DataComponentPatch ignored)
    {
        if (key instanceof EnergyType || key instanceof Number)
        {
            return INSTANCE;
        }
        return null;
    }

    @Override
    public @NotNull EnergyType getSource()
    {
        return this.stack;
    }

    @Override
    public String getModId()
    {
        return "NeoForge";
    }

    @Override
    public EnergyStackKey getEmpty()
    {
        return EnergyStackKey.INSTANCE;
    }

    @Override
    public EnergyType getEmptyStack()
    {
        return new EnergyType(0);
    }

    @Override
    public boolean hasTag(TagKey<?> tagKey)
    {
        return false;
    }

    @Override
    public Stream<? extends TagKey<?>> getTags()
    {
        return Stream.empty();
    }

    // ---- Network serialization ----
    // Write only typeId; deserialize returns the singleton directly

    @Override
    public void serialize(RegistryFriendlyByteBuf buf)
    {
    }

    @Override
    public @NotNull EnergyStackKey deserialize(RegistryFriendlyByteBuf buf)
    {
        return INSTANCE;
    }

    // ---- NBT read/write ----
    // Write only Type; reading returns the singleton. Legacy LongType is a plain long and can be ignored.

    @Override
    public @NotNull CompoundTag serializeNBT(HolderLookup.Provider levelRegistryAccess)
    {
        return new CompoundTag();
    }

    @Override
    public @NotNull EnergyStackKey deserializeNBT(CompoundTag nbt, HolderLookup.Provider levelRegistryAccess)
    {
        // Both old and new forms become the singleton Key (legacy Amount belongs to the value, not the Key)
        return INSTANCE;
    }

    // ---- Rendering support ----

    @Override
    public @NotNull IStackRender getRender()
    {
        return EnergyStackKeyRender.INSTANCE;
    }
}