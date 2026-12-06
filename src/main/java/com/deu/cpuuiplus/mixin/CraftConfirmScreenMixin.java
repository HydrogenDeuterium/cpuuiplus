package com.deu.cpuuiplus.mixin;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.me.crafting.CraftConfirmScreen;
import appeng.client.gui.widgets.Scrollbar;
import appeng.menu.me.crafting.CraftConfirmMenu;
import appeng.menu.me.crafting.CraftingPlanSummary;
import appeng.menu.me.crafting.CraftingPlanSummaryEntry;
import com.deu.cpuuiplus.CpuUiPlus.CpuUiConfig;
import com.deu.cpuuiplus.client.PlanScreenAccess;
import com.deu.cpuuiplus.client.PlanUiState;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/**
 * Replaces the plan summary handed to the table with a filtered view, without
 * touching the menu's real plan (the server must still see the full one when
 * the player starts the job).
 */
@Mixin(CraftConfirmScreen.class)
public abstract class CraftConfirmScreenMixin implements PlanScreenAccess {

    @Shadow(remap = false)
    private Scrollbar scrollbar;

    @Unique
    private PlanUiState cpuuiplus$ui;

    @Unique
    private CraftingPlanSummary cpuuiplus$source;
    @Unique
    private CraftingPlanSummary cpuuiplus$filteredSummary;
    @Unique
    private int cpuuiplus$filterVersion = -1;
    @Unique
    private int cpuuiplus$visible;
    @Unique
    private int cpuuiplus$total;
    @Unique
    private int cpuuiplus$missingKinds;

    @Redirect(method = "drawFG", remap = false, at = @At(value = "INVOKE",
            target = "Lappeng/menu/me/crafting/CraftConfirmMenu;getPlan()" +
                    "Lappeng/menu/me/crafting/CraftingPlanSummary;"))
    private CraftingPlanSummary cpuuiplus$drawPlan(CraftConfirmMenu menu) {
        return cpuuiplus$filter(menu.getPlan());
    }

    @Redirect(method = "updateBeforeRender", remap = false, at = @At(value = "INVOKE",
            target = "Lappeng/menu/me/crafting/CraftConfirmMenu;getPlan()" +
                    "Lappeng/menu/me/crafting/CraftingPlanSummary;"))
    private CraftingPlanSummary cpuuiplus$beforeRenderPlan(CraftConfirmMenu menu) {
        return cpuuiplus$filter(menu.getPlan());
    }

    @Unique
    private CraftingPlanSummary cpuuiplus$filter(CraftingPlanSummary plan) {
        PlanUiState ui = cpuuiplus$ui;
        if (plan == null || ui == null) {
            return plan;
        }
        List<CraftingPlanSummaryEntry> all = plan.getEntries();
        if (!CpuUiConfig.planSearchEnabled()) {
            cpuuiplus$total = all.size();
            cpuuiplus$visible = cpuuiplus$total;
            cpuuiplus$missingKinds = cpuuiplus$countMissing(all);
            return plan;
        }

        int version = ui.version();
        if (plan == cpuuiplus$source && version == cpuuiplus$filterVersion) {
            return cpuuiplus$filteredSummary;
        }

        List<CraftingPlanSummaryEntry> filtered = ui.filter(all);
        cpuuiplus$source = plan;
        if (version != cpuuiplus$filterVersion) {
            cpuuiplus$filterVersion = version;
            cpuuiplus$resetScroll();
        }
        cpuuiplus$filteredSummary = new CraftingPlanSummary(plan.getUsedBytes(),
                plan.isSimulation(), filtered);
        cpuuiplus$visible = filtered.size();
        cpuuiplus$total = all.size();
        cpuuiplus$missingKinds = cpuuiplus$countMissing(all);
        return cpuuiplus$filteredSummary;
    }

    @Unique
    private static int cpuuiplus$countMissing(List<CraftingPlanSummaryEntry> entries) {
        int count = 0;
        for (CraftingPlanSummaryEntry entry : entries) {
            if (entry.getMissingAmount() > 0) {
                count++;
            }
        }
        return count;
    }

    @Override
    public PlanUiState cpuuiplus$ui() {
        return cpuuiplus$ui;
    }

    @Override
    public void cpuuiplus$setUi(PlanUiState ui) {
        this.cpuuiplus$ui = ui;
        this.cpuuiplus$source = null;
        this.cpuuiplus$filteredSummary = null;
        this.cpuuiplus$filterVersion = -1;
    }

    @Override
    public Screen cpuuiplus$screen() {
        return (Screen) (Object) this;
    }

    @Override
    public int cpuuiplus$guiLeft() {
        return ((AEBaseScreen<?>) (Object) this).getGuiLeft();
    }

    @Override
    public int cpuuiplus$guiTop() {
        return ((AEBaseScreen<?>) (Object) this).getGuiTop();
    }

    @Override
    public void cpuuiplus$resetScroll() {
        scrollbar.setCurrentScroll(0);
    }

    @Override
    public int cpuuiplus$visibleCount() {
        return cpuuiplus$visible;
    }

    @Override
    public int cpuuiplus$totalCount() {
        return cpuuiplus$total;
    }

    @Override
    public int cpuuiplus$missingKinds() {
        return cpuuiplus$missingKinds;
    }
}
