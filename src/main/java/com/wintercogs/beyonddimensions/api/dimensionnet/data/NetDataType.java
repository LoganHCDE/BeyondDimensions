package com.wintercogs.beyonddimensions.api.dimensionnet.data;

import com.mojang.serialization.Codec;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.registry.BDRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.BinaryOperator;
import java.util.function.Supplier;

/**
 * A data type attached to a dimensional network. Addons register it with {@link BDRegistries#NET_DATA_TYPE_KEY}; it saves with the network:
 * <pre>{@code
 * public static final DeferredRegister<NetDataType<?>> NET_DATA =
 *         DeferredRegister.create(BDRegistries.NET_DATA_TYPE_KEY, "myaddon");
 * public static final Supplier<NetDataType<Upgrades>> UPGRADES = NET_DATA.register("upgrades",
 *         () -> NetDataType.builder(Upgrades::empty)
 *                 .codec(Upgrades.CODEC)
 *                 .merge(Upgrades::combine)
 *                 .build());
 *
 * Upgrades upgrades = net.getOrCreateData(UPGRADES.get());
 * net.updateData(UPGRADES.get(), u -> u.withSpeed(3));
 * }</pre>
 * Values should be immutable and changed via {@link DimensionsNet#setData} or {@link DimensionsNet#updateData}; after mutating a mutable value call
 * {@link DimensionsNet#setDirty()}. Data is server-only; addons must sync it themselves for client display.
 * <p>
 * Without a codec, data is memory-only, not saved, and changes do not mark the network dirty. Suitable for caches and recent records.
 * <p>
 * Unregistered types in saves (missing addons) are retained unchanged and restored when reinstalled; registered types that fail parsing are quarantined without overwrite.
 */
public final class NetDataType<T>
{
    private final Supplier<T> defaultValue;
    private final Codec<T> codec;
    private final BinaryOperator<T> merge;

    private NetDataType(Supplier<T> defaultValue, Codec<T> codec, BinaryOperator<T> merge)
    {
        this.defaultValue = defaultValue;
        this.codec = codec;
        this.merge = merge;
    }

    /**
     * @param defaultValue initial value when the network has no such data
     */
    public static <T> Builder<T> builder(Supplier<T> defaultValue)
    {
        return new Builder<>(Objects.requireNonNull(defaultValue));
    }

    public T createDefault()
    {
        return Objects.requireNonNull(defaultValue.get(), "NetDataType default value");
    }

    /**
     * Codec for saving and loading; null for memory-only data
     */
    public @Nullable Codec<T> codec()
    {
        return codec;
    }

    /**
     * Whether to save with the network
     */
    public boolean isPersistent()
    {
        return codec != null;
    }

    /**
     * Called when two networks merge
     *
     * @param kept value in the retained network
     * @param absorbed value in the network being merged and then destroyed
     * @return retained value after merging
     */
    public T merge(T kept, T absorbed)
    {
        return Objects.requireNonNull(merge.apply(kept, absorbed), "NetDataType merge result");
    }

    public static final class Builder<T>
    {
        private final Supplier<T> defaultValue;
        private Codec<T> codec;
        private BinaryOperator<T> merge;

        private Builder(Supplier<T> defaultValue)
        {
            this.defaultValue = defaultValue;
        }

        /**
         * Codec for saving and loading; data is memory-only if absent
         */
        public Builder<T> codec(Codec<T> codec)
        {
            this.codec = Objects.requireNonNull(codec);
            return this;
        }

        /**
         * Required merge function for when both networks have this data
         */
        public Builder<T> merge(BinaryOperator<T> merge)
        {
            this.merge = Objects.requireNonNull(merge);
            return this;
        }

        /**
         * @throws IllegalStateException no merge function was supplied
         */
        public NetDataType<T> build()
        {
            if (merge == null)
                throw new IllegalStateException("NetDataType needs a merge function");
            return new NetDataType<>(defaultValue, codec, merge);
        }
    }
}
