package com.wintercogs.beyonddimensions.api.storage.key.impl;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.IStackRender;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.render.FluidStackKeyRender;
import com.wintercogs.beyonddimensions.util.BDMath;
import com.wintercogs.beyonddimensions.util.DataComponentPatchHelper;
import com.wintercogs.beyonddimensions.util.RegistryAccessResolver;
import com.wintercogs.beyonddimensions.util.RegistryUtil;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

public final class FluidStackKey implements IStackKey<FluidStack>
{
    public static final Identifier ID = BeyondDimensions.makeId("stack_type/fluid");
    public static final FluidStackKey EMPTY = new FluidStackKey();

    private static final long CUSTOM_MAX_STACK_SIZE = Long.MAX_VALUE; // Custom stack size

    // Before 26.4 the flowing state was a separately registered fluid. Read it from old saves as the fluid it belongs to.
    private static final Map<String, String> LEGACY_FLOWING = Map.of(
            "minecraft:flowing_water", "minecraft:water",
            "minecraft:flowing_lava", "minecraft:lava");
    private static final Codec<Holder<Fluid>> FLUID_CODEC = Codec.of(BuiltInRegistries.FLUID.holderByNameCodec(), new Decoder<>()
    {
        @Override
        public <T> DataResult<Pair<Holder<Fluid>, T>> decode(DynamicOps<T> ops, T input)
        {
            String current = ops.getStringValue(input).result().map(LEGACY_FLOWING::get).orElse(null);
            return BuiltInRegistries.FLUID.holderByNameCodec().decode(ops, current == null ? input : ops.createString(current));
        }
    });

