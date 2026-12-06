package com.deu.cpuuiplus.client;

import appeng.menu.me.crafting.CraftingPlanSummaryEntry;
import com.deu.cpuuiplus.CpuUiPlus;
import com.deu.cpuuiplus.CpuUiPlus.CpuUiConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Search box and "missing only" toggle for the crafting plan preview
 * ({@code CraftConfirmScreen}). The plan entries themselves are filtered by the
 * screen mixin; this class only owns the input state and the strip rendering.
 */
public final class PlanUiState implements OverlayUi {

    private static final int HEIGHT = 18;
    private static final int SEARCH_WIDTH = 120;
    private static final int BUTTON_WIDTH = 64;
    private static final int GAP = 6;

    /** Missing first, biggest gap on top; ties keep the original plan order. */
    private static final Comparator<CraftingPlanSummaryEntry> MISSING_ORDER =
            Comparator.comparingLong(CraftingPlanSummaryEntry::getMissingAmount).reversed();

    private final PlanScreenAccess access;
    private final EditBox search;
    private final int x;
    private final int y;
    private final int buttonX;
    private final int buttonY;

    private boolean missingOnly;
    private List<String> tokens = List.of();
    private int version;

    public PlanUiState(PlanScreenAccess access) {
        this.access = access;

        Screen screen = access.cpuuiplus$screen();
        int guiTop = access.cpuuiplus$guiTop();
        int guiHeight = screen.height - 2 * guiTop;
        this.x = access.cpuuiplus$guiLeft() + 8;
        this.y = Math.min(guiTop + guiHeight + 4, screen.height - HEIGHT - 2);
        this.buttonX = x + SEARCH_WIDTH + GAP;
        this.buttonY = y;

        this.search = new EditBox(Minecraft.getInstance().font, x, y, SEARCH_WIDTH, HEIGHT,
                Component.translatable("cpuuiplus.search.hint"));
        this.search.setMaxLength(64);
        this.search.setFocused(false);
        this.search.setResponder(value -> {
            this.tokens = KeyQuery.parse(value);
            this.version++;
            access.cpuuiplus$resetScroll();
        });
        CpuUiPlus.debug("plan ui created: screen={} gui=({},{}) strip=({},{})",
                screen.getClass().getSimpleName(), access.cpuuiplus$guiLeft(), guiTop, x, y);
    }

    /**
     * @return the entries that should be drawn for the current query and mode
     */
    public List<CraftingPlanSummaryEntry> filter(List<CraftingPlanSummaryEntry> all) {
        List<CraftingPlanSummaryEntry> out = new ArrayList<>(all.size());
        for (CraftingPlanSummaryEntry entry : all) {
            if (missingOnly && entry.getMissingAmount() <= 0) {
                continue;
            }
            if (!KeyQuery.matches(entry.getWhat(), tokens)) {
                continue;
            }
            out.add(entry);
        }
        if (missingOnly && out.size() > 1) {
            out.sort(MISSING_ORDER);
        }
        return out;
    }

    public int version() {
        return version;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (CpuUiConfig.planSearchEnabled()) {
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

        Component label = Component.translatable(missingOnly
                ? "cpuuiplus.plan.missing_only"
                : "cpuuiplus.plan.all");
        int labelWidth = mc.font.width(label);
        graphics.drawString(mc.font, label,
                buttonX + (BUTTON_WIDTH - labelWidth) / 2, buttonY + 5, 0xFFFFFFFF, false);

        Component count = Component.translatable("cpuuiplus.plan.count",
                access.cpuuiplus$missingKinds(),
                access.cpuuiplus$visibleCount(),
                access.cpuuiplus$totalCount());
        graphics.drawString(mc.font, count, buttonX + BUTTON_WIDTH + GAP, y + 5, 0xFFB0B0B0, false);
    }

    @Override
    public boolean handleClick(double mouseX, double mouseY, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        if (CpuUiConfig.planSearchEnabled() && search.isMouseOver(mouseX, mouseY)) {
            search.setFocused(true);
            search.mouseClicked(mouseX, mouseY, button);
            return true;
        }
        if (search.isFocused()) {
            search.setFocused(false);
        }
        if (mouseX >= buttonX && mouseX < buttonX + BUTTON_WIDTH
                && mouseY >= buttonY && mouseY < buttonY + HEIGHT) {
            missingOnly = !missingOnly;
            version++;
            access.cpuuiplus$resetScroll();
            return true;
        }
        return false;
    }

    @Override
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
                search.setValue("");
                tokens = List.of();
                version++;
                access.cpuuiplus$resetScroll();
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

    @Override
    public boolean handleChar(char codePoint, int modifiers) {
        if (!search.isFocused()) {
            return false;
        }
        search.charTyped(codePoint, modifiers);
        return true;
    }
}
