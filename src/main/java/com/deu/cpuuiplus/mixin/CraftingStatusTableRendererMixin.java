package com.deu.cpuuiplus.mixin;

import appeng.menu.me.crafting.CraftingStatusEntry;
import com.deu.cpuuiplus.CpuUiPlus;
import com.deu.cpuuiplus.CpuUiPlus.CpuUiConfig;
import com.deu.cpuuiplus.client.CpuDiagnosisClient;
import com.deu.cpuuiplus.diag.DiagCode;
import com.deu.cpuuiplus.diag.DiagEntry;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * Adds a short blocker chip to crafted status rows that are currently stuck,
 * and a matching explanation to their tooltip.
 *
 * <p>Only rows that are still purely planned ({@code active == 0},
 * {@code pending > 0}) and have an actionable blocker get a chip. Normal states
 * (executing, ready, waiting for an upstream task or for transit) carry no
 * information the AE2 screen does not already show, so they stay untouched.
 * Without a server snapshot there is no chip at all.</p>
 *
 * <p>Both injections are {@code cancellable = true}: the callback replaces the
 * returned list via {@link CallbackInfoReturnable#setReturnValue}, which the
 * Mixin runtime only allows for cancellable callbacks. Any failure is logged
 * once and swallowed so a UI decoration can never crash the game.</p>
 */
@Mixin(targets = "appeng.client.gui.me.crafting.CraftingStatusTableRenderer")
public abstract class CraftingStatusTableRendererMixin {

    @Unique
    private boolean cpuuiplus$errorLogged;

    @Inject(
            method = "getEntryDescription(Lappeng/menu/me/crafting/CraftingStatusEntry;)Ljava/util/List;",
            at = @At("RETURN"),
            cancellable = true,
            remap = false
    )
    private void cpuuiplus$appendChip(CraftingStatusEntry entry,
                                      CallbackInfoReturnable<List<Component>> cir) {
        if (!CpuUiConfig.enabled() || !CpuUiConfig.showStatusChips()) {
            return;
        }
        try {
            Component chip = cpuuiplus$chip(entry);
            if (chip == null) {
                return;
            }
            List<Component> current = cir.getReturnValue();
            List<Component> updated = current == null ? new ArrayList<>() : new ArrayList<>(current);
            updated.add(chip);
            cir.setReturnValue(updated);
        } catch (RuntimeException | LinkageError e) {
            cpuuiplus$logOnce("getEntryDescription", e);
        }
    }

    @Inject(
            method = "getEntryTooltip(Lappeng/menu/me/crafting/CraftingStatusEntry;)Ljava/util/List;",
            at = @At("RETURN"),
            cancellable = true,
            remap = false
    )
    private void cpuuiplus$appendTooltipLine(CraftingStatusEntry entry,
                                             CallbackInfoReturnable<List<Component>> cir) {
        if (!CpuUiConfig.enabled() || !CpuUiConfig.showStatusChips()) {
            return;
        }
        try {
            List<Component> lines = cpuuiplus$tooltip(entry);
            if (lines.isEmpty()) {
                return;
            }
            List<Component> current = cir.getReturnValue();
            List<Component> updated = current == null ? new ArrayList<>() : new ArrayList<>(current);
            updated.addAll(lines);
            cir.setReturnValue(updated);
        } catch (RuntimeException | LinkageError e) {
            cpuuiplus$logOnce("getEntryTooltip", e);
        }
    }

    @Unique
    private static Component cpuuiplus$chip(CraftingStatusEntry entry) {
        if (!cpuuiplus$plannedOnly(entry)) {
            return null;
        }
        DiagEntry diagnosis = CpuDiagnosisClient.get(entry.getWhat());
        if (diagnosis == null || !diagnosis.code().isRowBlocker()) {
            return null;
        }
        return diagnosis.chip();
    }

    @Unique
    private static boolean cpuuiplus$plannedOnly(CraftingStatusEntry entry) {
        return entry.getActiveAmount() <= 0L && entry.getPendingAmount() > 0L;
    }


    @Unique
    private static List<Component> cpuuiplus$tooltip(CraftingStatusEntry entry) {
        if (!cpuuiplus$plannedOnly(entry)) {
            return List.of();
        }
        DiagEntry diagnosis = CpuDiagnosisClient.get(entry.getWhat());
        if (diagnosis == null || !diagnosis.code().isRowBlocker()) {
            return List.of();
        }
        List<Component> lines = new ArrayList<>(5);
        lines.add(diagnosis.tooltipLine());
        if (diagnosis.code() == DiagCode.MISSING) {
            lines.addAll(diagnosis.missingLines(4));
        } else {
            lines.add(diagnosis.hintLine());
        }
        return lines;
    }

    private void cpuuiplus$logOnce(String where, Throwable e) {
        if (!cpuuiplus$errorLogged) {
            cpuuiplus$errorLogged = true;
            CpuUiPlus.LOGGER.error("[cpuuiplus] failed to append status chip in {}, " +
                    "row decoration disabled for this screen", where, e);
        }
    }
}
