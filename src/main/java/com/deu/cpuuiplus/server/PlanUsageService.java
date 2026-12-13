package com.deu.cpuuiplus.server;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import com.deu.cpuuiplus.CpuUiPlus;
import com.deu.cpuuiplus.diag.Consumer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Derives, for every material of a crafting plan, the recipes of the plan that
 * will consume it, sorted by required amount.
 *
 * <p>The plan summary sent to the client only has aggregated amounts, so this
 * runs on the server while the full {@link ICraftingPlan} (with its
 * {@code patternTimes}) is still available.</p>
 */
public final class PlanUsageService {

    private static final int MAX_CONSUMERS = 3;

    private PlanUsageService() {
    }

    /**
     * @return material key -&gt; up to three consumers (recipe primary output + required amount),
     *         largest requirement first
     */
    public static Map<AEKey, List<Consumer>> build(ICraftingPlan plan) {
        if (plan == null) {
            return Map.of();
        }
        Map<IPatternDetails, Long> times = plan.patternTimes();
        if (times == null || times.isEmpty()) {
            return Map.of();
        }
        // Only attribute to keys that actually appear as rows of the plan screen:
        // tag inputs (any plank) must not flood the payload with unused candidates.
        Set<AEKey> visible = new LinkedHashSet<>();
        addKeys(visible, plan.missingItems());
        addKeys(visible, plan.usedItems());
        addKeys(visible, plan.emittedItems());
        // Pattern outputs are rows too (crafted intermediates have neither a
        // stored nor a missing amount), so they must be attributable as well.
        for (IPatternDetails pattern : times.keySet()) {
            if (pattern == null || pattern.getOutputs() == null) {
                continue;
            }
            for (GenericStack output : pattern.getOutputs()) {
                if (output != null && output.what() != null) {
                    visible.add(output.what());
                }
            }
        }
        if (visible.isEmpty()) {
            return Map.of();
        }

        Map<AEKey, Map<AEKey, Long>> totals = new HashMap<>();
        for (Map.Entry<IPatternDetails, Long> task : times.entrySet()) {
            IPatternDetails pattern = task.getKey();
            long timesCount = task.getValue() == null ? 0L : task.getValue();
            if (pattern == null || timesCount <= 0) {
                continue;
            }
            GenericStack primary = pattern.getPrimaryOutput();
            if (primary == null || primary.what() == null) {
                continue;
            }
            AEKey target = primary.what();
            for (IPatternDetails.IInput input : pattern.getInputs()) {
                if (input == null) {
                    continue;
                }
                long required = saturatingMultiply(timesCount, Math.max(1L, input.getMultiplier()));
                GenericStack[] possibleInputs = input.getPossibleInputs();
                if (possibleInputs == null) {
                    continue;
                }
                for (GenericStack possible : possibleInputs) {
                    if (possible == null || possible.what() == null || possible.what().equals(target)) {
                        continue;
                    }
                    if (!visible.contains(possible.what())) {
                        continue;
                    }
                    totals.computeIfAbsent(possible.what(), key -> new HashMap<>())
                            .merge(target, required, PlanUsageService::add);
                    // The plan does not tell which alternative was actually used;
                    // attributing to the first displayed candidate is the closest match.
                    break;
                }
            }
        }

        Map<AEKey, List<Consumer>> result = new HashMap<>(Math.max(4, totals.size()));
        for (Map.Entry<AEKey, Map<AEKey, Long>> byKey : totals.entrySet()) {
            List<Map.Entry<AEKey, Long>> ranked = new ArrayList<>(byKey.getValue().entrySet());
            ranked.sort(Map.Entry.<AEKey, Long>comparingByValue(Comparator.reverseOrder()));
            List<Consumer> consumers = new ArrayList<>(Math.min(MAX_CONSUMERS, ranked.size()));
            for (int i = 0; i < ranked.size() && i < MAX_CONSUMERS; i++) {
                consumers.add(new Consumer(ranked.get(i).getKey(), ranked.get(i).getValue()));
            }
            result.put(byKey.getKey(), List.copyOf(consumers));
        }
        debugUnattributed(times.size(), visible, result);
        return Map.copyOf(result);
    }

    private static void debugUnattributed(int patterns, Set<AEKey> visible,
                                          Map<AEKey, List<Consumer>> usage) {
        StringBuilder missing = new StringBuilder();
        for (AEKey key : visible) {
            if (usage.containsKey(key)) {
                continue;
            }
            if (missing.length() > 0) {
                missing.append(", ");
            }
            missing.append(key.getDisplayName().getString());
            if (missing.length() > 200) {
                missing.append(", …");
                break;
            }
        }
        CpuUiPlus.debug("plan usage: {} patterns, {} rows, {} attributed rows; no consumer: [{}]",
                patterns, visible.size(), usage.size(), missing);
    }

    private static void addKeys(Set<AEKey> target, KeyCounter source) {
        if (source == null) {
            return;
        }
        for (AEKey key : source.keySet()) {
            if (key != null) {
                target.add(key);
            }
        }
    }

    private static long add(long a, long b) {
        try {
            return Math.addExact(a, b);
        } catch (ArithmeticException e) {
            return Long.MAX_VALUE;
        }
    }

    private static long saturatingMultiply(long a, long b) {
        try {
            return Math.multiplyExact(a, b);
        } catch (ArithmeticException e) {
            return Long.MAX_VALUE;
        }
    }
}
