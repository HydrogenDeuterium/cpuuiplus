package com.deu.cpuuiplus.diag;

/**
 * Read access to the diagnosis payload synced by
 * {@code com.deu.cpuuiplus.mixin.CraftingCPUMenuMixin}.
 */
public interface CpuDiagnosisAccessor {

    /**
     * @return the last diagnosis payload received from the server, or an empty
     * string when the server did not provide one (e.g. server without the mod)
     */
    String cpuuiplus$diagnosis();
}
