package com.wintercogs.beyonddimensions.api.storage.key;

import com.mojang.datafixers.util.Pair;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.init.BDDataComponents;
import com.wintercogs.beyonddimensions.common.init.BDItems;
import com.wintercogs.beyonddimensions.util.LegacyItemData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Error data: resource keys unparseable from a save are wrapped unchanged in a {@code beyonddimensions:error_data} item and retained in storage.
 * Loading retries the wrapped data and restores the original resource on success.
 * Keys nested too deep for a save file are written the same way, with their data as bytes.
 */
public final class ErrorData
{
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String RAW = "raw";
    private static final String SOURCE = "source";
    private static final String OVERFLOW = "beyonddimensions:overflow";
    private static final String PACKED = "packed";
    private static final String DATA_VERSION = "data_version";

    // Minecraft reads at most 512 levels of NBT, and one deeper entry makes the whole file unreadable. The rest is for what surrounds the key.
    private static final int MAX_SAVED_DEPTH = 300;
    // Packed keys inside a packed key stay wrapped. Reading everything at once would overflow the stack.
    private static final ThreadLocal<Boolean> UNPACKING = ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<Report> REPORT = new ThreadLocal<>();

    private ErrorData()
    {
    }

    /**
     * Wrap raw data as an error-data resource key
     */
    public static ItemStackKey wrap(Tag raw)
    {
        CompoundTag holder = new CompoundTag();
        holder.put(RAW, raw.copy());
        ItemStack stack = new ItemStack(BDItems.ERROR_DATA.get());
        stack.set(BDDataComponents.ERROR_DATA.get(), holder);
        return new ItemStackKey(stack);
    }

    // Keep the key inside a separate compound so older readers cannot automatically merge it again.
    public static ItemStackKey overflow(IStackKey<?> key, Tag encoded, int part)
    {
        CompoundTag data = new CompoundTag();
        data.put(OVERFLOW, encoded);
        data.putString(SOURCE, key.getSourceId().toString());
        data.putInt("part", part);
        return wrap(data);
    }

    public static @Nullable Tag overflowKey(IStackKey<?> key)
    {
        return raw(key) instanceof CompoundTag data ? data.get(OVERFLOW) : null;
    }

    // Write a deep key as bytes, which add no levels to the file. Its type and source stay visible in case it cannot be restored.
    private static ItemStackKey pack(IStackKey<?> key, CompoundTag encoded) throws IOException
    {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        NbtIo.write(encoded, new DataOutputStream(bytes));
        CompoundTag data = new CompoundTag();
        data.putString("type", key.getTypeId().toString());
        data.putString(SOURCE, key.getSourceId().toString());
        data.putInt(DATA_VERSION, LegacyItemData.currentVersion());
        data.putByteArray(PACKED, bytes.toByteArray());
        return wrap(data);
    }

    private static byte @Nullable [] packed(@Nullable Tag raw)
    {
        return raw instanceof CompoundTag data ? data.getByteArray(PACKED).orElse(null) : null;
    }

    // Saved data of a key written by pack
    private static Tag unpack(Tag raw, byte[] bytes) throws IOException
    {
        Tag key = NbtIo.read(new DataInputStream(new ByteArrayInputStream(bytes)), NbtAccounter.unlimitedHeap());
        return LegacyItemData.updateKey(key, ((CompoundTag) raw).getIntOr(DATA_VERSION, LegacyItemData.currentVersion()));
    }

    private static boolean isDeeperThan(Tag tag, int levels)
    {
        if (!(tag instanceof CompoundTag || tag instanceof ListTag))
            return false;
        if (levels <= 0)
            return true;
        for (Tag child : tag instanceof CompoundTag compound ? compound.values() : (ListTag) tag)
        {
            if (isDeeperThan(child, levels - 1))
                return true;
        }
        return false;
    }

    public static void reportOverflow(IStackKey<?> key, long excess)
    {
        Report report = REPORT.get();
        LOGGER.warn("{}: merged quantities of {} exceed the maximum. Kept {} as Error Data. Withdraw enough of the resource and reload to restore the excess.",
                report == null ? "Storage" : report.what, key.getSourceId(), excess);
    }

    /**
     * Wrap an item stack that cannot be parsed on load as error data, keeping its count; after storage in the network it is restored when the original mod returns
     */
    public static ItemStack wrapStack(Tag raw)
    {
        if (!(raw instanceof CompoundTag tag) || tag.getStringOr("id", "").isEmpty())
            return wrap(raw).copyStackWithCount(1);

        // Convert to resource key format so restoration recognizes it
        String id = tag.getStringOr("id", "");
        CompoundTag key = new CompoundTag();
        key.putString("type", ItemStackKey.ID.toString());
        key.putString("item", id);
        if (tag.contains("components"))
            key.put("components", tag.getCompoundOrEmpty("components").copy());
        key.putString(SOURCE, id);
        ItemStack stack = wrap(key).copyStackWithCount(1);
        stack.setCount(Math.clamp(tag.getIntOr("count", 1), 1, stack.getMaxStackSize()));
        LOGGER.warn("Kept an unparsable item stack as error data: {}", id);
        return stack;
    }

