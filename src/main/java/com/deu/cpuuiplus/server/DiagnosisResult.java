package com.deu.cpuuiplus.server;

import appeng.api.stacks.AEKey;
import com.deu.cpuuiplus.diag.Consumer;
import com.deu.cpuuiplus.diag.DiagEntry;

import java.util.List;
import java.util.Map;

/**
 * Server-side diagnosis result: one row per primary output, plus (for missing
 * materials) the crafting targets that consume each missing key.
 *
 * @param entries per-row diagnosis
 * @param usage   missing key -> up to three largest consuming tasks
 */
public record DiagnosisResult(List<DiagEntry> entries, Map<AEKey, List<Consumer>> usage) {

    public DiagnosisResult {
        entries = List.copyOf(entries);
        usage = Map.copyOf(usage);
    }

    public static final DiagnosisResult EMPTY = new DiagnosisResult(List.of(), Map.of());
}
