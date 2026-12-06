package com.deu.cpuuiplus.mixin;

import appeng.menu.me.crafting.CraftingStatusEntry;
import com.deu.cpuuiplus.CpuUiPlus;
import com.deu.cpuuiplus.CpuUiPlus.CpuUiConfig;
import com.deu.cpuuiplus.client.CpuRowStatus;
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
            CpuRowStatus status = CpuRowStatus.of(entry);
            if (status == CpuRowStatus.NONE) {
                return;
            }
            List<Component> current = cir.getReturnValue();
            List<Component> updated = current == null ? new ArrayList<>() : new ArrayList<>(current);
            updated.add(status.chip());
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
            CpuRowStatus status = CpuRowStatus.of(entry);
            if (status == CpuRowStatus.NONE) {
                return;
            }
            List<Component> current = cir.getReturnValue();
            List<Component> updated = current == null ? new ArrayList<>() : new ArrayList<>(current);
            updated.add(status.tooltipLine());
            cir.setReturnValue(updated);
        } catch (RuntimeException | LinkageError e) {
            cpuuiplus$logOnce("getEntryTooltip", e);
        }
    }

    private void cpuuiplus$logOnce(String where, Throwable e) {
        if (!cpuuiplus$errorLogged) {
            cpuuiplus$errorLogged = true;
            CpuUiPlus.LOGGER.error("[cpuuiplus] failed to append status chip in {}, " +
                    "row decoration disabled for this screen", where, e);
        }
    }
}
