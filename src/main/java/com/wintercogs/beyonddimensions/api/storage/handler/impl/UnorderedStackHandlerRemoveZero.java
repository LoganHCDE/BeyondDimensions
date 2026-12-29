package com.wintercogs.beyonddimensions.api.storage.handler.impl;

/**
 * Unordered storage implementation (remove-on-zero policy):
 * - When the amount reaches 0, remove the key from storage/indexes and free the slot.
 * - Serialization omits entries with amount <=0 (subject to the base serializeNBT policy).
 * <p>
 * The abstract base class handles most logic according to ZeroPolicy; no overrides are needed.
 */
public class UnorderedStackHandlerRemoveZero extends AbstractUnorderedStackHandler
{

    public UnorderedStackHandlerRemoveZero(UiTimestampPolicy uiTimestampPolicy)
    {
        super(ZeroPolicy.REMOVE_ON_ZERO, uiTimestampPolicy);
    }

    public UnorderedStackHandlerRemoveZero(UiTimestampPolicy uiTimestampPolicy, long slotCapacity, int slotMaxSize)
    {
        super(ZeroPolicy.REMOVE_ON_ZERO, uiTimestampPolicy);
        this.slotCapacity = slotCapacity;
        this.slotMaxSize = slotMaxSize;
    }
}