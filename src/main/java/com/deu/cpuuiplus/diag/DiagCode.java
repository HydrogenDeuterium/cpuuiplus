package com.deu.cpuuiplus.diag;

import net.minecraft.ChatFormatting;

/**
 * Server-side reason why a crafting task is not making progress yet.
 *
 * <p>These values are shipped from the server as part of the row diagnosis and
 * are purely descriptive: they never influence AE2's own crafting logic.</p>
 */
public enum DiagCode {

    UNKNOWN("unknown", ChatFormatting.GRAY),
    READY("ready", ChatFormatting.GREEN),
    WAITING_UPSTREAM("waiting_upstream", ChatFormatting.GOLD),
    MISSING("missing", ChatFormatting.RED),
    NO_PROVIDER("no_provider", ChatFormatting.RED),
    LOCKED("locked", ChatFormatting.RED),
    BUSY("busy", ChatFormatting.YELLOW),
    /** Every matching provider's container only accepts items, but the pattern needs/produces a fluid. */
    CONTAINER_ITEM_ONLY("container_item_only", ChatFormatting.RED),
    /** Every matching provider's container only accepts fluids, but the pattern needs/produces an item. */
    CONTAINER_FLUID_ONLY("container_fluid_only", ChatFormatting.RED),
    /** Every matching provider's target container accepts neither items nor fluids (or is not connected). */
    CONTAINER_NONE("container_none", ChatFormatting.RED),
    /** The container rejects the pattern's inputs, but cannot be classified as item/fluid-only. */
    CONTAINER_REJECTED("container_rejected", ChatFormatting.RED),
    OUTPUT_BLOCKED("output_blocked", ChatFormatting.RED),
    /** The missing input is produced by another task of the same job that has not been dispatched yet. */
    UPSTREAM_PENDING("upstream_pending", ChatFormatting.YELLOW);

    private final String key;
    private final ChatFormatting color;

    DiagCode(String key, ChatFormatting color) {
        this.key = key;
        this.color = color;
    }

    public String translationKey() {
        return "cpuuiplus.diag." + key;
    }

    public String hintKey() {
        return "cpuuiplus.diag.hint." + key;
    }

    /**
     * Whether this reason should be shown on a row that is currently blocked.
     *
     * <p>Normal states ({@code READY}, waiting for an upstream task) are already
     * visible from AE2's own active/scheduled lines, so they are intentionally not
     * rendered as an extra chip. {@code OUTPUT_BLOCKED} is also omitted because
     * AE2 already puts "Can't store items" in the CPU title; duplicating it would
     * add noise without adding information.</p>
     */
    public boolean isRowBlocker() {
        return this == MISSING || this == NO_PROVIDER || this == LOCKED || this == BUSY
                || this == CONTAINER_ITEM_ONLY || this == CONTAINER_FLUID_ONLY
                || this == CONTAINER_NONE || this == CONTAINER_REJECTED;
    }

    public ChatFormatting color() {
        return color;
    }
}