    /**
     * Raw data wrapped in error data; null for other resources
     */
    public static @Nullable Tag raw(IStackKey<?> key)
    {
        if (!(key instanceof ItemStackKey item) || item.getSource() != BDItems.ERROR_DATA.get())
            return null;
        return raw(item.getReadOnlyStack());
    }

    /**
     * Raw data wrapped in an error-data item; null for other items
     */
    public static @Nullable Tag raw(ItemStack stack)
    {
        CompoundTag holder = stack.get(BDDataComponents.ERROR_DATA.get());
        return holder == null ? null : holder.get(RAW);
    }

    /**
     * Resource type of the raw data for hints and logs; null if unrecognized
     */
    public static @Nullable String type(Tag raw)
    {
        return raw instanceof CompoundTag tag ? tag.getString("type").orElse(null) : null;
    }

    /**
     * Resource id recorded in error data during saving, for hints and logs; absent from unparseable loaded data, returning null
     */
    public static @Nullable String source(Tag raw)
    {
        return raw instanceof CompoundTag tag ? tag.getString(SOURCE).orElse(null) : null;
    }

    /**
     * Encode one resource key for saving, catching all errors so a failure does not affect other resources.
     * On failure write back original loaded data {@code loaded}; for new resources without it, wrap type, resource id and description as error data.
     * If even error data cannot be wrapped, log and return null for the caller to skip.
     */
    public static @Nullable Saved encodeForSave(IStackKey<?> key, DynamicOps<Tag> ops, @Nullable Tag loaded)
    {
        String reason;
        try
        {
            DataResult<Tag> result = IStackKey.CODEC.encodeStart(ops, key);
            Optional<Tag> encoded = result.result();
            if (encoded.isPresent())
                return new Saved(encoded.get(), true);
            reason = result.error().map(DataResult.Error::message).orElse("unknown");
        }
        catch (Throwable e)
        {
            reason = e.toString();
        }
        if (loaded != null)
        {
            LOGGER.error("Could not save stored resource {}, wrote back the data it was loaded from: {}", key, reason);
            return new Saved(loaded, false);
        }
        try
        {
            Tag tag = IStackKey.CODEC.encodeStart(ops, describeUnsaved(key)).getOrThrow();
            LOGGER.error("Could not save stored resource {}, kept it as error data: {}", key, reason);
            return new Saved(tag, false);
        }
        catch (Throwable e)
        {
            LOGGER.error("Could not save stored resource {} even as error data, skipped it: {}", key, reason, e);
            return null;
        }
    }

    /**
     * Item stack that could not be encoded on save: wrap its type, resource id and description as error data, preserving count
     */
    public static ItemStack wrapUnsaved(ItemStack stack, String reason)
    {
        ItemStackKey key = new ItemStackKey(stack);
        LOGGER.error("Could not save item stack {}, kept it as error data: {}", key, reason);
        ItemStack wrapped = describeUnsaved(key).copyStackWithCount(1);
        wrapped.setCount(Math.clamp(stack.getCount(), 1, wrapped.getMaxStackSize()));
        return wrapped;
    }

    private static ItemStackKey describeUnsaved(IStackKey<?> key)
    {
        CompoundTag described = new CompoundTag();
        described.putString("type", key.getTypeId().toString());
        // Show the resource id in the error-data tooltip so the player knows what was lost
        described.putString(SOURCE, key.getSourceId().toString());
        described.putString("unsaved", key.toString());
        return wrap(described);
    }

    /**
     * Save encoding result; when encoded is false, tag contains original loaded data or error data
     */
    public record Saved(Tag tag, boolean encoded)
    {
    }

