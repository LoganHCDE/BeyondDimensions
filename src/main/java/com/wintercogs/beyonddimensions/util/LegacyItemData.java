package com.wintercogs.beyonddimensions.util;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.Encoder;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EmptyStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import org.apache.commons.lang3.StringUtils;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.IntConsumer;

/**
 * Convert item data written by older versions to the current version. Item id and component formats change between game versions, and vanilla converts only known locations.
 * This passes items in this mod's network, machine slots, filters and workstations to the vanilla data fixer.
 */
public final class LegacyItemData
{
    /**
     * Data version for 1.21.1
     */
    public static final int VERSION_1_21_1 = 3955;

    // Fallback for unversioned 26.x machine data outside a chunk, such as a structure.
    public static final int VERSION_26_1_2 = 4790;

    private static final String DATA_VERSION = "data_version";

    /**
     * Slot list in item components, with a data version recorded for each slot
     */
    public static final Codec<List<KeyAmount>> SLOTS = versioned(KeyAmount.CODEC, (slot, version) ->
            slot instanceof CompoundTag tag ? updateSlot(tag, version) : slot).listOf();

    private LegacyItemData()
    {
    }

    public static int currentVersion()
    {
        return SharedConstants.getCurrentVersion().dataVersion().version();
    }

    /**
     * Version to use for data without a recorded version. Both old and new formats may parse, so use the world's origin:
     * in worlds upgraded from 1.21.1, data written by 26.4 has a version, so unversioned data comes from 1.21.1.
     */
    public static int unrecordedVersion()
    {
        return SaveOrigin.ofWorld() == SaveOrigin.IMPORTED ? VERSION_1_21_1 : currentVersion();
    }

    /**
     * Codec that writes a data version and uses update to convert to the current version before reading. The codec must write a key-value structure.
     *
     * @param update converts raw data and may modify the supplied NBT directly
     */
    public static <E> Codec<E> versioned(Codec<E> codec, BiFunction<Tag, Integer, Tag> update)
    {
        return Codec.of(new Encoder<E>()
        {
            @Override
            public <T> DataResult<T> encode(E input, DynamicOps<T> ops, T prefix)
            {
                // Empty items are written as an empty key-value structure and cannot be read after adding a version
                return codec.encode(input, ops, prefix).map(result -> result.equals(ops.emptyMap()) ? result : ops.set(result, DATA_VERSION, ops.createInt(currentVersion())));
            }
        }, new Decoder<E>()
        {
            @Override
            public <T> DataResult<Pair<E, T>> decode(DynamicOps<T> ops, T input)
            {
                int version = ops.get(input, DATA_VERSION).flatMap(ops::getNumberValue).result().map(Number::intValue).orElseGet(LegacyItemData::unrecordedVersion);
                if (version >= currentVersion())
                    return codec.decode(ops, input);
                Tag raw = ops.convertTo(NbtOps.INSTANCE, input).copy();
                return codec.decode(ops, NbtOps.INSTANCE.convertTo(ops, update.apply(raw, version)));
            }
        });
    }

