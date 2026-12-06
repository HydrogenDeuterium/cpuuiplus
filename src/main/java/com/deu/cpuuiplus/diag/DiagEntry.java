package com.deu.cpuuiplus.diag;

import appeng.api.stacks.AEKey;
import net.minecraft.network.chat.Component;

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
     * @param key    the input item
     * @param amount how many are still missing
     */
    public record Missing(AEKey key, long amount) {
    }

    public Component chip() {
        Component label = Component.translatable(code.translationKey()).withStyle(code.color());
        if (!missing.isEmpty()) {
            label = Component.translatable("cpuuiplus.diag.chip_count", label, missing.size())
                    .withStyle(code.color());
        }
        return Component.literal(" \u00b7 ").append(label);
    }

    public Component tooltipLine() {
        return Component.translatable("cpuuiplus.diag.tooltip",
                Component.translatable(code.translationKey()).withStyle(code.color()));
    }

    public Component missingLine(Missing m) {
        return Component.translatable("cpuuiplus.diag.missing_line",
                m.key().getDisplayName(), Long.toString(m.amount()))
                .withStyle(code.color());
    }
}
