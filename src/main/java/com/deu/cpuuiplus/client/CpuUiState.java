package com.deu.cpuuiplus.client;

import com.deu.cpuuiplus.CpuUiPlus;
import com.deu.cpuuiplus.CpuUiPlus.CpuUiConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * The search box / sort button strip under the crafting status table.
 * Rendered and driven manually through Forge screen events; the EditBox is a
 * plain state object here, not part of the screen's widget tree.
 */
public final class CpuUiState {

    private static final int HEIGHT = 18;
    private static final int SEARCH_WIDTH = 120;
    private static final int BUTTON_WIDTH = 64;
    private static final int GAP = 6;

    private final CpuTableModel model;
    private final CpuUiScreenAccess access;

    private final EditBox search;
    private final int x;
    private final int y;
    private final int buttonX;
    private final int buttonY;

    public CpuUiState(CpuTableModel model, CpuUiScreenAccess access) {
        this.model = model;
        this.access = access;

        Screen screen = access.cpuuiplus$screen();
        int guiTop = access.cpuuiplus$guiTop();
        // AE2 centres its screens vertically, so this is the panel height.
        int guiHeight = screen.height - 2 * guiTop;
        this.x = access.cpuuiplus$guiLeft() + 8;
        this.y = Math.min(guiTop + guiHeight + 4, screen.height - HEIGHT - 2);
        this.buttonX = x + SEARCH_WIDTH + GAP;
        this.buttonY = y;

        this.search = new EditBox(Minecraft.getInstance().font, x, y, SEARCH_WIDTH, HEIGHT,
                Component.translatable("cpuuiplus.search.hint"));
        this.search.setMaxLength(64);
        this.search.setValue(model.query());
        this.search.setFocused(false);
        this.search.setResponder(value -> {
            model.setQuery(value);
            model.refresh(access);
        });
        CpuUiPlus.debug("ui created: screen={} gui=({},{}) strip=({},{})",
                screen.getClass().getSimpleName(), access.cpuuiplus$guiLeft(), guiTop, x, y);
    }

    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (CpuUiConfig.searchEnabled()) {
            search.render(graphics, mouseX, mouseY, partialTick);
        }

        Minecraft mc = Minecraft.getInstance();
        boolean hovered = mouseX >= buttonX && mouseX < buttonX + BUTTON_WIDTH
                && mouseY >= buttonY && mouseY < buttonY + HEIGHT;
        int border = hovered ? 0xFFFFFFFF : 0xFF9A9A9A;
        graphics.fill(buttonX, buttonY, buttonX + BUTTON_WIDTH, buttonY + HEIGHT, 0x66000000);
        graphics.fill(buttonX, buttonY, buttonX + BUTTON_WIDTH, buttonY + 1, border);
        graphics.fill(buttonX, buttonY + HEIGHT - 1, buttonX + BUTTON_WIDTH, buttonY + HEIGHT, border);
        graphics.fill(buttonX, buttonY, buttonX + 1, buttonY + HEIGHT, border);
        graphics.fill(buttonX + BUTTON_WIDTH - 1, buttonY, buttonX + BUTTON_WIDTH, buttonY + HEIGHT, border);

        Component label = Component.translatable("cpuuiplus.sort.label",
                Component.translatable(model.mode().translationKey()));
        int labelWidth = mc.font.width(label);
        graphics.drawString(mc.font, label,
                buttonX + (BUTTON_WIDTH - labelWidth) / 2, buttonY + 5, 0xFFFFFFFF, false);

        Component count = Component.translatable("cpuuiplus.count",
                model.visibleCount(), model.totalCount());
        graphics.drawString(mc.font, count, buttonX + BUTTON_WIDTH + GAP, y + 5, 0xFFB0B0B0, false);
    }

    public boolean handleClick(double mouseX, double mouseY, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        if (CpuUiConfig.searchEnabled() && search.isMouseOver(mouseX, mouseY)) {
            search.setFocused(true);
            search.mouseClicked(mouseX, mouseY, button);
            return true;
        }
        if (search.isFocused()) {
            search.setFocused(false);
        }
        if (mouseX >= buttonX && mouseX < buttonX + BUTTON_WIDTH
                && mouseY >= buttonY && mouseY < buttonY + HEIGHT) {
            model.setMode(model.mode().next());
            model.refresh(access);
            return true;
        }
        return false;
    }

    public boolean handleKey(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_F
                && (modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
            search.setFocused(true);
            return true;
        }
        if (!search.isFocused()) {
            return false;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (!search.getValue().isEmpty()) {
                // setValue() does not fire the responder, so refresh explicitly.
                search.setValue("");
                model.setQuery("");
                model.refresh(access);
            } else {
                search.setFocused(false);
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            search.setFocused(false);
            return true;
        }
        search.keyPressed(keyCode, scanCode, modifiers);
        return true;
    }

    public boolean handleChar(char codePoint, int modifiers) {
        if (!search.isFocused()) {
            return false;
        }
        search.charTyped(codePoint, modifiers);
        return true;
    }
}


