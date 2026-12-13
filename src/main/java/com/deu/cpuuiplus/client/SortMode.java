package com.deu.cpuuiplus.client;

/**
 * How the crafting status table is ordered.
 */
public enum SortMode {

    /**
     * Status first: items being crafted, then waiting items, then everything else.
     */
    SMART("cpuuiplus.sort.smart"),

    /**
     * Dependency order: the final product first, then its direct inputs, then
     * the inputs of the inputs, and so on (layer 0, 1, 2, ...).
     */
    LAYER("cpuuiplus.sort.layer"),

    /**
     * Keep the order AE2 itself produced.
     */
    VANILLA("cpuuiplus.sort.vanilla");

    private final String translationKey;

    SortMode(String translationKey) {
        this.translationKey = translationKey;
    }

    public String translationKey() {
        return translationKey;
    }

    public SortMode next() {
        return switch (this) {
            case SMART -> LAYER;
            case LAYER -> VANILLA;
            case VANILLA -> SMART;
        };
    }
}