    private static final MapCodec<FluidStackKey> TYPE_CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    FLUID_CODEC.fieldOf("fluid")
                            .forGetter(t -> RegistryUtil.holderOf(t.fluid)),
                    DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY)
                            .forGetter(t -> t.patch)
            ).apply(instance, (holder, patch) -> new FluidStackKey(holder.value(), patch))
    );

    public static final Codec<FluidStackKey> CODEC = TYPE_CODEC.codec();

    // Actual immutable fields
    private final Fluid fluid;
    private final DataComponentPatch patch;

    // Normalized snapshot for equals/hash
    private volatile byte[] patchByte = new byte[0];
    private transient volatile WeakReference<HolderLookup.Provider> equalsByteProviderRef = null;
    private transient volatile DataComponentPatch detachedPatchCache = null;
    private transient volatile WeakReference<HolderLookup.Provider> detachedPatchProviderRef = null;

    // Client cache for rendering and convenient copying (amount is only for rendering, not key semantics)
    private FluidStack serverCache; // Lazily loaded
    private FluidStack clientCache; // Lazily loaded
    private int hashCodeCache = 0;

    private FluidStackKey()
    {
        this(Fluids.EMPTY, DataComponentPatch.EMPTY);
    }

    public FluidStackKey(FluidStack stack)
    {
        this(stack.getFluid(), stack.getComponentsPatch());
    }

    private FluidStackKey(Fluid fluid, DataComponentPatch patch)
    {
        this.fluid = fluid;
        this.patch = (patch == null) ? DataComponentPatch.EMPTY : patch;
    }

    // ---- IStackKey implementation ----

    @Override
    public Identifier getTypeId()
    {
        return ID;
    }

    @Override
    public MapCodec<FluidStackKey> codec()
    {
        return TYPE_CODEC;
    }

    @Override
    public @Nullable KeyAmount fromStackObject(Object stack)
    {
        if (stack instanceof FluidStack fluidStack)
            return new KeyAmount(new FluidStackKey(fluidStack), fluidStack.getAmount());
        return null;
    }

    @Override
    public @Nullable FluidStackKey fromSourceObject(Object key, DataComponentPatch dataComponentPatch)
    {
        if (key instanceof Fluid f)
        {
            DataComponentPatch p = (dataComponentPatch != null && !dataComponentPatch.isEmpty()) ? dataComponentPatch : DataComponentPatch.EMPTY;
            return new FluidStackKey(f, p);
        }
        return null;
    }

    @Override
    public FluidStack getReadOnlyStack()
    {
        if (this.serverCache == null)
        {
            this.serverCache = this.fluid == Fluids.EMPTY ? FluidStack.EMPTY : new FluidStack(RegistryUtil.holderOf(this.fluid), 1, this.getDetachedPatch());
        }

        if (this.fluid == Fluids.EMPTY)
        {
            if (!this.serverCache.isEmpty())
            {
                this.serverCache = FluidStack.EMPTY;
            }
            return FluidStack.EMPTY;
        }

        FluidStack cache = this.serverCache;
        if (cache.isEmpty() || cache.getFluid() != this.fluid)
        {
            this.serverCache = new FluidStack(RegistryUtil.holderOf(this.fluid), 1, this.getDetachedPatch());
            return this.serverCache;
        }

        // Non-EMPTY: make sure amount >= 1 before returning (EMPTY.setAmount throws on some versions)
        cache.setAmount(1);
        return cache;
    }

    @Override
    public Class<FluidStack> getStackClass()
    {
        return FluidStack.class;
    }

    @Override
    public @NotNull Fluid getSource()
    {
        return fluid;
    }

    @Override
    public Class<?> getSourceClass()
    {
        return Fluid.class;
    }

    @Override
    public String getModId()
    {
        return BuiltInRegistries.FLUID.getKey(fluid).getNamespace();
    }

    @Override
    public Identifier getSourceId()
    {
        return BuiltInRegistries.FLUID.getKey(fluid);
    }

    @Override
    public boolean isEmpty()
    {
        return this == FluidStackKey.EMPTY || this.fluid == Fluids.EMPTY;
    }

    @Override
    public FluidStackKey getEmpty()
    {
        return FluidStackKey.EMPTY;
    }

    @Override
    public FluidStack getEmptyStack()
    {
        return FluidStack.EMPTY;
    }

    @Override
    public FluidStack copyStack()
    {
        return copyStackWithCount(1);
    }

    @Override
    public FluidStack copyStackWithCount(long count)
    {
        if (this.fluid == Fluids.EMPTY) return FluidStack.EMPTY;
        return new FluidStack(RegistryUtil.holderOf(this.fluid), BDMath.clampLongToInt(count), this.getDetachedPatch());
    }

    @Override
    public long getVanillaMaxStackSize()
    {
        // 64 buckets per slot
        return Math.min(64_000L, getCustomMaxStackSize());
    }

    @Override
    public long getCustomMaxStackSize()
    {
        return CUSTOM_MAX_STACK_SIZE;
    }

    @Override
    public boolean hasTag(TagKey<?> tagKey)
    {
        if (tagKey == null || this.fluid == Fluids.EMPTY) return false;
        if (!tagKey.isFor(Registries.FLUID)) return false;
        @SuppressWarnings("unchecked")
        TagKey<Fluid> fluidTag = (TagKey<Fluid>) tagKey;
        return RegistryUtil.holderOf(this.fluid).is(fluidTag);
    }

    @Override
    public Stream<? extends TagKey<?>> getTags()
    {
        return RegistryUtil.holderOf(this.fluid).tags();
    }

    @Override
    public boolean isSame(IStackKey<?> other)
    {
        if (this == other) return true;
        if (other instanceof FluidStackKey o)
        {
            return this.fluid == o.fluid;
        }
        return false;
    }

    @Override
    public boolean isSameTypeSameComponents(IStackKey<?> other)
    {
        if (this == other) return true;
        if (other instanceof FluidStackKey o)
        {
            if (this.fluid != o.fluid) return false;

            // Compare normalized component bytes (avoid recomputation while Provider is stable)
            this.ensureByte();
            o.ensureByte();

            if (this.patchByte != null && this.patchByte.length > 0
                    && o.patchByte != null && o.patchByte.length > 0)
            {
                return Arrays.equals(this.patchByte, o.patchByte);
            }
            // Fallback: use value semantics if Provider is not ready or fails
            return Objects.equals(this.patch, o.patch);
        }
        return false;
    }

    // ---- Network serialization (new format: type ID + hasFluid + fluid RL + components) ----

    @Override
    public void serialize(RegistryFriendlyByteBuf buf)
    {

        boolean hasFluid = this.fluid != Fluids.EMPTY;
        buf.writeBoolean(hasFluid);
        if (!hasFluid) return;

        Identifier key = BuiltInRegistries.FLUID.getKey(this.fluid);
        buf.writeIdentifier(key);
        DataComponentPatch.STREAM_CODEC.encode(buf, patch);
    }

    @Override
    public @NotNull FluidStackKey deserialize(RegistryFriendlyByteBuf buf)
    {
        boolean hasFluid = buf.readBoolean();
        if (!hasFluid) return new FluidStackKey(Fluids.EMPTY, DataComponentPatch.EMPTY);

        Identifier key = buf.readIdentifier();
        Fluid f = BuiltInRegistries.FLUID.getOptional(key).orElse(Fluids.EMPTY);
        DataComponentPatch p = DataComponentPatch.STREAM_CODEC.decode(buf);
        return new FluidStackKey(f, p);
    }

    // ---- NBT serialization: write only the new format (fluid / components), with no extra fallback ----
    @Override
    public @NotNull CompoundTag serializeNBT(HolderLookup.Provider levelRegistryAccess)
    {
        try
        {
            var ops = levelRegistryAccess.createSerializationContext(NbtOps.INSTANCE);
            return CODEC.encodeStart(ops, this)
                    .resultOrPartial(err -> BeyondDimensions.LOGGER.warn(
                            "FluidStackKey codec serialization error: {}", err))
                    .map(nbt -> {
                        if (nbt instanceof CompoundTag ct) return ct; // Expected result
                        BeyondDimensions.LOGGER.error(
                                "FluidStackKey serialized to an NBT that is not a CompoundTag, result discarded: {}",
                                nbt.getClass().getName());
                        return new CompoundTag();
                    })
                    .orElseGet(CompoundTag::new); // Encoding failure -> empty Compound
        }
        catch (Throwable t)
        {
            BeyondDimensions.LOGGER.error("Error while serializing FluidStackKey: {}", t.getMessage(), t);
            return new CompoundTag();
        }
    }

    // ---- NBT deserialization: delegate directly to CODEC (TYPE_CODEC handles old and new formats) ----
    @Override
    public @NotNull FluidStackKey deserializeNBT(CompoundTag nbt, HolderLookup.Provider levelRegistryAccess)
    {
        try
        {
            var ops = levelRegistryAccess.createSerializationContext(NbtOps.INSTANCE);
            return CODEC.parse(ops, nbt)
                    .resultOrPartial(err -> BeyondDimensions.LOGGER.warn(
                            "FluidStackKey codec deserialization error: {} | Keys={}", err, nbt.keySet()))
                    .orElse(FluidStackKey.EMPTY);
        }
        catch (Throwable t)
        {
            BeyondDimensions.LOGGER.error("Error while deserializing FluidStackKey. Keys={} Error={}",
                    nbt.keySet(), t.getMessage(), t);
            return FluidStackKey.EMPTY;
        }
    }

    // ---- Rendering support: use an external renderer; provide only a stable minimum-amount copy ----

    @Override
    public @NotNull IStackRender getRender()
    {
        // Use a separate renderer, as with ItemStackKey
        return FluidStackKeyRender.INSTANCE;
    }

    @Override
    public @NotNull FluidStack getRenderStack()
    {
        if (this.clientCache == null)
        {
            this.clientCache = this.fluid == Fluids.EMPTY ? FluidStack.EMPTY : new FluidStack(RegistryUtil.holderOf(this.fluid), 1, this.getDetachedPatch());
        }

        if (this.fluid == Fluids.EMPTY)
        {
            if (!this.clientCache.isEmpty())
            {
                this.clientCache = FluidStack.EMPTY;
            }
            return FluidStack.EMPTY;
        }

        FluidStack cache = this.clientCache;
        if (cache.isEmpty() || cache.getFluid() != this.fluid)
        {
            this.clientCache = new FluidStack(RegistryUtil.holderOf(this.fluid), 1, this.getDetachedPatch());
            return this.clientCache;
        }

        // Non-EMPTY: make sure amount >= 1 before returning (EMPTY.setAmount throws on some versions)
        cache.setAmount(1);
        return cache;
    }

    // ---- equals/hashCode: based on fluid + normalized components (excluding amount) ----

    @Override
    public boolean equals(Object other)
    {
        if (this == other) return true;
        if (other instanceof FluidStackKey o)
        {
            return isSameTypeSameComponents(o);
        }
        return false;
    }

    @Override
    public int hashCode()
    {
        if (hashCodeCache == 0 || this.patchByte == null || this.patchByte.length == 0)
        {
            ensureByte();
            int base = 31 + fluid.hashCode();
            int patchPart = (this.patchByte != null && this.patchByte.length > 0)
                    ? Arrays.hashCode(this.patchByte)
                    : patch.hashCode();
            hashCodeCache = 31 * base + patchPart;
        }
        return hashCodeCache;
    }

    // ---- Normalized snapshot calculation ----

    private void ensureByte()
    {
        HolderLookup.Provider current = null;
        try
        {
            current = RegistryAccessResolver.resolve();
        }
        catch (Throwable ignored)
        {
        }

        HolderLookup.Provider cached = (equalsByteProviderRef != null) ? equalsByteProviderRef.get() : null;
        if (this.patchByte != null && this.patchByte.length > 0 && cached != null && cached == current)
        {
            return;
        }

        try
        {
            HolderLookup.Provider use = (current != null) ? current : RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
            byte[] out = DataComponentPatchHelper.toCanonicalBytes(this.patch, use);

            // Client fallback: if it fails, try the connection provider
            if (out.length == 0 && FMLEnvironment.getDist() == Dist.CLIENT)
            {
                var mc = net.minecraft.client.Minecraft.getInstance();
                var conn = mc.getConnection();
                if (conn != null)
                {
                    HolderLookup.Provider connProv = conn.registryAccess();
                    if (connProv != use)
                    {
                        byte[] retry = DataComponentPatchHelper.toCanonicalBytes(this.patch, connProv);
                        if (retry.length > 0)
                        {
                            out = retry;
                            use = connProv;
                        }
                    }
                }
            }

            this.patchByte = out;
            this.equalsByteProviderRef = (out.length > 0) ? new WeakReference<>(use) : null;
        }
        catch (Throwable t)
        {
            BeyondDimensions.LOGGER.warn("Failed to normalize FluidStackKey components: {}", t.toString());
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
            BeyondDimensions.LOGGER.warn("Failed to detach FluidStackKey component patch: {}", t.toString());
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
