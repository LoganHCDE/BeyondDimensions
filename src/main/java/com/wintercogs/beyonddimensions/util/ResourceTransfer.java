package com.wintercogs.beyonddimensions.util;

import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;

import java.util.function.ToLongFunction;

/**
 * Transfer resources from one place to another without extracting and returning them: simulate what the source can give and the destination can accept, then extract only that amount
 */
public final class ResourceTransfer
{
    /**
     * Extract or insert by resource and amount; only calculate when simulate is true
     */
    @FunctionalInterface
    public interface Operation
    {
        KeyAmount apply(IStackKey<?> key, long amount, boolean simulate);
    }

    /**
     * Return extracted resources that were not delivered to the source; the source handles anything it cannot accept, which must not be lost
     */
    @FunctionalInterface
    public interface Restore
    {
        void apply(IStackKey<?> key, long amount);
    }

    private ResourceTransfer()
    {
    }

    /**
     * The source's first simulation selects the specific resource to give (such as a fuzzy-matched variant); subsequent extraction uses that exact resource
     *
     * @param extract extract from the source
     * @param restore return to the source, used only if the destination accepts less than simulated
     * @param accepts how much the destination can accept, simulated without modifying it
     * @param place   place extracted resources in the destination and return the unplaced amount, excluding any amount beyond the extraction
     * @return resources placed in the destination
     */
    public static KeyAmount move(IStackKey<?> key, long amount, Operation extract, Restore restore,
                                 ToLongFunction<KeyAmount> accepts, ToLongFunction<KeyAmount> place)
    {
        KeyAmount offer = extract.apply(key, amount, true);
        if (offer.isEmpty())
            return offer;
        long fits = Math.min(offer.amount(), accepts.applyAsLong(offer));
        if (fits <= 0L)
            return new KeyAmount(offer.key(), 0L);
        KeyAmount taken = extract.apply(offer.key(), fits, false);
        if (taken.isEmpty())
            return taken;
        long left = Math.clamp(place.applyAsLong(taken), 0L, taken.amount());
        // Only a mismatch between simulated and actual acceptance leaves a remainder; return it to the source
        if (left > 0L)
            restore.apply(taken.key(), left);
        return new KeyAmount(taken.key(), taken.amount() - left);
    }
}
