package com.deu.cpuuiplus.mixin.client;

import appeng.client.gui.me.crafting.CraftConfirmTableRenderer;
import appeng.menu.me.crafting.CraftingPlanSummaryEntry;
import com.deu.cpuuiplus.client.PlanUsageClient;
import com.deu.cpuuiplus.diag.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * Appends "used by &lt;recipe primary output&gt; x&lt;amount&gt;" lines to the
 * tooltip of missing materials in the crafting plan preview, worst consumer
 * first. The data comes from the server-side {@code CraftConfirmMenuMixin}.
 */
@Mixin(CraftConfirmTableRenderer.class)
public abstract class CraftConfirmTableRendererMixin {

    @Inject(
            method = "getEntryTooltip(Lappeng/menu/me/crafting/CraftingPlanSummaryEntry;)Ljava/util/List;",
            at = @At("RETURN"),
            cancellable = true)
    private void cpuuiplus$appendUsage(CraftingPlanSummaryEntry entry,
                                       CallbackInfoReturnable<List<Component>> cir) {
        if (entry == null || entry.getMissingAmount() <= 0) {
            return;
        }
        List<Consumer> consumers = PlanUsageClient.consumers(entry.getWhat());
        if (consumers.isEmpty()) {
            return;
        }
        List<Component> lines = new ArrayList<>(cir.getReturnValue());
        for (Consumer consumer : consumers) {
            lines.add(Component.translatable("cpuuiplus.diag.used_by",
                    consumer.target().getDisplayName(), consumer.amount())
                    .withStyle(ChatFormatting.GRAY));
        }
        cir.setReturnValue(lines);
    }
}
