package com.deu.cpuuiplus.diag;

/**
 * CPU-level parallel budget snapshot shipped alongside the row diagnosis.
 *
 * <p>AE2 dispatches up to {@code coProcessors + 1} patterns per CPU tick. The
 * fields are descriptive only and never change AE2's dispatch. {@code used} is
 * the sum of AE2's three-tick {@code usedOps} rolling window, which is the same
 * number AE2 compares against the budget.</p>
 *
 * @param budget {@code coProcessors + 1}, the number of parallel dispatch slots
 * @param used   dispatch slots currently accounted for
 * @param ready  number of diagnosed rows that are ready to dispatch
 */
public record CpuLoad(int budget, int used, int ready) {

    public static final CpuLoad NONE = new CpuLoad(0, 0, 0);

    public CpuLoad {
        budget = Math.max(0, budget);
        used = Math.max(0, used);
        ready = Math.max(0, ready);
    }

    public int free() {
        return Math.max(0, budget - used);
    }

    /**
     * There are ready rows, but no dispatch slot left for them. This is what the
     * CPU title calls "并行满载"; it is not an error, just the current ceiling.
     */
    public boolean saturated() {
        return ready > 0 && free() == 0;
    }
}
