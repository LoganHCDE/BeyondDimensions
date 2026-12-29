package com.wintercogs.beyonddimensions.api.dimensionnet.rule;

/**
 * Effect run after the operation commits, never during simulation. It may modify storage as a new operation subject to normal rules
 */
@FunctionalInterface
public interface StorageEffect
{
    /**
     * @param amount amount actually accepted or given in this step
     */
    void run(StorageRequest request, long amount);
}