    /**
     * Convert an item stack in {@code {id, count, components}} format; return it unchanged if it is not an item stack or cannot be converted
     */
    public static Tag updateStack(Tag stack, int version)
    {
        if (version >= currentVersion() || !(stack instanceof CompoundTag tag) || !tag.contains("id"))
            return stack;
        try
        {
            Tag updated = DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, stack),
                    version, currentVersion()).getValue();
            markItemVersions(updated, version);
            return updated;
        }
        catch (RuntimeException e)
        {
            // The caller parses it unchanged and wraps it as error data if parsing fails
            return stack;
        }
    }

    /**
     * Convert item stacks and vanilla component patches on other resources without changing their resource IDs.
     */
    public static Tag updateKey(Tag key, int version)
    {
        if (version >= currentVersion() || !(key instanceof CompoundTag tag))
            return key;
        if (!tag.contains("item") || !tag.getStringOr("type", "").equals(ItemStackKey.ID.toString()))
        {
            if (!(tag.get("components") instanceof CompoundTag components))
                return key;
            CompoundTag result = tag.copy();
            result.put("components", DataFixers.getDataFixer().update(References.DATA_COMPONENTS,
                    new Dynamic<>(NbtOps.INSTANCE, components.copy()), version, currentVersion()).getValue());
            return result;
        }

        CompoundTag stack = new CompoundTag();
        stack.put("id", tag.get("item"));
        stack.putInt("count", 1);
        if (tag.contains("components"))
            stack.put("components", tag.get("components").copy());
        if (!(updateStack(stack, version) instanceof CompoundTag updated) || !updated.contains("id"))
            return key;

        CompoundTag result = tag.copy();
        result.put("item", updated.get("id"));
        if (updated.contains("components"))
            result.put("components", updated.get("components"));
        else
            result.remove("components");
        return result;
    }

    // Vanilla converts the surrounding inventory but does not know the contents of our item components.
    public static void markItemVersions(Tag value, int version)
    {
        if (value instanceof ListTag list)
        {
            for (Tag entry : list)
                markItemVersions(entry, version);
        }
        else if (value instanceof CompoundTag tag)
        {
            if (tag.get("components") instanceof CompoundTag components)
            {
                if (components.get("beyonddimensions:machine_config_card") instanceof CompoundTag card
                        && card.get("config") instanceof CompoundTag config)
                {
                    for (String name : List.of("filters", "input_filters", "fuel_filters"))
                    {
                        if (config.get(name) instanceof CompoundTag filters && !filters.contains(DATA_VERSION))
                        {
                            markVersion(filters, version);
                            updateStorage(filters);
                        }
                    }
                    if (config.get("slots") instanceof ListTag slots && !config.contains(DATA_VERSION))
                    {
                        // Older readers paste these raw slots directly. Save the converted values on the card too.
                        ListTag converted = new ListTag();
                        for (Tag slot : slots)
                            converted.add(slot instanceof CompoundTag entry ? updateSlot(entry.copy(), version) : slot);
                        config.put("slots", converted);
                        markVersion(config, currentVersion());
                    }
                }
                markSlots(components.get("beyonddimensions:istack_slots"), version);
                markSlots(components.get("beyonddimensions:craft_slots"), version);
            }
            for (Tag child : tag.values())
                markItemVersions(child, version);
        }
    }

    private static void markSlots(Tag slots, int version)
    {
        if (slots instanceof ListTag list)
            for (Tag slot : list)
                if (slot instanceof CompoundTag tag && !tag.isEmpty())
                    markMissingVersion(tag, version);
    }

    public static void markMissingVersion(CompoundTag tag, int version)
    {
        if (!tag.contains(DATA_VERSION))
            markVersion(tag, version);
    }

    /**
     * Record the storage handler NBT data version for {@link #updateStorage}
     */
    public static void markVersion(CompoundTag handler, int version)
    {
        handler.putInt(DATA_VERSION, version);
    }

    /**
     * Convert every slot in storage handler NBT to the current version, modifying {@code handler} directly
     */
    public static void updateStorage(CompoundTag handler)
    {
        updateStorage(handler, null);
    }

    public static void updateStorage(CompoundTag handler, IntConsumer progress)
    {
        int version = handler.getIntOr(DATA_VERSION, unrecordedVersion());
        if (version >= currentVersion())
            return;
        // Before 0.5 the list was named Stacks with a capital letter. A missing list is not an empty one.
        ListTag slots = handler.getList(handler.contains("stacks") ? "stacks" : "Stacks").orElse(null);
        if (slots == null)
            return;
        long lastReport = System.nanoTime();
        ListTag updated = new ListTag();
        for (Tag slot : slots)
        {
            updated.add(slot instanceof CompoundTag tag ? updateSlot(tag, version) : slot);
            if (progress != null && System.nanoTime() - lastReport >= 5_000_000_000L)
            {
                progress.accept(updated.size());
                lastReport = System.nanoTime();
            }
        }
        markVersion(handler, currentVersion());
        handler.remove("Stacks");
        handler.put("stacks", updated);
    }

    /**
     * Convert a {@code {key, amount}} slot. First convert older formats to this format too:
     * before 0.5 it was {@code {Type, TypedStack: {Amount, Stack: full stack}}}, and TypedStack for an empty slot was a number.
     */
    private static CompoundTag updateSlot(CompoundTag slot, int version)
    {
        CompoundTag key = slot.getCompoundOrEmpty("key").copy();
        if (slot.contains("TypedStack"))
        {
            key = slot.getCompoundOrEmpty("TypedStack").copy();
            key.putString("type", key.isEmpty() ? EmptyStackKey.ID.toString() : slot.getStringOr("Type", key.getStringOr("Type", "")));
        }
        if (key.isEmpty())
            return slot;

        // The resource id field name is the type name: item, fluid, chemical
        String type = key.getStringOr("type", "");
        String field = type.substring(type.lastIndexOf('/') + 1);
        if (!slot.contains("TypedStack") && (key.contains(field) || !type.startsWith(BDConstants.MODID + ":")))
        {
            slot.put("key", updateKey(key, version));
            return slot;
        }

        CompoundTag stack = key.getCompoundOrEmpty(key.contains("internal_stack") ? "internal_stack" : "Stack");
        Optional<Long> amount = firstLong(slot, "amount", "Amount");
        if (amount.isEmpty())
            amount = firstLong(key, "amount", "Amount");
        if (amount.isEmpty())
            amount = firstLong(stack, "count", "Count", "amount", "Amount");

        if (!key.contains(field) && !field.isEmpty())
        {
            move(key, StringUtils.capitalize(field), key, field);
            move(key, "Components", key, "components");
            move(stack, "id", key, field);
            move(stack, "components", key, "components");
        }
        for (String old : List.of("Type", "Amount", "amount", "Stack", "internal_stack"))
            key.remove(old);

        CompoundTag result = new CompoundTag();
        result.put("key", updateKey(key, version));
        if (type.equals(EmptyStackKey.ID.toString()))
            result.putLong("amount", 0L);
        else
            amount.ifPresent(value -> result.putLong("amount", value));
        return result;
    }

    private static Optional<Long> firstLong(CompoundTag tag, String... names)
    {
        return Arrays.stream(names).flatMap(name -> tag.getLong(name).stream()).findFirst();
    }

    private static void move(CompoundTag from, String name, CompoundTag to, String newName)
    {
        Tag value = from.get(name);
        if (value == null)
            return;
        from.remove(name);
        to.put(newName, value);
    }
}
