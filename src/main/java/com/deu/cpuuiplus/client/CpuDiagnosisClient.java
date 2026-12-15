package com.deu.cpuuiplus.client;

import appeng.api.stacks.AEKey;
import com.deu.cpuuiplus.CpuUiPlus;
import com.deu.cpuuiplus.CpuUiPlus.CpuUiConfig;
import com.deu.cpuuiplus.diag.CpuDiagnosisAccessor;
import com.deu.cpuuiplus.diag.CpuLoad;
import com.deu.cpuuiplus.diag.DiagCodec;
import com.deu.cpuuiplus.diag.DiagEntry;
import com.deu.cpuuiplus.diag.DiagSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * Client-side cache of the diagnosis payload synced by the crafting CPU menu.
 *
 * <p>The payload is a {@code @GuiSync} string on the menu. Decoding it is only
 * done when the string actually changes, never per frame.</p>
 */
public final class CpuDiagnosisClient {

    private static String cachedPayload;
    private static DiagSnapshot cached = DiagSnapshot.EMPTY;

    private CpuDiagnosisClient() {
    }

    /**
     * @param key the item shown in the row
     * @return the diagnosis for this output, or {@code null} when there is none
     * (no job, server without the mod, or server diagnosis disabled)
     */
    public static DiagEntry get(AEKey key) {
        if (key == null || !CpuUiConfig.enabled()) {
            return null;
        }
        return payload().get(key);
    }

    /**
     * @return CPU-level dispatch budget from the same snapshot as the row
     * diagnosis; {@link CpuLoad#NONE} when no snapshot is available
     */
    public static CpuLoad load() {
        if (!CpuUiConfig.enabled()) {
            return CpuLoad.NONE;
        }
        return payload().load();
    }

    private static DiagSnapshot payload() {
        String payload = payloadString();
        if (payload == null || payload.isEmpty()) {
            cached = DiagSnapshot.EMPTY;
            cachedPayload = payload;
            return cached;
        }
        if (!payload.equals(cachedPayload)) {
            cachedPayload = payload;
            cached = DiagCodec.decode(payload);
            CpuUiPlus.debug("diagnosis applied: {} rows, load {}/{}, ready {} (payload {} chars)",
                    cached.entries().size(), cached.load().used(), cached.load().budget(),
                    cached.load().ready(), payload.length());
        }
        return cached;
    }

    private static String payloadString() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return null;
        }
        AbstractContainerMenu menu = minecraft.player.containerMenu;
        if (menu instanceof CpuDiagnosisAccessor accessor) {
            return accessor.cpuuiplus$diagnosis();
        }
        return null;
    }
}
