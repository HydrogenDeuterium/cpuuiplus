package com.deu.cpuuiplus.client;

import appeng.api.stacks.AEKey;
import appeng.menu.me.crafting.CraftingPlanSummaryEntry;
import com.deu.cpuuiplus.CpuUiPlus;
import com.deu.cpuuiplus.CpuUiPlus.CpuUiConfig;
import com.deu.cpuuiplus.diag.Consumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Search box and "missing only" toggle for the crafting plan preview
 * ({@code CraftConfirmScreen}). The plan entries themselves are filtered by the
 * screen mixin; this class only owns the input state and the strip rendering.
 */
public final class PlanUiState implements OverlayUi {

    private static final int HEIGHT = 18;
    private static final int SEARCH_WIDTH = 92;
    private static final int BUTTON_WIDTH = 58;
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
    private final int sortX;

    private boolean missingOnly;
    private boolean layerSort;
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
        this.sortX = buttonX + BUTTON_WIDTH + GAP;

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
        if (layerSort && out.size() > 1) {
            Map<AEKey, Integer> layers = computeLayers(PlanUsageClient.snapshot(), out);
            out.sort(Comparator
                    .comparingInt((CraftingPlanSummaryEntry entry) -> layers.getOrDefault(entry.getWhat(), 0))
                    .thenComparing(MISSING_ORDER));
        }
        return out;
    }

    /**
     * Dependency layer of every plan row: 0 when nothing consumes the material,
     * otherwise 1 + the largest layer of a consumer. Unknown keys are 0.
     */
    private static Map<AEKey, Integer> computeLayers(Map<AEKey, List<Consumer>> usage,
                                                     List<CraftingPlanSummaryEntry> entries) {
        Map<AEKey, Integer> memo = new HashMap<>();
        Set<AEKey> visiting = new HashSet<>();
        for (CraftingPlanSummaryEntry entry : entries) {
            layerOf(entry.getWhat(), usage, memo, visiting, 0);
        }
        return memo;
    }

    private static int layerOf(AEKey key, Map<AEKey, List<Consumer>> usage,
                               Map<AEKey, Integer> memo, Set<AEKey> visiting, int depth) {
        Integer cached = memo.get(key);
        if (cached != null) {
            return cached;
        }
        if (depth > 64 || !visiting.add(key)) {
            return 0;
        }
        int layer = 0;
        List<Consumer> consumers = usage.get(key);
        if (consumers != null) {
            for (Consumer consumer : consumers) {
                layer = Math.max(layer, 1 + layerOf(consumer.target(), usage, memo, visiting, depth + 1));
            }
        }
        visiting.remove(key);
        memo.put(key, layer);
        return layer;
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

        Component label = missingOnly
                ? Component.translatable("cpuuiplus.plan.missing_only_count", access.cpuuiplus$missingKinds())
                : Component.translatable("cpuuiplus.plan.all");
        int labelWidth = mc.font.width(label);
        graphics.drawString(mc.font, label,
                buttonX + (BUTTON_WIDTH - labelWidth) / 2, buttonY + 5, 0xFFFFFFFF, false);

        boolean sortHovered = mouseX >= sortX && mouseX < sortX + BUTTON_WIDTH
                && mouseY >= buttonY && mouseY < buttonY + HEIGHT;
        int sortBorder = sortHovered ? 0xFFFFFFFF : 0xFF9A9A9A;
        graphics.fill(sortX, buttonY, sortX + BUTTON_WIDTH, buttonY + HEIGHT, 0x66000000);
        graphics.fill(sortX, buttonY, sortX + BUTTON_WIDTH, buttonY + 1, sortBorder);
        graphics.fill(sortX, buttonY + HEIGHT - 1, sortX + BUTTON_WIDTH, buttonY + HEIGHT, sortBorder);
        graphics.fill(sortX, buttonY, sortX + 1, buttonY + HEIGHT, sortBorder);
        graphics.fill(sortX + BUTTON_WIDTH - 1, buttonY, sortX + BUTTON_WIDTH, buttonY + HEIGHT, sortBorder);
        Component sortLabel = Component.translatable("cpuuiplus.plan.sort.label",
                Component.translatable(layerSort
                        ? "cpuuiplus.plan.sort.layer"
                        : "cpuuiplus.plan.sort.default"));
        int sortLabelWidth = mc.font.width(sortLabel);
        graphics.drawString(mc.font, sortLabel,
                sortX + (BUTTON_WIDTH - sortLabelWidth) / 2, buttonY + 5, 0xFFFFFFFF, false);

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
        if (mouseX >= sortX && mouseX < sortX + BUTTON_WIDTH
                && mouseY >= buttonY && mouseY < buttonY + HEIGHT) {
            layerSort = !layerSort;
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
