package com.deu.cpuuiplus.mixin;

import appeng.menu.me.crafting.CraftingStatusEntry;
import com.deu.cpuuiplus.CpuUiPlus.CpuUiConfig;
import com.deu.cpuuiplus.client.CpuRowStatus;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * Adds a short status chip to every crafting status row and a matching line
 * to its tooltip.
 */
@Mixin(targets = "appeng.client.gui.me.crafting.CraftingStatusTableRenderer")
public abstract class CraftingStatusTableRendererMixin {

    @Inject(
            method = "getEntryDescription(Lappeng/menu/me/crafting/CraftingStatusEntry;)Ljava/util/List;",
            at = @At("RETURN"),
            remap = false
    )
    private void cpuuiplus$appendChip(CraftingStatusEntry entry,
                                      CallbackInfoReturnable<List<Component>> cir) {
        if (!CpuUiConfig.enabled() || !CpuUiConfig.showStatusChips()) {
            return;
        }
        CpuRowStatus status = CpuRowStatus.of(entry);
        if (status == CpuRowStatus.NONE) {
            return;
        }
        List<Component> current = cir.getReturnValue();
        List<Component> updated = current == null ? new ArrayList<>() : new ArrayList<>(current);
        updated.add(status.chip());
        cir.setReturnValue(updated);
    }

    @Inject(
            method = "getEntryTooltip(Lappeng/menu/me/crafting/CraftingStatusEntry;)Ljava/util/List;",
            at = @At("RETURN"),
            remap = false
    )
    private void cpuuiplus$appendTooltipLine(CraftingStatusEntry entry,
                                             CallbackInfoReturnable<List<Component>> cir) {
        if (!CpuUiConfig.enabled() || !CpuUiConfig.showStatusChips()) {
            return;
        }
        CpuRowStatus status = CpuRowStatus.of(entry);
        if (status == CpuRowStatus.NONE) {
            return;
        }
        List<Component> current = cir.getReturnValue();
        List<Component> updated = current == null ? new ArrayList<>() : new ArrayList<>(current);
        updated.add(status.tooltipLine());
        cir.setReturnValue(updated);
    }
}
