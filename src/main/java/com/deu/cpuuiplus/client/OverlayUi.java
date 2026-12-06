package com.deu.cpuuiplus.client;

import net.minecraft.client.gui.GuiGraphics;

/**
 * A self-drawn strip of controls rendered on top of an AE2 screen through
 * Forge's screen events instead of the screen's own widget tree.
 */
public interface OverlayUi {

    void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick);

    boolean handleClick(double mouseX, double mouseY, int button);

    boolean handleKey(int keyCode, int scanCode, int modifiers);

    boolean handleChar(char codePoint, int modifiers);
}
