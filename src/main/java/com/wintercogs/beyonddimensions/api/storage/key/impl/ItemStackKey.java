package com.wintercogs.beyonddimensions.api.storage.key.impl;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.IStackRender;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.render.ItemStackKeyRender;
import com.wintercogs.beyonddimensions.util.BDMath;
import com.wintercogs.beyonddimensions.util.DataComponentPatchHelper;
import com.wintercogs.beyonddimensions.util.RegistryAccessResolver;
import com.wintercogs.beyonddimensions.util.RegistryUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.Objects;
import java.util.stream.Stream;

public final class ItemStackKey implements IStackKey<ItemStack>
{
    public static final Identifier ID = BeyondDimensions.makeId("stack_type/item");
    public static final ItemStackKey EMPTY = new ItemStackKey();

    private static final long CUSTOM_MAX_STACK_SIZE = Long.MAX_VALUE; // Custom stack size

    private static final MapCodec<ItemStackKey> TYPE_CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    BuiltInRegistries.ITEM.holderByNameCodec().fieldOf("item")
                            .forGetter(t -> RegistryUtil.holderOf(t.item)),
                    DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY)
                            .forGetter(t -> t.patch)
            ).apply(instance, (holder, patch) -> normalized(holder.value(), patch))
    );

    public static final Codec<ItemStackKey> CODEC = TYPE_CODEC.codec();

    // Actual storage: persistence and network transfer both use this
    private final Item item;
    private final DataComponentPatch patch; // Only extra components, theoretically sufficient

    // Identification fields for hashcode and equals handle components with incorrect implementations and comparisons involving NaN
    private byte[] patchByte = new byte[0]; // patch -> NBT -> recursive sort -> uncompressed bytes
    private transient WeakReference<HolderLookup.Provider> equalsByteProviderRef = null; // Registry provider used for serialization; recompute bytes if it changes
    private transient DataComponentPatch detachedPatchCache = null;
    private transient WeakReference<HolderLookup.Provider> detachedPatchProviderRef = null;

    // Cache fields
    private ItemStack serverCache; // Non-rendering cache, always exposed with count 1 (lazy)
    private ItemStack clientCache; // Client cache, mainly for methods such as getTooltip (lazy)
    private int vanillaMaxSize = -1; // Cached vanilla maximum stack size, obtained from serverCache
    private int hashCodeCache = 0;

    private ItemStackKey()
    {
        this(Items.AIR, DataComponentPatch.EMPTY);
    }

    public ItemStackKey(ItemStack stack)
    {
        this(stack.getItem(), stack.getComponentsPatch());
    }

    // Internal use only, not exposed directly
    private ItemStackKey(Item item, DataComponentPatch patch)
    {
        this.item = item;
        this.patch = patch == null ? DataComponentPatch.EMPTY : patch;
    }

    @Override
    public Identifier getTypeId()
    {
        return ID;
    }

    @Override
    public MapCodec<ItemStackKey> codec()
    {
        return TYPE_CODEC;
    }

    @Override
    public @Nullable KeyAmount fromStackObject(Object stack)
    {
        if (stack instanceof ItemStack itemStack)
            return new KeyAmount(new ItemStackKey(itemStack), itemStack.getCount());
        return null;
    }

    @Override
    public @Nullable ItemStackKey fromSourceObject(Object key, DataComponentPatch dataComponentPatch)
    {
        return key instanceof Item it ? normalized(it, dataComponentPatch) : null;
    }

    // A migrated binding may now equal the item's default. Match the patch a real stack would keep.
    private static ItemStackKey normalized(Item item, @Nullable DataComponentPatch patch)
    {
        return new ItemStackKey(item, patch == null || patch.isEmpty() ? DataComponentPatch.EMPTY
                : PatchedDataComponentMap.fromPatch(item.components(), patch).asPatch());
    }

    @Override
    public ItemStack getReadOnlyStack()
    {
        if (this.serverCache == null)
        {
            this.serverCache = this.item == Items.AIR ? ItemStack.EMPTY : new ItemStack(RegistryUtil.holderOf(this.item), 1, this.getDetachedPatch());
        }
        // If item is empty, return EMPTY and do not call setCount on EMPTY (for copying to the 1.20.1 fluid implementation)
        if (this.item == Items.AIR)
        {
            if (!this.serverCache.isEmpty())
            {
                this.serverCache = ItemStack.EMPTY; // Collapse to EMPTY to prevent external code retaining a non-empty reference
            }
            return ItemStack.EMPTY;
        }

        // Non-AIR: rebuild if empty or the item was externally changed (set count to 1)
        ItemStack cache = this.serverCache;
        if (cache.isEmpty() || cache.getItem() != this.item)
        {
            this.serverCache = new ItemStack(RegistryUtil.holderOf(this.item), 1, this.getDetachedPatch());
            return this.serverCache;
        }

        // Cached value is non-empty and item matches; set count to 1 before returning
        cache.setCount(1);
        return cache;
    }

    @Override
    public Class<ItemStack> getStackClass()
    {
        return ItemStack.class;
    }

    // Only use the serialized key as a stacking index when vanilla equality implies the same bytes.
    public boolean hasSimpleStackingKey()
    {
        if (patch.isEmpty()) return true;
        if (patch.size() != 1 || item.components().has(DataComponents.CUSTOM_NAME)) return false;
        var name = patch.get(item.components(), DataComponents.CUSTOM_NAME);
        return name != null && name.tryCollapseToString() != null;
    }

    @Override
    public @NotNull Item getSource()
    {
        return item;
    }

    @Override
    public Class<?> getSourceClass()
    {
        return Item.class;
    }

    @Override
    public String getModId()
    {
        return BuiltInRegistries.ITEM.getKey(item).getNamespace();
    }

    @Override
    public Identifier getSourceId()
    {
        return BuiltInRegistries.ITEM.getKey(item);
    }

    @Override
    public boolean isEmpty()
    {
        return this == ItemStackKey.EMPTY || this.item == Items.AIR;
    }

    @Override
    public ItemStackKey getEmpty()
    {
        return ItemStackKey.EMPTY;
    }

    @Override
    public ItemStack getEmptyStack()
    {
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack copyStack()
    {
        return copyStackWithCount(1);
    }

    @Override
    public ItemStack copyStackWithCount(long count)
    {
        return this.item == Items.AIR ? ItemStack.EMPTY
                : new ItemStack(RegistryUtil.holderOf(this.item), BDMath.clampLongToInt(count), this.getDetachedPatch());
    }

    @Override
    public long getVanillaMaxStackSize()
    {
        // AIR is handled here and nothing below runs for it, so a size of 0 or less below means it still has to be set
        if (this.item == Items.AIR) return 1; // Return 1 like vanilla, so callers do not conclude that nothing can be inserted
        if (vanillaMaxSize <= 0)
        {
            vanillaMaxSize = new ItemStack(RegistryUtil.holderOf(this.item), 1, this.getDetachedPatch()).getMaxStackSize();
        }
        return Math.min(vanillaMaxSize, getCustomMaxStackSize());
    }

    @Override
    public long getCustomMaxStackSize()
    {
        // Configurable maximum stack size
        return CUSTOM_MAX_STACK_SIZE;
    }

    @Override
    public boolean hasTag(TagKey<?> tagKey)
    {
        if (tagKey == null || this.item == Items.AIR) return false;
        if (!tagKey.isFor(Registries.ITEM)) return false;
        @SuppressWarnings("unchecked")
        TagKey<Item> itemTag = (TagKey<Item>) tagKey;
        return RegistryUtil.holderOf(this.item).is(itemTag);
    }

    @Override
    public Stream<? extends TagKey<?>> getTags()
    {
        return RegistryUtil.holderOf(this.item).tags();
    }

    @Override
    public boolean isSame(IStackKey<?> other)
    {
        if (this == other) return true; // Also compare references
        if (other instanceof ItemStackKey otherItemStackKey) // Also handles null
        {
            return this.item == otherItemStackKey.item; // Compare directly
        }
        return false;
    }

    @Override
    public boolean isSameTypeSameComponents(IStackKey<?> other)
    {
        if (this == other) return true; // Also compare references
        if (other instanceof ItemStackKey otherKey) // Also handles null
        {
            if (this.item != otherKey.item) return false;

            // Make sure both sides have normalized byte snapshots
            this.ensureByte();
            otherKey.ensureByte();

            if (this.patchByte != null && this.patchByte.length > 0
                    && otherKey.patchByte != null && otherKey.patchByte.length > 0)
            {
                return Arrays.equals(this.patchByte, otherKey.patchByte);
            }

            // Fall back to patch value semantics if Provider is not ready or fails
            return Objects.equals(this.patch, otherKey.patch);
        }
        return false;
    }

    // Network serialization
    @Override
    public void serialize(RegistryFriendlyByteBuf buf)
    {
        // 2) Whether an item exists (AIR counts as absent)
        boolean hasItem = this.item != Items.AIR;
        buf.writeBoolean(hasItem);
        if (!hasItem) return;

        // 3) Item ID (Identifier)
        Identifier key = BuiltInRegistries.ITEM.getKey(this.item);
        buf.writeIdentifier(key);

        // Component patch
        DataComponentPatch.STREAM_CODEC.encode(buf, patch);
    }

    @Override
    public @NotNull ItemStackKey deserialize(RegistryFriendlyByteBuf buf)
    {
        // 1) Whether an item exists
        boolean hasItem = buf.readBoolean();
        if (!hasItem) return new ItemStackKey(ItemStack.EMPTY);

        // 2) Item ID (unknown or removed -> fall back to AIR)
        Identifier key = buf.readIdentifier();
        Item it = BuiltInRegistries.ITEM.getOptional(key).orElse(Items.AIR);

        // 3) Component patch
        DataComponentPatch patch = DataComponentPatch.STREAM_CODEC.decode(buf);

        return normalized(it, patch);
    }

    @Override
    public @NotNull CompoundTag serializeNBT(HolderLookup.Provider levelRegistryAccess)
    {
        try
        {
            var ops = levelRegistryAccess.createSerializationContext(NbtOps.INSTANCE);
            return CODEC.encodeStart(ops, this)
                    .resultOrPartial(err -> BeyondDimensions.LOGGER.warn(
                            "ItemStackKey codec serialization error: {}", err))
                    .map(nbt -> {
                        if (nbt instanceof CompoundTag ct)
                        {
                            // Return the encoded result directly; avoid unnecessary wrapping
                            return ct;
                        }
                        else
                        {
                            // Should not happen: MapCodec should produce CompoundTag under NbtOps
                            BeyondDimensions.LOGGER.error(
                                    "ItemStackKey serialized to an NBT that is not a CompoundTag, result discarded: {}",
                                    nbt.getClass().getName());
                            return new CompoundTag();
                        }
                    })
                    .orElseGet(CompoundTag::new); // Encoding failure: use an empty CompoundTag
        }
        catch (Throwable t)
        {
            BeyondDimensions.LOGGER.error("Error while serializing ItemStackKey: {}", t.getMessage(), t);
            return new CompoundTag();
        }
    }

    @Override
    public @NotNull ItemStackKey deserializeNBT(CompoundTag nbt, HolderLookup.Provider levelRegistryAccess)
    {
        try
        {
            var ops = levelRegistryAccess.createSerializationContext(NbtOps.INSTANCE);
            return CODEC.parse(ops, nbt)
                    .resultOrPartial(err -> BeyondDimensions.LOGGER.warn(
                            "ItemStackKey codec deserialization error: {} | Keys={}", err, nbt.keySet()))
                    .orElse(ItemStackKey.EMPTY);
        }
        catch (Throwable t)
        {
            BeyondDimensions.LOGGER.error("Error while deserializing ItemStackKey. Keys={} Error={}",
                    nbt.keySet(), t.getMessage(), t);
            return ItemStackKey.EMPTY;
        }
    }


    @Override
    public @NotNull IStackRender getRender()
    {
        return ItemStackKeyRender.INSTANCE;
    }

    @Override
    public @NotNull ItemStack getRenderStack()
    {
        if (this.clientCache == null)
        {
            this.clientCache = this.item == Items.AIR ? ItemStack.EMPTY : new ItemStack(RegistryUtil.holderOf(this.item), 1, this.getDetachedPatch());
        }
        // If item is empty, return EMPTY and do not call setCount on EMPTY (for copying to the 1.20.1 fluid implementation)
        if (this.item == Items.AIR)
        {
            if (!this.clientCache.isEmpty())
            {
                this.clientCache = ItemStack.EMPTY; // Collapse to EMPTY to prevent external code retaining a non-empty reference
            }
            return ItemStack.EMPTY;
        }

        // Non-AIR: rebuild if empty or the item was externally changed (set count to 1)
        ItemStack cache = this.clientCache;
        if (cache.isEmpty() || cache.getItem() != this.item)
        {
            this.clientCache = new ItemStack(RegistryUtil.holderOf(this.item), 1, this.getDetachedPatch());
            return this.clientCache;
        }

        // Cached value is non-empty and item matches; set count to 1 before returning
        cache.setCount(1);
        return cache;
    }

    @Override
    public boolean equals(Object other)
    {
        if (this == other) return true;
        if (other instanceof ItemStackKey otherKey) // Also handles null here
        {
            return this.isSameTypeSameComponents(otherKey);
        }
        return false;
    }

    @Override
    public int hashCode()
    {
        if (hashCodeCache == 0 || this.patchByte == null || this.patchByte.length == 0)
        {
            ensureByte(); // Try to create or refresh bytes; failure leaves empty bytes for fallback
            int base = 31 + item.hashCode();
            int patchPart = (this.patchByte != null && this.patchByte.length > 0)
                    ? Arrays.hashCode(this.patchByte)
                    : patch.hashCode(); // Fallback if Provider is not ready or another error occurs
            hashCodeCache = 31 * base + patchPart;
        }
        return hashCodeCache;
    }

    private void ensureByte()
    {
        // Prefer the best available provider (Server->Connection->Level->Builtin)
        HolderLookup.Provider current = null;
        try
        {
            current = RegistryAccessResolver.resolve();
        }
        catch (Throwable ignored)
        {
            // Leave null; a fallback follows
        }

        // If the cache is valid and the provider identity is unchanged, use it without recomputing
        HolderLookup.Provider cached = (equalsByteProviderRef != null) ? equalsByteProviderRef.get() : null;
        if (this.patchByte != null && this.patchByte.length > 0 // Bytes already computed
                && cached != null && cached == current)
        { // Registry provider identity is unchanged
            return;
        }

        try
        { // After a client reconnect, a cached IStackType for tooltip caching may trigger one computation; this is normal

            // 1) Compute with the current Provider (an empty patch yields stable non-empty EMPTY_BYTES; length is 0 only on failure)
            // Use the built-in registry if the current provider is unavailable
            HolderLookup.Provider use = (current != null) ? current : RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
            byte[] out = DataComponentPatchHelper.toCanonicalBytes(this.patch, use);

            // 2) Client fallback: on failure (length == 0), force one retry with the Connection Provider
            if (out.length == 0 && FMLEnvironment.dist == Dist.CLIENT)
            {
                var mc = Minecraft.getInstance();
                var conn = mc.getConnection();
                if (conn != null)
                {
                    HolderLookup.Provider connProv = conn.registryAccess();
                    if (connProv != use)
                    { // The provider must differ from the one that already failed
                        byte[] retry = DataComponentPatchHelper.toCanonicalBytes(this.patch, connProv);
                        if (retry.length > 0)
                        {
                            out = retry;
                            use = connProv;
                        }
                    }
                }
            }

            // 3) Write the cache; clear the Provider binding on failure
            this.patchByte = out;
            if (out.length > 0)
            {
                this.equalsByteProviderRef = new java.lang.ref.WeakReference<>(use);
            }
            else
            {
                this.equalsByteProviderRef = null;
            }
        }
        catch (Throwable t)
        {
            // Do not interrupt execution; let equals/hashCode fall back to patch.equals/hash
            BeyondDimensions.LOGGER.warn("Failed to serialize ItemStackKey components to bytes: {}", t.toString());
            this.patchByte = new byte[0];
            this.equalsByteProviderRef = null;
        }
    }

    private DataComponentPatch getDetachedPatch()
    {
        if (this.patch == null || this.patch.isEmpty())
        {
            this.detachedPatchCache = DataComponentPatch.EMPTY;
            this.detachedPatchProviderRef = null;
            return DataComponentPatch.EMPTY;
        }

        HolderLookup.Provider current = null;
        try
        {
            current = RegistryAccessResolver.resolve();
        }
        catch (Throwable ignored)
        {
        }

        HolderLookup.Provider cached = this.detachedPatchProviderRef != null ? this.detachedPatchProviderRef.get() : null;
        if (this.detachedPatchCache != null && cached != null && cached == current)
        {
            return this.detachedPatchCache;
        }

        try
        {
            HolderLookup.Provider use = current != null ? current : RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
            DataComponentPatch detached = DataComponentPatchHelper.detachWithBuiltinFallback(this.patch, use);
            this.detachedPatchCache = detached;
            this.detachedPatchProviderRef = new WeakReference<>(use);
            return detached;
        }
        catch (Throwable t)
        {
            BeyondDimensions.LOGGER.warn("Failed to detach ItemStackKey component patch: {}", t.toString());
            this.detachedPatchCache = this.patch;
            this.detachedPatchProviderRef = null;
            return this.patch;
        }
    }

    // Identifies the resource in logs and error data
    @Override
    public String toString()
    {
        return patch.isEmpty() ? getSourceId().toString() : getSourceId() + " " + patch;
    }
}
