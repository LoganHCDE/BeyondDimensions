package com.wintercogs.beyonddimensions.api.dimensionnet.rule;

import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;

/**
 * One step request passed to a rule
 */
public interface StorageRequest
{
    /**
     * Resource processed in this step
     */
    IStackKey<?> key();

    /**
     * Quantity requested in this step
     */
    long amount();

    /**
     * Dimensional network
     */
    DimensionsNet net();

    /**
     * Current amount in the network, including uncommitted changes in this operation
     */
    long stored(IStackKey<?> key);
}
