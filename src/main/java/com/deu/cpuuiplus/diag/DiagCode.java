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

    public ChatFormatting color() {
        return color;
    }
}
