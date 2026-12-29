package com.wintercogs.beyonddimensions.api.dimensionnet.rule;

import org.jetbrains.annotations.Nullable;

/**
 * Rule before resources enter the dimensional network. Read only: put changes in the plan and side effects in {@link InsertPlan#onCommit}.
 * Called for simulation and execution; the same state must produce the same plan
 */
@FunctionalInterface
public interface InsertRule
{
    /**
     * @return plan, or null to pass to later rules
     */
    @Nullable InsertPlan plan(StorageRequest request);
}
