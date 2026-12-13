package com.deu.cpuuiplus.mixin;

import appeng.menu.me.crafting.CraftingStatusEntry;
import com.deu.cpuuiplus.CpuUiPlus;
import com.deu.cpuuiplus.CpuUiPlus.CpuUiConfig;
import com.deu.cpuuiplus.client.CpuDiagnosisClient;
import com.deu.cpuuiplus.client.CpuRowStatus;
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
 * Adds a short status chip to every crafting status row and a matching line
 * to its tooltip.
 *
 * <p>When the server provided a diagnosis for the row (why the task cannot be
 * dispatched), that reason replaces the coarse client-side status chip; missing
 * inputs are listed in the tooltip.</p>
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
        DiagEntry diagnosis = CpuDiagnosisClient.get(entry.getWhat());
        if (diagnosis != null) {
            // Only rows that are still purely planned get the "have / need" hint;
            // executing or available rows are already clear from AE2's own lines.
            if (cpuuiplus$plannedOnly(entry)) {
                return diagnosis.pendingChip();
            }
            return diagnosis.chip();
        }
        CpuRowStatus status = CpuRowStatus.of(entry);
        return status == CpuRowStatus.NONE ? null : status.chip();
    }

    @Unique
    private static boolean cpuuiplus$plannedOnly(CraftingStatusEntry entry) {
        return entry.getActiveAmount() <= 0L && entry.getPendingAmount() > 0L;
    }

    /**
     * Tooltip lines naming the tasks that need the worst missing input, so a row
     * stuck for e.g. a shared alloy tells the player which recipe consumes it.
     */
    @Unique
    private static List<Component> cpuuiplus$usageLines(DiagEntry.Missing worst) {
        List<com.deu.cpuuiplus.diag.Consumer> consumers = CpuDiagnosisClient.consumers(worst.key());
        if (consumers.isEmpty()) {
            return List.of();
        }
        List<Component> lines = new ArrayList<>(consumers.size());
        for (com.deu.cpuuiplus.diag.Consumer consumer : consumers) {
            lines.add(Component.translatable("cpuuiplus.diag.used_by",
                    consumer.target().getDisplayName(),
                    Component.literal(String.valueOf(consumer.amount())))
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
        }
        return lines;
    }

    @Unique
    private static List<Component> cpuuiplus$tooltip(CraftingStatusEntry entry) {
        DiagEntry diagnosis = CpuDiagnosisClient.get(entry.getWhat());
        if (diagnosis != null) {
            // Planned rows show the requirement list: have/need per input, missing
            // first (worst coverage first), covered inputs in green.
            if (cpuuiplus$plannedOnly(entry) && diagnosis.worstMissing() != null) {
                List<Component> lines = new ArrayList<>(diagnosis.requirementLines(4));
                lines.addAll(cpuuiplus$usageLines(diagnosis.worstMissing()));
                return lines;
            }
            List<Component> lines = new ArrayList<>(1 + diagnosis.missing().size());
            lines.add(diagnosis.tooltipLine());
            for (DiagEntry.Missing requirement : diagnosis.missing()) {
                if (requirement.isMissing()) {
                    lines.add(diagnosis.missingLine(requirement));
                }
            }
            return lines;
        }
        CpuRowStatus status = CpuRowStatus.of(entry);
        return status == CpuRowStatus.NONE ? List.of() : List.of(status.tooltipLine());
    }

    private void cpuuiplus$logOnce(String where, Throwable e) {
        if (!cpuuiplus$errorLogged) {
            cpuuiplus$errorLogged = true;
            CpuUiPlus.LOGGER.error("[cpuuiplus] failed to append status chip in {}, " +
                    "row decoration disabled for this screen", where, e);
        }
    }
}
