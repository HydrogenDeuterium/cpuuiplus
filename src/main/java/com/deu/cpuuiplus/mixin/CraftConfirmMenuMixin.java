package com.deu.cpuuiplus.mixin;

import appeng.api.networking.crafting.ICraftingPlan;
import appeng.menu.guisync.GuiSync;
import appeng.menu.me.crafting.CraftConfirmMenu;
import com.deu.cpuuiplus.CpuUiPlus;
import com.deu.cpuuiplus.diag.DiagCodec;
import com.deu.cpuuiplus.diag.PlanUsageAccessor;
import com.deu.cpuuiplus.server.PlanUsageService;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Publishes, for the plan preview screen, which recipes consume each missing
 * material.
 *
 * <p>{@code CraftConfirmMenu} computes the full {@link ICraftingPlan} on the
 * server, then only syncs an aggregated {@code CraftingPlanSummary} to the
 * client. The per-recipe association is only available on the server, so it is
 * computed here (once per plan) and synced as one string through AE2's
 * {@code @GuiSync} mechanism, exactly like the CPU row diagnosis.</p>
 */
@Mixin(CraftConfirmMenu.class)
public abstract class CraftConfirmMenuMixin implements PlanUsageAccessor {

    @Shadow(remap = false)
    private ICraftingPlan result;

    @Unique
    @GuiSync(20)
    public String cpuuiplus$planUsage = "";

    @Unique
    private ICraftingPlan cpuuiplus$lastResult;

    @Unique
    private boolean cpuuiplus$errorLogged;

    @Inject(method = "m_38946_", at = @At("RETURN"), remap = false)
    private void cpuuiplus$updatePlanUsage(CallbackInfo ci) {
        try {
            if (result == null || result == cpuuiplus$lastResult) {
                return;
            }
            cpuuiplus$lastResult = result;
            String encoded = DiagCodec.encodeUsageOnly(PlanUsageService.build(result));
            if (!encoded.equals(cpuuiplus$planUsage)) {
                cpuuiplus$planUsage = encoded;
                CpuUiPlus.debug("plan usage updated: {} chars", encoded.length());
            }
        } catch (RuntimeException | LinkageError e) {
            if (!cpuuiplus$errorLogged) {
                cpuuiplus$errorLogged = true;
                CpuUiPlus.LOGGER.error("[cpuuiplus] failed to compute the plan's missing-material " +
                        "usage, the preview tooltip will not show it", e);
            }
        }
    }

    @Override
    public String cpuuiplus$planUsage() {
        return cpuuiplus$planUsage;
    }
}
