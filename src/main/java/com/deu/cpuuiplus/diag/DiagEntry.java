package com.deu.cpuuiplus.diag;

import appeng.api.stacks.AEKey;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;

/**
 * Diagnosis of one crafting task row, keyed by the item the row shows.
 *
 * @param key     the primary output of the task
 * @param code    short reason shown as a chip
 * @param missing inputs that are not available in the CPU inventory (limited)
 */
public record DiagEntry(AEKey key, DiagCode code, List<Missing> missing) {

    /**
     * One input that is missing from the CPU inventory.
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
    }

    public Component chip() {
        Component label = Component.translatable(code.translationKey()).withStyle(code.color());
        if (!missing.isEmpty()) {
            label = Component.translatable("cpuuiplus.diag.chip_count", label, missing.size())
                    .withStyle(code.color());
        }
        return Component.literal(" \u00b7 ").append(label);
    }

    /**
     * Chip for a row that is only planned (not executing yet): {@code have / need}
     * of the worst-covered missing input. The item itself is intentionally omitted
     * here to keep the narrow row readable; the tooltip names it.
     */
    public Component pendingChip() {
        Missing worst = worstMissing();
        if (worst == null || worst.key() == null) {
            return chip();
        }
        Component label = Component.translatable(code.translationKey()).withStyle(code.color());
        MutableComponent text = Component.translatable("cpuuiplus.diag.chip_have_need",
                label, Long.toString(worst.have()), Long.toString(worst.need()));
        return Component.literal(" \u00b7 ").append(text.withStyle(code.color()));
    }

    /** @return the missing input with the lowest coverage (largest deficit on ties) */
    public Missing worstMissing() {
        Missing worst = null;
        for (Missing candidate : missing) {
            if (worst == null
                    || candidate.coverage() < worst.coverage()
                    || (candidate.coverage() == worst.coverage()
                    && candidate.deficit() > worst.deficit())) {
                worst = candidate;
            }
        }
        return worst;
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
