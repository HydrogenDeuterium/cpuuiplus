package com.deu.cpuuiplus.client;

import appeng.menu.me.crafting.CraftingStatus;
import net.minecraft.client.gui.screens.Screen;

/**
 * Implemented by the CraftingCPUScreen mixin so that screen events can reach
 * the table model and replace the displayed status.
 */
public interface CpuUiScreenAccess {

    CpuTableModel cpuuiplus$model();

    Screen cpuuiplus$screen();

    int cpuuiplus$guiLeft();

    int cpuuiplus$guiTop();

    /**
     * Replaces the status currently shown by the screen. The AE2 screen reads
     * this field every frame; the next server status update restores the full
     * status before merging.
     */
    void cpuuiplus$applyStatus(CraftingStatus status);
}
