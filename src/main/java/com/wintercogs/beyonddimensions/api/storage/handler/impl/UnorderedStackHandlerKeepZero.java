package com.wintercogs.beyonddimensions.api.storage.handler.impl;

/**
 * Unordered storage implementation (keep-zero policy):
 * - When the amount reaches 0, retain the key and its slot (in slotIndex/posMap), with amount 0 in storage.
 * - Serialization writes zero-amount entries (subject to the base serializeNBT policy).
 * <p>
 * Other behavior (insertion, extraction, event broadcasts, type buckets, etc.) comes from the abstract base class.
 */
public class UnorderedStackHandlerKeepZero extends AbstractUnorderedStackHandler
{

    public UnorderedStackHandlerKeepZero(UiTimestampPolicy uiTimestampPolicy)
    {
        super(ZeroPolicy.KEEP_ZERO, uiTimestampPolicy);
    }

    public UnorderedStackHandlerKeepZero(UiTimestampPolicy uiTimestampPolicy, long slotCapacity, int slotMaxSize)
    {
        super(ZeroPolicy.KEEP_ZERO, uiTimestampPolicy);
        this.slotCapacity = slotCapacity;
        this.slotMaxSize = slotMaxSize;
    }
}