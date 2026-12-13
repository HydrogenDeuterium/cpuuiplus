package com.deu.cpuuiplus.diag;

/**
 * Implemented by {@code CraftConfirmMenu} (via mixin) to expose the plan
 * preview's "which recipes consume this missing material" payload, synced from
 * the server the same way as the CPU diagnosis.
 */
public interface PlanUsageAccessor {

    /** Encoded consumer map for the current plan, or "" when unavailable. */
    String cpuuiplus$planUsage();
}
