package com.wintercogs.beyonddimensions.api.machine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.wintercogs.beyonddimensions.api.registry.BDRegistries;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * A machine setting registered with {@link BDRegistries#MACHINE_SETTING_KEY}: value type and codec, default, display text and editing method.
 * Values should be immutable and codecs should not depend on registry context
 */
public final class MachineSetting<T>
{
    private final Codec<T> codec;
    private final T defaultValue;
    private final String labelKey;
    private final @Nullable String hintKey;
    private final SettingEditor<T> editor;
    private final List<Function<CompoundTag, Optional<T>>> legacyTags;
    private final List<Supplier<? extends DataComponentType<T>>> legacyComponents;

    private MachineSetting(Builder<T> builder)
    {
        this.codec = builder.codec;
        this.defaultValue = builder.defaultValue;
        this.labelKey = builder.labelKey;
        this.hintKey = builder.hintKey;
        this.editor = builder.editor;
        this.legacyTags = List.copyOf(builder.legacyTags);
        this.legacyComponents = List.copyOf(builder.legacyComponents);
    }

    public static <T> Builder<T> builder(Codec<T> codec, T defaultValue)
    {
        return new Builder<>(codec, defaultValue);
    }

    /**
     * Setting saved by enum name
     */
    public static <E extends Enum<E>> Builder<E> enumeration(Class<E> type, E defaultValue)
    {
        Codec<E> codec = Codec.STRING.comapFlatMap(name -> {
            try
            {
                return DataResult.success(Enum.valueOf(type, name));
            }
            catch (IllegalArgumentException e)
            {
                return DataResult.error(() -> "Unknown " + type.getSimpleName() + ": " + name);
            }
        }, Enum::name);
        return new Builder<>(codec, defaultValue);
    }

    /**
     * Enum value in language keys: lowercase enum name
     */
    public static String lowercase(Enum<?> value)
    {
        return value.name().toLowerCase(Locale.ROOT);
    }

    public Codec<T> codec()
    {
        return codec;
    }

    public T defaultValue()
    {
        return defaultValue;
    }

    /**
     * Translation key for the setting name; machine types can override it
     */
    public String labelKey()
    {
        return labelKey;
    }

    /**
     * Translation key for the description below the setting name, or null if absent; machine types can override it
     */
    public @Nullable String hintKey()
    {
        return hintKey;
    }

    public SettingEditor<T> editor()
    {
        return editor;
    }

    /**
     * Value in a legacy block entity save: use the first readable form in registration order
     */
    public Optional<T> readLegacy(CompoundTag tag)
    {
        for (Function<CompoundTag, Optional<T>> reader : legacyTags)
        {
            Optional<T> value = reader.apply(tag);
            if (value.isPresent())
                return value;
        }
        return Optional.empty();
    }

    /**
     * Value on a legacy item: settings used to be separate data components
     */
    public Optional<T> readLegacy(ItemStack stack)
    {
        for (Supplier<? extends DataComponentType<T>> component : legacyComponents)
        {
            T value = stack.get(component.get());
            if (value != null)
                return Optional.of(value);
        }
        return Optional.empty();
    }

    /**
     * Data components that stored this setting on legacy items, removed after migration to the new format
     */
    public List<DataComponentType<T>> legacyComponents()
    {
        List<DataComponentType<T>> out = new ArrayList<>(legacyComponents.size());
        for (Supplier<? extends DataComponentType<T>> component : legacyComponents)
            out.add(component.get());
        return out;
    }

    @Override
    public String toString()
    {
        return "MachineSetting[" + BDRegistries.MACHINE_SETTINGS.get().getKey(this) + "]";
    }

    public static final class Builder<T>
    {
        private final Codec<T> codec;
        private final T defaultValue;
        private String labelKey;
        private @Nullable String hintKey;
        private SettingEditor<T> editor;
        private final List<Function<CompoundTag, Optional<T>>> legacyTags = new ArrayList<>();
        private final List<Supplier<? extends DataComponentType<T>>> legacyComponents = new ArrayList<>();

        private Builder(Codec<T> codec, T defaultValue)
        {
            this.codec = Objects.requireNonNull(codec);
            this.defaultValue = Objects.requireNonNull(defaultValue);
        }

        public Builder<T> label(String labelKey)
        {
            this.labelKey = Objects.requireNonNull(labelKey);
            return this;
        }

        public Builder<T> hint(String hintKey)
        {
            this.hintKey = hintKey;
            return this;
        }

        public Builder<T> editor(SettingEditor<T> editor)
        {
            this.editor = Objects.requireNonNull(editor);
            return this;
        }

        /**
         * Legacy versions stored this setting under key in block entity NBT, using the current codec format
         */
        public Builder<T> legacyKey(String key)
        {
            return legacy(tag -> {
                Tag raw = tag.get(key);
                if (raw == null)
                    return Optional.empty();
                return codec.parse(NbtOps.INSTANCE, raw).result();
            });
        }

        /**
         * Another legacy format; return empty if it cannot be read
         */
        public Builder<T> legacy(Function<CompoundTag, Optional<T>> reader)
        {
            legacyTags.add(Objects.requireNonNull(reader));
            return this;
        }

        /**
         * Legacy items stored this setting in a separate data component
         */
        public Builder<T> legacyComponent(Supplier<? extends DataComponentType<T>> component)
        {
            legacyComponents.add(Objects.requireNonNull(component));
            return this;
        }

        /**
         * @throws IllegalStateException if the setting name or editor is missing
         */
        public MachineSetting<T> build()
        {
            if (labelKey == null)
                throw new IllegalStateException("MachineSetting needs a label");
            if (editor == null)
                throw new IllegalStateException("MachineSetting needs an editor");
            if (!editor.accepts(defaultValue))
                throw new IllegalStateException("MachineSetting default value is not accepted by its editor: " + defaultValue);
            return new MachineSetting<>(this);
        }
    }
}
