package com.deu.cpuuiplus.client;

import appeng.menu.me.crafting.CraftingStatusEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * A coarse status for one row of the crafting status table.
 */
public enum CpuRowStatus {

    ACTIVE("active", ChatFormatting.GREEN),
    WAITING("waiting", ChatFormatting.GOLD),
    STORED("stored", ChatFormatting.GRAY),
    NONE(null, null);

    private final String key;
    private final ChatFormatting color;

    CpuRowStatus(String key, ChatFormatting color) {
        this.key = key;
        this.color = color;
    }

    public static CpuRowStatus of(CraftingStatusEntry entry) {
        if (entry.getActiveAmount() > 0) {
            return ACTIVE;
        }
        if (entry.getPendingAmount() > 0) {
            return WAITING;
        }
        if (entry.getStoredAmount() > 0) {
            return STORED;
        }
        return NONE;
    }

    public Component chip() {
        return Component.literal(" \u00b7 ")
                .append(Component.translatable("cpuuiplus.chip." + key).withStyle(color));
    }

    public Component tooltipLine() {
        return Component.translatable("cpuuiplus.tooltip." + key).withStyle(color);
    }
}
