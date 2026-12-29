package com.wintercogs.beyonddimensions.api.storage.key;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.stream.Stream;

/**
 * Resource Key, a unique identifier for one resource; implementations must be immutable
 */
public interface IStackKey<T>
{
    /**
     * Strict CODEC dispatched to subclasses through StackKeyRegistry; parsing fails for unregistered types or invalid data (and may throw)
     */
    public static final Codec<IStackKey<?>> STRICT_CODEC = Identifier.CODEC
            .dispatch(
                    "type",
                    IStackKey::getTypeId,  // Dispatch to the concrete implementation codec
                    id -> {
                        IStackKey<?> type = StackKeyRegistry.getType(id);
                        return type.codec(); // MapCodec for this type
                    }
            );

    /**
     * CODEC for saves: wraps unparseable resources as error data instead of failing and tries to restore error data, see {@link ErrorData}
     */
    public static final Codec<IStackKey<?>> CODEC = ErrorData.lenient(STRICT_CODEC);

    /*
     * Stream codec definition, dispatched to subclasses through StackKeyRegistry
     */
    public static final StreamCodec<RegistryFriendlyByteBuf, IStackKey<?>> STREAM_CODEC = new StreamCodec<>()
    {
        @Override
        public void encode(RegistryFriendlyByteBuf buf, IStackKey<?> key)
        {
            // Write type id first
            buf.writeIdentifier(key.getTypeId());
            // Then write payload (implemented by each subclass; do not write typeId again)
            key.serialize(buf);
        }

        @Override
        public @NotNull IStackKey<?> decode(RegistryFriendlyByteBuf buf)
        {
            // Read type id first
            Identifier typeId = buf.readIdentifier();
            // Find the corresponding type prototype/factory through the registry
            IStackKey<?> typePrototype = StackKeyRegistry.getType(typeId);
            // Let the corresponding type read the payload and return a concrete instance
            return typePrototype.deserialize(buf);
        }
    };

    /**
     * Get the unique type identifier, e.g. (beyonddimension:stack_type/item), where beyonddimension is this mod ID and item is the supported Stack type for vanilla Item
     */
    Identifier getTypeId();

    /*
     * Supply the concrete codec to the IStackKey Codec
     */
    MapCodec<? extends IStackKey<T>> codec();

    /**
     * Convert a concrete stack to KeyAmount, e.g. ItemStack->KeyAmount(ItemStackKey,Long)
     * <p>
     * Return null if the current instance cannot perform the conversion
     */
    @Nullable KeyAmount fromStackObject(Object stack);

    /**
     * Build an instance from an unknown Object; return null if it is invalid
     *
     * @param key                like Item
     * @param dataComponentPatch data components
     * @return something like ItemStack
     */
    @Nullable IStackKey<T> fromSourceObject(Object key, DataComponentPatch dataComponentPatch);

    /**
     * For example, ItemStackKey returns ItemStack; return a cached object for performance
     * <p>
     * The returned object should always have count 1; callers must set any other count themselves
     * <p>
     * Do not modify components of a stack that has them!
     */
    T getReadOnlyStack();

    /**
     * Get the stack type, e.g. ItemStackKey returns ItemStack.class
     */
    Class<T> getStackClass();

    /**
     * Get the root, e.g. ItemStackType returns its stored Item
     */
    @NotNull Object getSource();

    /**
     * Get the root type, e.g. ItemStackType returns Item.class
     */
    Class<?> getSourceClass();

    /**
     * Get the mod id owning the resource
     */
    String getModId();

    /**
     * Get the resource's own id, such as an item or fluid id; resources without a registry, such as energy, default to {@link #getTypeId()}
     */
    default Identifier getSourceId()
    {
        return getTypeId();
    }

    /**
     * Whether the stack is empty
     */
    boolean isEmpty();

    /**
     * Get the empty stack key for this type, e.g. ItemStackKey.getEmpty returns ItemStackKey.EMPTY
     */
    IStackKey<T> getEmpty();

    /**
     * Get the empty instance of the stored type, e.g. ItemStackKey returns ItemStack.EMPTY
     */
    T getEmptyStack();

    /**
     * Copy the stored stack with count 1
     */
    T copyStack();

    /**
     * Copy the stored stack with the specified count
     */
    T copyStackWithCount(long count);

    /**
     * What is the maximum stack size for the stored stack in a vanilla container such as a chest?
     */
    long getVanillaMaxStackSize();

    /**
     * Desired maximum stack size for the stored stack
     */
    long getCustomMaxStackSize();

    /**
     * Does this stack have this tag?
     */
    boolean hasTag(TagKey<?> tagKey);

    /**
     * Tags of this stack
     */
    Stream<? extends TagKey<?>> getTags();

    /**
     * Check whether two instances fuzzy-match, e.g. whether two items are the same item regardless of NBT and other data
     */
    boolean isSame(IStackKey<?> other);

    /**
     * Fuzzy matching group: two keys for which {@link #isSame} is true must have equal type ids and groups. Defaults to {@link #getSource()}.
     */
    default Object fuzzyGroup()
    {
        return getSource();
    }

    /**
     * Check whether two instances match exactly, e.g. whether two items have the same type, NBT and other data
     */
    boolean isSameTypeSameComponents(IStackKey<?> other);

    /**
     * Network serialization: write only this type's payload
     */
    void serialize(RegistryFriendlyByteBuf buf);

    /**
     * Network deserialization: handle only this type's payload
     */
    @NotNull IStackKey<T> deserialize(RegistryFriendlyByteBuf buf);

    /**
     * NBT serialization
     */
    @NotNull CompoundTag serializeNBT(HolderLookup.Provider levelRegistryAccess);

    /**
     * NBT deserialization
     */
    @NotNull IStackKey<T> deserializeNBT(CompoundTag nbt, HolderLookup.Provider levelRegistryAccess);

    /**
     * Get the corresponding renderer; call only on the client
     */
    @NotNull IStackRender getRender();

    /**
     * Get a stack for rendering only, returning a cached one where possible for performance
     * <p>
     * May behave like GetReadOnly, but can return a separate cached copy to distinguish uses
     */
    @NotNull T getRenderStack();

    /**
     * Require a hash code override
     */
    int hashCode();

    /**
     * Require an equals override
     */
    boolean equals(Object other);

}
