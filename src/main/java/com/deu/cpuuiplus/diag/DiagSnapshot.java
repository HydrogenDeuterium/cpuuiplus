package com.deu.cpuuiplus.diag;

import appeng.api.stacks.AEKey;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One server-side diagnosis snapshot: per-row reasons plus the CPU-level load.
 */
public record DiagSnapshot(Map<AEKey, DiagEntry> entries, CpuLoad load) {

    public static final DiagSnapshot EMPTY = new DiagSnapshot(Map.of(), CpuLoad.NONE);

    public DiagSnapshot {
        entries = entries == null || entries.isEmpty()
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(entries));
        load = load == null ? CpuLoad.NONE : load;
    }

    public DiagEntry get(AEKey key) {
        return entries.get(key);
    }
}
