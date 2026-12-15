package com.deu.cpuuiplus.mixin;

import appeng.client.gui.me.crafting.CraftingCPUScreen;
import appeng.client.gui.AEBaseScreen;
import appeng.menu.me.crafting.CraftingStatus;
import com.deu.cpuuiplus.CpuUiPlus;
import com.deu.cpuuiplus.CpuUiPlus.CpuUiConfig;
import com.deu.cpuuiplus.client.CpuDiagnosisClient;
import com.deu.cpuuiplus.client.CpuTableModel;
import com.deu.cpuuiplus.client.CpuUiScreenAccess;
import com.deu.cpuuiplus.diag.CpuLoad;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps the full status that AE2 merged internally, and replaces the status
 * the screen renders with the filtered/sorted view maintained by the model.
 * The next server update is merged against the full status again.
 *
 * <p>Any failure while transforming is logged once and the original AE2
 * status is restored, so a broken enhancement cannot take the game down.</p>
 */
@Mixin(CraftingCPUScreen.class)
public abstract class CraftingCPUScreenMixin implements CpuUiScreenAccess {

    @Shadow(remap = false)
    private CraftingStatus status;

    @Unique
    private CpuTableModel cpuuiplus$model;

    @Unique
    private CraftingStatus cpuuiplus$fullStatus;

    @Unique
    private boolean cpuuiplus$errorLogged;

    @Unique
    private int cpuuiplus$parallelHintStart = -1;

    @Unique
    private int cpuuiplus$parallelHintEnd = -1;

    @Inject(method = "postUpdate", at = @At("HEAD"), remap = false)
    private void cpuuiplus$restoreFullStatus(CraftingStatus incoming, CallbackInfo ci) {
        if (cpuuiplus$fullStatus != null) {
            this.status = cpuuiplus$fullStatus;
        }
    }

    @Inject(method = "postUpdate", at = @At("TAIL"), remap = false)
    private void cpuuiplus$applyView(CraftingStatus incoming, CallbackInfo ci) {
        if (!CpuUiConfig.enabled() || this.status == null) {
            return;
        }
        try {
            this.cpuuiplus$fullStatus = this.status;
            CpuTableModel model = cpuuiplus$model();
            model.accept(this.status);
            if (model.needsTransform()) {
                this.status = model.applied();
            }
        } catch (RuntimeException | LinkageError e) {
            if (cpuuiplus$fullStatus != null) {
                this.status = cpuuiplus$fullStatus;
            }
            if (!cpuuiplus$errorLogged) {
                cpuuiplus$errorLogged = true;
                CpuUiPlus.LOGGER.error("[cpuuiplus] failed to build filtered view, " +
                        "falling back to AE2's own status for this session", e);
            }
        }
    }

    @Override
    public CpuTableModel cpuuiplus$model() {
        if (cpuuiplus$model == null) {
            cpuuiplus$model = new CpuTableModel(CpuUiConfig.defaultSortMode());
        }
        return cpuuiplus$model;
    }

    @Override
    public Screen cpuuiplus$screen() {
        return (Screen) (Object) this;
    }

    @Override
    public int cpuuiplus$guiLeft() {
        return ((appeng.client.gui.AEBaseScreen<?>) (Object) this).getGuiLeft();
    }

    @Override
    public int cpuuiplus$guiTop() {
        return ((appeng.client.gui.AEBaseScreen<?>) (Object) this).getGuiTop();
    }

    @Override
    public void cpuuiplus$applyStatus(CraftingStatus status) {
        this.status = status;
    }

    /**
     * Append the CPU-level parallel hint to AE2's title while it is rendered.
     * Only the title text is touched; ETA and AE2's own "Can't store items"
     * warning stay exactly as AE2 produced them.
     */
    @Redirect(
            method = "updateBeforeRender",
            at = @At(
                    value = "INVOKE",
                    target = "Lappeng/client/gui/me/crafting/CraftingCPUScreen;"
                            + "setTextContent(Ljava/lang/String;Lnet/minecraft/network/chat/Component;)V"
            ),
            remap = false
    )
    private void cpuuiplus$appendParallelHint(CraftingCPUScreen<?> screen, String id, Component text) {
        this.cpuuiplus$parallelHintStart = -1;
        this.cpuuiplus$parallelHintEnd = -1;
        if ("dialog_title".equals(id) && CpuUiConfig.enabled() && CpuUiConfig.showStatusChips()) {
            CpuLoad load = CpuDiagnosisClient.load();
            if (load.saturated()) {
                Component suffix = Component.literal(" \u00b7 ")
                        .withStyle(ChatFormatting.DARK_GRAY)
                        .append(Component.translatable("cpuuiplus.parallel.saturated")
                                .withStyle(ChatFormatting.GRAY));
                text = text.copy().append(suffix);
                Minecraft minecraft = Minecraft.getInstance();
                int fullWidth = minecraft.font.width(text);
                int suffixWidth = minecraft.font.width(suffix);
                // AE2's crafting_cpu.json places dialog_title at (8, 7). Store the
                // suffix range so the tooltip only appears when hovering the hint.
                this.cpuuiplus$parallelHintStart = 8 + fullWidth - suffixWidth;
                this.cpuuiplus$parallelHintEnd = 8 + fullWidth;
            }
        }
        ((AEBaseScreenAccessor) (Object) this).cpuuiplus$setTextContent(id, text);
    }

    @Inject(method = "m_88315_", at = @At("RETURN"), remap = false)
    private void cpuuiplus$renderParallelTooltip(GuiGraphics graphics, int mouseX, int mouseY,
                                                 float partialTick, CallbackInfo ci) {
        if (!CpuUiConfig.enabled() || !CpuUiConfig.showStatusChips()
                || this.cpuuiplus$parallelHintStart < 0) {
            return;
        }
        CpuLoad load = CpuDiagnosisClient.load();
        if (!load.saturated()) {
            return;
        }
        AEBaseScreen<?> base = (AEBaseScreen<?>) (Object) this;
        int x0 = base.getGuiLeft() + this.cpuuiplus$parallelHintStart;
        int x1 = base.getGuiLeft() + this.cpuuiplus$parallelHintEnd;
        int y0 = base.getGuiTop() + 7;
        int y1 = y0 + Minecraft.getInstance().font.lineHeight;
        if (mouseX < x0 || mouseX > x1 || mouseY < y0 || mouseY > y1) {
            return;
        }
        Component tooltip = Component.translatable("cpuuiplus.parallel.tooltip",
                Integer.toString(load.ready())).withStyle(ChatFormatting.GRAY);
        graphics.renderTooltip(Minecraft.getInstance().font, tooltip, mouseX, mouseY);
    }
}
