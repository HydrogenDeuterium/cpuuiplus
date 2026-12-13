package com.deu.cpuuiplus.mixin;

import appeng.me.cluster.implementations.CraftingCPUCluster;
import appeng.menu.guisync.GuiSync;
import appeng.menu.me.crafting.CraftingCPUMenu;
import com.deu.cpuuiplus.CpuUiPlus;
import com.deu.cpuuiplus.CpuUiPlus.CpuServerConfig;
import com.deu.cpuuiplus.diag.CpuDiagnosisAccessor;
import com.deu.cpuuiplus.diag.DiagCodec;
import com.deu.cpuuiplus.server.CpuDiagnosisService;
import com.deu.cpuuiplus.server.DiagnosisResult;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

import com.deu.cpuuiplus.diag.DiagEntry;

/**
 * Computes the row diagnosis on the server and publishes it through AE2's
 * {@code @GuiSync} string sync, which {@code CraftingCPUMenu} already flushes
 * once per tick when data changed.
 *
 * <p>The injection runs at the head of {@code broadcastChanges} (SRG
 * {@code m_38946_}), before AE2 builds its own status packet, so the field is
 * part of the same tick's sync. Scans are throttled to
 * {@code diagnosisIntervalTicks} because the per-pattern provider lookup is the
 * expensive part.</p>
 */
@Mixin(CraftingCPUMenu.class)
public abstract class CraftingCPUMenuMixin implements CpuDiagnosisAccessor {

    @Shadow(remap = false)
    private CraftingCPUCluster cpu;

    @Unique
    @GuiSync(2)
    public String cpuuiplus$diagnosis = "";

    @Unique
    private long cpuuiplus$lastScanTick = -1L;

    @Unique
    private boolean cpuuiplus$emptyLogged;

    @Unique
    private boolean cpuuiplus$errorLogged;

    @Inject(method = "m_38946_", at = @At("HEAD"), remap = false)
    private void cpuuiplus$updateDiagnosis(CallbackInfo ci) {
        try {
            if (cpu == null || !CpuServerConfig.serverDiagnosis()) {
                return;
            }
            Level level = cpu.getLevel();
            if (level == null || level.isClientSide()) {
                return;
            }
            long now = level.getGameTime();
            // lastScanTick == -1 marks "never scanned": now - (-1) would be fine,
            // but a Long.MIN_VALUE sentinel overflows and skips every scan.
            if (cpuuiplus$lastScanTick >= 0
                    && now - cpuuiplus$lastScanTick < CpuServerConfig.scanIntervalTicks()) {
                return;
            }
            cpuuiplus$lastScanTick = now;

            DiagnosisResult result = CpuDiagnosisService.diagnose(cpu);
            String encoded = DiagCodec.encode(result.entries(), result.usage());
            if (result.entries().isEmpty()) {
                if (!cpuuiplus$emptyLogged) {
                    cpuuiplus$emptyLogged = true;
                    CpuUiPlus.debug("diagnosis empty: no running job or no pattern tasks");
                }
                return;
            }
            if (!encoded.equals(cpuuiplus$diagnosis)) {
                cpuuiplus$diagnosis = encoded;
                CpuUiPlus.debug("diagnosis updated: {} task rows, {} missing keys with usage, payload {} chars",
                        result.entries().size(), result.usage().size(), encoded.length());
            }
        } catch (RuntimeException | LinkageError e) {
            if (!cpuuiplus$errorLogged) {
                cpuuiplus$errorLogged = true;
                CpuUiPlus.LOGGER.error("[cpuuiplus] failed to compute the crafting row " +
                        "diagnosis, rows fall back to the client-side status chip", e);
            }
        }
    }

    @Override
    public String cpuuiplus$diagnosis() {
        return cpuuiplus$diagnosis;
    }
}
