package com.wintercogs.beyonddimensions.common.menu.interaction;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey;
import com.wintercogs.beyonddimensions.common.init.BDNetDataTypes;

import java.util.HashMap;
import java.util.Map;

/**
 * The droplets a network holds beyond its whole millibuckets, by fluid. A water bottle is a third of a bucket, or
 * 333 1/3 mB, while storage counts whole millibuckets. The rest is kept here, so three bottles add up to one bucket.
 * The value is immutable, and every amount in it is above zero.
 */
public record FluidRemainders(Map<FluidStackKey, Long> droplets)
{
    public static final FluidRemainders EMPTY = new FluidRemainders(Map.of());

    private record Entry(FluidStackKey fluid, long droplets)
    {
        private static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                FluidStackKey.CODEC.fieldOf("key").forGetter(Entry::fluid),
                Codec.LONG.fieldOf("droplets").forGetter(Entry::droplets)
        ).apply(instance, Entry::new));
    }

    public static final Codec<FluidRemainders> CODEC = Entry.CODEC.listOf().xmap(
            entries ->
            {
                FluidRemainders read = EMPTY;
                for (Entry entry : entries)
                    read = read.with(entry.fluid(), read.get(entry.fluid()) + entry.droplets());
                return read;
            },
            remainders -> remainders.droplets.entrySet().stream().map(e -> new Entry(e.getKey(), e.getValue())).toList());

    public FluidRemainders
    {
        droplets = Map.copyOf(droplets);
    }

    public long get(FluidStackKey fluid)
    {
        return droplets.getOrDefault(fluid, 0L);
    }

    public FluidRemainders with(FluidStackKey fluid, long amount)
    {
        Map<FluidStackKey, Long> next = new HashMap<>(droplets);
        if (amount > 0L)
            next.put(fluid, amount);
        else
            next.remove(fluid);
        return new FluidRemainders(next);
    }

    /**
     * Adds up both networks. A sum of a whole millibucket or more goes into storage at the next transfer.
     */
    public static FluidRemainders merge(FluidRemainders kept, FluidRemainders absorbed)
    {
        FluidRemainders merged = kept;
        for (Map.Entry<FluidStackKey, Long> entry : absorbed.droplets.entrySet())
            merged = merged.with(entry.getKey(), merged.get(entry.getKey()) + entry.getValue());
        return merged;
    }

    static long of(DimensionsNet net, FluidStackKey fluid)
    {
        return net.getExistingData(BDNetDataTypes.FLUID_REMAINDERS.get()).orElse(EMPTY).get(fluid);
    }

    static void set(DimensionsNet net, FluidStackKey fluid, long amount)
    {
        if (of(net, fluid) != amount)
            net.updateData(BDNetDataTypes.FLUID_REMAINDERS.get(), remainders -> remainders.with(fluid, amount));
    }
}
