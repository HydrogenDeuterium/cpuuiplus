package com.deu.cpuuiplus.client;

import net.minecraft.client.gui.screens.Screen;

/**
 * Implemented by the mixin on {@code CraftConfirmScreen} (the crafting plan
 * preview) so the overlay events can reach it.
 */
public interface PlanScreenAccess {

    PlanUiState cpuuiplus$ui();

    void cpuuiplus$setUi(PlanUiState ui);

    Screen cpuuiplus$screen();

    int cpuuiplus$guiLeft();

    int cpuuiplus$guiTop();

    void cpuuiplus$resetScroll();

    int cpuuiplus$visibleCount();

    int cpuuiplus$totalCount();

    int cpuuiplus$missingKinds();
}
