package com.wintercogs.beyonddimensions.api.dimensionnet.rule;

import org.jetbrains.annotations.Nullable;

/**
 * Rule before resources leave the dimensional network. Read only: put changes in the plan and side effects in {@link ExtractPlan#onCommit}.
 * Called for simulation and execution; the same state must produce the same plan
 */
@FunctionalInterface
public interface ExtractRule
{
    /**
     * @return plan, or null to pass to later rules
     */
    @Nullable ExtractPlan plan(StorageRequest request);
}
