package com.deu.cpuuiplus.diag;

import appeng.api.stacks.AEKey;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Diagnosis of one crafting task row, keyed by the item the row shows.
 *
 * @param key     the primary output of the task
 * @param code    reason for the current state
 * @param layer   0 when the output is not consumed by any other task of the job,
 *                otherwise 1 + the layer of the consuming task (final product first)
 * @param missing      input requirements of the pattern that still have a deficit
 *                     after counting in-transit production (capped for the tooltip)
 * @param missingCount total number of truly missing input kinds before the tooltip cap
 */
public record DiagEntry(AEKey key, DiagCode code, int layer, List<Missing> missing, int missingCount) {

    public DiagEntry(AEKey key, DiagCode code, int layer, List<Missing> missing) {
        this(key, code, layer, missing, countTerminalMissing(missing));
    }

    public DiagEntry {
        missing = List.copyOf(missing);
        missingCount = Math.max(missingCount, countTerminalMissing(missing));
    }

    private static int countTerminalMissing(List<Missing> missing) {
        return (int) missing.stream()
                .filter(m -> m.terminal() && m.isMissing())
                .count();
    }

    /**
     * One input requirement of the pattern.
     *
     * @param key       the input item
     * @param inventory how much the CPU inventory currently holds
     * @param inTransit how much an already-dispatched upstream task owes this CPU
     * @param need      how much one dispatch of the pattern requires
     * @param terminal  true when nothing is in transit and no task of this job
     *                  produces the input, i.e. the input is truly missing
     */
    public record Missing(AEKey key, long inventory, long inTransit, long need, boolean terminal) {

        public Missing {
            inventory = Math.max(0L, inventory);
            inTransit = Math.max(0L, inTransit);
            need = Math.max(0L, need);
        }

        /** How much is available or already on its way, clamped at Long.MAX_VALUE. */
        public long have() {
            if (inventory > Long.MAX_VALUE - inTransit) {
                return Long.MAX_VALUE;
            }
            return inventory + inTransit;
        }

        public long deficit() {
            long have = have();
            return have >= need ? 0L : need - have;
        }

        /** How much of the requirement is covered by inventory plus in-transit, along [0, 1]. */
        public double coverage() {
            return need <= 0L ? 1.0d : Math.min(1.0d, (double) have() / (double) need);
        }

        public boolean isMissing() {
            return have() < need;
        }
    }

    /**
     * Short row chip for a blocker, e.g. {@code 缺料 · 2 种} or {@code 供应器锁定}.
     * Only "truly missing" inputs ({@link Missing#terminal()}) are counted.
     */
    public Component chip() {
        Component label = Component.translatable(code.translationKey()).withStyle(code.color());
        if (missingCount > 0) {
            label = Component.translatable("cpuuiplus.diag.chip_count", label, missingCount)
                    .withStyle(code.color());
        }
        return Component.literal(" \u00b7 ").append(label);
    }

    /** One-line explanation for a non-missing blocker. */
    public Component hintLine() {
        return Component.translatable(code.hintKey()).withStyle(ChatFormatting.GRAY);
    }

    /**
     * Tooltip lines for a missing-input row: {@code name 需要 X · 库存 Y · 在途 Z（缺 D）}.
     * Truly missing inputs are listed first and coloured red; inputs that still have
     * an in-transit deficit are gold. Fully covered inputs are never sent here.
     * At most {@code max} lines are returned plus an ellipsis marker.
     */
    public List<Component> missingLines(int max) {
        List<Missing> deficient = new ArrayList<>(missing.size());
        for (Missing requirement : missing) {
            if (requirement.isMissing()) {
                deficient.add(requirement);
            }
        }
        deficient.sort(Comparator
                .comparingInt((Missing m) -> m.terminal() ? 0 : 1)
                .thenComparingDouble(Missing::coverage)
                .thenComparing(Comparator.comparingLong(Missing::deficit).reversed()));

        if (deficient.isEmpty()) {
            return List.of();
        }
        List<Component> lines = new ArrayList<>(Math.min(deficient.size(), max) + 1);
        int shown = 0;
        for (Missing requirement : deficient) {
            if (shown >= max) {
                lines.add(Component.literal("\u2026").withStyle(ChatFormatting.GRAY));
                break;
            }
            ChatFormatting color = requirement.terminal() ? ChatFormatting.RED : ChatFormatting.GOLD;
            MutableComponent line = Component.translatable("cpuuiplus.diag.missing_line",
                    requirement.key().getDisplayName().copy().withStyle(color),
                    Long.toString(requirement.need()),
                    Long.toString(requirement.inventory()),
                    Long.toString(requirement.inTransit()),
                    Long.toString(requirement.deficit())).withStyle(color);
            lines.add(line);
            shown++;
        }
        return lines;
    }

    public Component tooltipLine() {
        return Component.translatable("cpuuiplus.diag.tooltip",
                Component.translatable(code.translationKey()).withStyle(code.color()));
    }
}
