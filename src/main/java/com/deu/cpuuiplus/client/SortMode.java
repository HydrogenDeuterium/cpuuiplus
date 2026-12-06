package com.deu.cpuuiplus.client;

/**
 * How the crafting status table is ordered.
 */
public enum SortMode {

    /**
     * Status first: items being crafted, then waiting items, then already stored ones.
     */
    SMART("cpuuiplus.sort.smart"),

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
        return this == SMART ? VANILLA : SMART;
    }
}