    /**
     * Wrap a strict resource key codec so loading cannot fail: wrap parse failures as error data and try to restore parsed error data
     */
    static Codec<IStackKey<?>> lenient(Codec<IStackKey<?>> strict)
    {
        return new Codec<>()
        {
            @Override
            public <T> DataResult<Pair<IStackKey<?>, T>> decode(DynamicOps<T> ops, T input)
            {
                String reason;
                try
                {
                    DataResult<Pair<IStackKey<?>, T>> result = strict.decode(ops, input);
                    Optional<Pair<IStackKey<?>, T>> decoded = result.result();
                    if (decoded.isPresent())
                    {
                        IStackKey<?> key = decoded.get().getFirst();
                        Tag raw = raw(key);
                        byte[] packed = packed(raw);
                        if (packed != null)
                        {
                            // Not an error: this one is unpacked when it is taken out of the item around it
                            if (UNPACKING.get())
                                return result;
                            Tag unpacked = unpack(raw, packed);
                            UNPACKING.set(true);
                            try
                            {
                                return decode(ops, NbtOps.INSTANCE.convertTo(ops, unpacked));
                            }
                            finally
                            {
                                UNPACKING.remove();
                            }
                        }
                        return raw == null || overflowKey(key) != null ? result : DataResult.success(Pair.of(reread(strict, ops, raw, key), decoded.get().getSecond()));
                    }
                    reason = result.error().map(DataResult.Error::message).orElse("unknown");
                }
                catch (Throwable e)
                {
                    reason = e.toString();
                }
                Tag raw = ops.convertTo(NbtOps.INSTANCE, input);
                Optional<IStackKey<?>> old = parseOld(strict, ops, raw);
                if (old.isPresent())
                    return DataResult.success(Pair.of(old.get(), ops.empty()));
                Report report = REPORT.get();
                if (report != null)
                    report.failed(raw, reason);
                else
                    LOGGER.warn("Wrapped an unparsable stored resource as error data: {}, reason: {}", describe(raw), reason);
                return DataResult.success(Pair.of(wrap(raw), ops.empty()));
            }

            @Override
            public <T> DataResult<T> encode(IStackKey<?> input, DynamicOps<T> ops, T prefix)
            {
                DataResult<T> result = strict.encode(input, ops, prefix);
                if (!(result.result().orElse(null) instanceof CompoundTag encoded) || !isDeeperThan(encoded, MAX_SAVED_DEPTH))
                    return result;
                try
                {
                    return strict.encode(pack(input, encoded), ops, prefix);
                }
                catch (IOException e)
                {
                    return DataResult.error(e::toString);
                }
            }
        };
    }

    // Convert item data using 1.21.1 and parse again; other resources have nothing to convert, so return empty
    private static <T> Optional<IStackKey<?>> parseOld(Codec<IStackKey<?>> strict, DynamicOps<T> ops, Tag raw)
    {
        Tag updated = LegacyItemData.updateKey(raw, LegacyItemData.VERSION_1_21_1);
        if (updated.equals(raw))
            return Optional.empty();
        try
        {
            return strict.parse(ops, NbtOps.INSTANCE.convertTo(ops, updated)).result();
        }
        catch (RuntimeException e)
        {
            return Optional.empty();
        }
    }

    private static <T> IStackKey<?> reread(Codec<IStackKey<?>> strict, DynamicOps<T> ops, Tag raw, IStackKey<?> wrapped)
    {
        Report report = REPORT.get();
        try
        {
            Optional<IStackKey<?>> key = strict.parse(ops, NbtOps.INSTANCE.convertTo(ops, raw)).result()
                    .or(() -> parseOld(strict, ops, raw));
            if (key.isPresent() && raw(key.get()) == null)
            {
                if (report != null)
                    report.restored++;
                else
                    LOGGER.info("Restored error data: {}", describe(raw));
                return key.get();
            }
        }
        catch (Throwable ignored)
        {
            // Still unparseable; keep wrapped
        }
        if (report != null)
            report.unresolved(raw);
        return wrapped;
    }

    private static String describe(Tag raw)
    {
        String type = type(raw);
        String source = source(raw);
        return (type == null ? "unknown type" : type) + (source == null ? "" : " " + source);
    }

    /**
     * Summarize wrapping and restoration during a load on the current thread and log on close; only the outermost nested scope summarizes
     *
     * @param what object being loaded, included in the log, for example "dimensional network #3"
     */
    public static Report report(String what)
    {
        Report outer = REPORT.get();
        if (outer != null)
            return outer.nested();
        Report report = new Report(what);
        REPORT.set(report);
        return report;
    }

    public static final class Report implements AutoCloseable
    {
        private final String what;
        private final boolean outermost;
        private final Report owner;
        private int failed;
        private int restored;
        private int stillWrapped;
        private final Map<String, Integer> byContent = new TreeMap<>();
        private String firstReason;

        private Report(String what)
        {
            this.what = what;
            this.outermost = true;
            this.owner = this;
        }

        private Report(Report owner)
        {
            this.what = owner.what;
            this.outermost = false;
            this.owner = owner;
        }

        private Report nested()
        {
            return new Report(this);
        }

        private void failed(Tag raw, String reason)
        {
            failed++;
            byContent.merge(describe(raw), 1, Integer::sum);
            if (firstReason == null)
                firstReason = reason;
        }

        private void unresolved(Tag raw)
        {
            stillWrapped++;
            byContent.merge(describe(raw), 1, Integer::sum);
        }

        @Override
        public void close()
        {
            if (!outermost || REPORT.get() != owner)
                return;
            REPORT.remove();
            if (failed > 0)
                LOGGER.warn("{}: {} resources could not be parsed and were wrapped as error data as is (first reason: {})", what, failed, firstReason);
            if (stillWrapped > 0)
                LOGGER.warn("{}: {} error data entries still cannot be parsed and stay wrapped", what, stillWrapped);
            if (failed > 0 || stillWrapped > 0)
                LOGGER.warn("{}: error data content {}", what, byContent);
            if (restored > 0)
                LOGGER.info("{}: restored {} error data entries", what, restored);
        }
    }
}
