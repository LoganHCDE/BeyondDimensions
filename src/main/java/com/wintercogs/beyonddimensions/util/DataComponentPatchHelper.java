package com.wintercogs.beyonddimensions.util;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Utility for normalizing DataComponentPatch into stable bytes.
 * <p>
 * Conventions:
 * - EMPTY_BYTES: stable bytes representing a truly empty patch (nonzero length).
 * - UNAVAILABLE_BYTES: sentinel meaning stable bytes are currently unavailable (provider not ready or encoding failed), length == 0.
 * <p>
 * Note: callers such as ItemStackType compare bytes in equals/hash only when equalsByte.length>0,
 * otherwise they fall back to patch.equals/hashCode to avoid merging a failed encoding with an empty patch.
 */
public class DataComponentPatchHelper
{

    /**
     * Stable bytes for an empty CompoundTag (used when the patch is empty)
     */
    private static final byte[] EMPTY_BYTES = buildEmptyBytes();

    /**
     * Sentinel bytes for currently unavailable or failed encoding (length == 0)
     */
    private static final byte[] UNAVAILABLE_BYTES = new byte[0];

    private static byte[] buildEmptyBytes()
    {
        ByteBuf buf = Unpooled.buffer(16);
        try
        {
            FriendlyByteBuf.writeNbt(buf, new CompoundTag());
            byte[] out = new byte[buf.readableBytes()];
            buf.readBytes(out);
            return out;
        }
        finally
        {
            buf.release();
        }
    }

    /**
     * Patch -> NBT (with registry context) -> recursive normalization -> uncompressed bytes
     * Produces stable bytes usable for equals/hash.
     *
     * @return - if patch is empty: {@link #EMPTY_BYTES} (nonzero length)
     * - if Provider is unavailable or encoding fails: {@link #UNAVAILABLE_BYTES} (length == 0)
     * - otherwise: normalized stable bytes (nonzero length)
     */
    public static byte[] toCanonicalBytes(DataComponentPatch patch, HolderLookup.Provider registries)
    {
        if (patch == null || patch.isEmpty())
        {
            return EMPTY_BYTES;
        }

        // 1) Patch -> NBT (RegistryOps<Tag>)
        Tag root = DataComponentPatch.CODEC.encodeStart(
                registries.createSerializationContext(NbtOps.INSTANCE),
                patch
        ).result().orElse(null);

        // Provider unavailable or encoding failed: return the unavailable sentinel
        if (root == null)
        {
            return UNAVAILABLE_BYTES;
        }

        // 2) Recursive normalization
        Tag canon = canonicalize(root);

        // 3) Write network NBT bytes and explicitly release the ByteBuf
        ByteBuf raw = null;
        try
        {
            raw = Unpooled.buffer(Math.max(64, 8 * sizeHint(canon)));
            FriendlyByteBuf.writeNbt(raw, canon instanceof CompoundTag ct ? ct : wrap(canon));
            byte[] out = new byte[raw.readableBytes()];
            raw.readBytes(out);
            return out;
        }
        catch (Throwable t)
        {
            // On any exception, return the unavailable sentinel so callers use patch.equals/hashCode
            return UNAVAILABLE_BYTES;
        }
        finally
        {
            if (raw != null)
            {
                raw.release();
            }
        }
    }

    /**
     * Use a Codec encode/decode round trip to construct a semantically equivalent patch with internal references detached where possible.
     * <p>
     * If Provider is unavailable or encoding or decoding fails, fall back to the original patch reference.
     */
    public static DataComponentPatch detach(DataComponentPatch patch, HolderLookup.Provider registries)
    {
        if (patch == null || patch.isEmpty())
        {
            return DataComponentPatch.EMPTY;
        }

        try
        {
            Tag root = DataComponentPatch.CODEC.encodeStart(
                    registries.createSerializationContext(NbtOps.INSTANCE),
                    patch
            ).result().orElse(null);
            if (root == null)
            {
                return patch;
            }

            return DataComponentPatch.CODEC.parse(
                    registries.createSerializationContext(NbtOps.INSTANCE),
                    root
            ).result().orElse(patch);
        }
        catch (Throwable t)
        {
            return patch;
        }
    }

    /**
     * Same as {@link DataComponentPatchHelper#detach(DataComponentPatch, HolderLookup.Provider)},
     * but automatically retries with built-in registries if the supplied registries are unavailable.
     */
    public static DataComponentPatch detachWithBuiltinFallback(DataComponentPatch patch, HolderLookup.Provider registries)
    {
        DataComponentPatch detached = detach(patch, registries);
        if (detached != patch)
        {
            return detached;
        }

        HolderLookup.Provider builtin = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        if (builtin == registries)
        {
            return detached;
        }
        return detach(patch, builtin);
    }

    /**
     * Recursively normalize: sort CompoundTag keys lexicographically, preserve ListTag order, and recurse into children
     */
    private static Tag canonicalize(Tag in)
    {
        if (in instanceof CompoundTag ct)
        {
            List<String> keys = new ArrayList<>(ct.keySet());
            Collections.sort(keys); // Lexicographic order removes differences in write order
            CompoundTag out = new CompoundTag();
            for (String k : keys)
            {
                out.put(k, canonicalize(ct.get(k)));
            }
            return out;
        }
        if (in instanceof ListTag lt)
        {
            ListTag out = new ListTag();
            for (Tag elem : lt)
            {
                out.add(canonicalize(elem)); // Preserve order and recurse only into children
            }
            return out;
        }
        return in; // Return other values unchanged
    }

    /**
     * Wrap a non-CompoundTag top level to make writeNbt easier
     */
    private static CompoundTag wrap(Tag t)
    {
        CompoundTag wrap = new CompoundTag();
        wrap.put("value", t);
        return wrap;
    }

    /**
     * Rough capacity estimate to reduce ByteBuf expansions
     */
    private static int sizeHint(Tag t)
    {
        if (t instanceof CompoundTag ct) return Math.max(1, ct.size() * 4);
        if (t instanceof ListTag lt) return Math.max(1, lt.size() * 4);
        return 4;
    }
}

