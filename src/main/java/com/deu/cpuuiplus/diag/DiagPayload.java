package com.deu.cpuuiplus.diag;

import appeng.api.stacks.AEKey;

import java.util.List;
import java.util.Map;

/**
 * Everything the client needs for the crafting status decoration: per-row
 * diagnosis plus, for missing materials, the tasks that consume them.
 *
 * @param entries row diagnosis keyed by the row's primary output
 * @param usage   per material, the consuming tasks sorted by required amount
 */
public record DiagPayload(Map<AEKey, DiagEntry> entries, Map<AEKey, List<Consumer>> usage) {

    public static final DiagPayload EMPTY = new DiagPayload(Map.of(), Map.of());
}
