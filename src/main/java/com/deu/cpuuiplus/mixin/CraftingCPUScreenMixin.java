package com.deu.cpuuiplus.mixin;

import appeng.client.gui.me.crafting.CraftingCPUScreen;
import appeng.menu.me.crafting.CraftingStatus;
import com.deu.cpuuiplus.CpuUiPlus;
import com.deu.cpuuiplus.CpuUiPlus.CpuUiConfig;
import com.deu.cpuuiplus.client.CpuTableModel;
import com.deu.cpuuiplus.client.CpuUiScreenAccess;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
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
            CpuUiPlus.debug("postUpdate: full={} entries={} view={} mode={}",
                    incoming.isFullStatus(), model.totalCount(), model.visibleCount(), model.mode());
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
}
