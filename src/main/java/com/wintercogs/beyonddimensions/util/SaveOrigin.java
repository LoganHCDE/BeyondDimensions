package com.wintercogs.beyonddimensions.util;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

import java.util.function.Function;

/**
 * Relationship between the current world and 1.21.1. Old data may not have a version, so all decisions about who wrote it depend on this.
 * NetRegistryIndex determines and saves it before any chunks or players are read.
 */
public enum SaveOrigin implements StringRepresentable
{
    /**
     * Written only by 26.x
     */
    CURRENT("current"),
    /**
     * Upgraded directly from 1.21.1, with old networks imported under their original IDs
     */
    IMPORTED("imported"),
    /**
     * Opened in another 26.x version after 1.21.1: old networks were not imported, and the same ID may have belonged to two networks
     */
    MIXED("mixed");

    public static final EnumCodec<SaveOrigin> CODEC = StringRepresentable.fromEnum(SaveOrigin::values);

    /**
     * Network ID bound to an item, written as {@code {id: number}}; other versions write a standalone number, identifying the binding origin
     */
    public static final Codec<Integer> BOUND_NET_ID = Codec.either(Codec.INT.fieldOf("id").codec(), Codec.INT)
            .xmap(saved -> saved.map(Function.identity(), SaveOrigin::boundByOtherVersion), Either::left);

    // Chunks are read on worker threads
    private static volatile SaveOrigin world = CURRENT;

    private final String name;

    SaveOrigin(String name)
    {
        this.name = name;
    }

    public static SaveOrigin ofWorld()
    {
        return world;
    }

    public static void setWorld(SaveOrigin origin)
    {
        world = origin;
    }

    // In a mixed world, an old ID may point to someone else's network, so the player must bind it again
    private static int boundByOtherVersion(int netId)
    {
        return world == MIXED ? -1 : netId;
    }

    @Override
    public String getSerializedName()
    {
        return name;
    }
}
