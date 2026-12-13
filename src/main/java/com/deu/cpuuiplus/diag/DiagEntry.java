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
 * @param code    short reason shown as a chip
 * @param layer   0 when the output is not consumed by any other task of the job,
 *                otherwise 1 + the layer of the consuming task (final product first)
 * @param missing input requirements of the pattern (missing first is not implied)
 */
public record DiagEntry(AEKey key, DiagCode code, int layer, List<Missing> missing) {

    /**
     * One input requirement of the pattern.
     *
     * @param key  the input item
     * @param have how much the CPU inventory currently holds
     * @param need how much one dispatch of the pattern requires
     */
    public record Missing(AEKey key, long have, long need) {

        public long deficit() {
            return Math.max(0L, need - have);
        }

        /** How much of the requirement is already covered, along [0, 1]. */
        public double coverage() {
            return need <= 0L ? 1.0d : Math.min(1.0d, (double) have / (double) need);
        }

        public boolean isMissing() {
            return have < need;
        }
    }

    public Component chip() {
        Component label = Component.translatable(code.translationKey()).withStyle(code.color());
        long missingCount = missing.stream().filter(Missing::isMissing).count();
        if (missingCount > 0L) {
            label = Component.translatable("cpuuiplus.diag.chip_count", label, missingCount)
                    .withStyle(code.color());
        }
        return Component.literal(" \u00b7 ").append(label);
    }

    /**
     * Chip for a row that is only planned (not executing yet): {@code 等待原料：have/need}
     * of the worst-covered missing input. The item itself is intentionally omitted
     * here to keep the narrow row readable; the tooltip names it.
     *
     * <p>Fully missing inputs are red, partially supplied ones gold.</p>
     */
    public Component pendingChip() {
        Missing worst = worstMissing();
        if (worst == null) {
            return chip();
        }
        ChatFormatting color = worst.have() <= 0L ? ChatFormatting.RED : ChatFormatting.GOLD;
        MutableComponent text = Component.translatable("cpuuiplus.diag.waiting_inputs",
                Long.toString(worst.have()), Long.toString(worst.need())).withStyle(color);
        return Component.literal(" \u00b7 ").append(text);
    }

    /** @return the missing input with the lowest coverage (largest deficit on ties) */
    public Missing worstMissing() {
        Missing worst = null;
        for (Missing candidate : missing) {
            if (!candidate.isMissing()) {
                continue;
            }
            if (worst == null
                    || candidate.coverage() < worst.coverage()
                    || (candidate.coverage() == worst.coverage()
                    && candidate.deficit() > worst.deficit())) {
                worst = candidate;
            }
        }
        return worst;
    }

    /** @return every requirement, missing inputs first (worst coverage first), then covered ones */
    public List<Missing> sortedRequirements() {
        List<Missing> sorted = new ArrayList<>(missing);
        sorted.sort(Comparator
                .comparingInt((Missing m) -> m.isMissing() ? 0 : 1)
                .thenComparingDouble(Missing::coverage)
                .thenComparing(Comparator.comparingLong(Missing::deficit).reversed()));
        return sorted;
    }

    /**
     * Tooltip lines for a planned row: {@code have/need name}, missing inputs first
     * (worst coverage first), then already-covered inputs; red for missing, green
     * for covered; at most {@code max} lines plus an ellipsis marker.
     */
    public List<Component> requirementLines(int max) {
        if (missing.isEmpty()) {
            return List.of(tooltipLine());
        }
        List<Missing> sorted = sortedRequirements();
        List<Component> lines = new ArrayList<>(Math.min(sorted.size(), max) + 1);
        int shown = 0;
        for (Missing requirement : sorted) {
            if (shown >= max) {
                lines.add(Component.literal("\u2026").withStyle(ChatFormatting.GRAY));
                break;
            }
            ChatFormatting color = requirement.isMissing() ? ChatFormatting.RED : ChatFormatting.GREEN;
            MutableComponent line = Component.literal(requirement.have() + "/" + requirement.need() + " ")
                    .withStyle(color);
            line.append(requirement.key().getDisplayName().copy().withStyle(color));
            lines.add(line);
            shown++;
        }
        return lines;
    }

    public Component tooltipLine() {
        return Component.translatable("cpuuiplus.diag.tooltip",
                Component.translatable(code.translationKey()).withStyle(code.color()));
    }

    public Component missingLine(Missing m) {
        return Component.translatable("cpuuiplus.diag.missing_line",
                m.key().getDisplayName(), Long.toString(m.have()), Long.toString(m.need()))
                .withStyle(code.color());
    }
}
