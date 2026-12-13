package com.deu.cpuuiplus.client;

import appeng.api.stacks.AEKey;
import com.deu.cpuuiplus.CpuUiPlus;
import com.deu.cpuuiplus.CpuUiPlus.CpuUiConfig;
import com.deu.cpuuiplus.diag.CpuDiagnosisAccessor;
import com.deu.cpuuiplus.diag.DiagCodec;
import com.deu.cpuuiplus.diag.DiagEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.AbstractContainerMenu;

import java.util.Map;

/**
 * Client-side cache of the diagnosis payload synced by the crafting CPU menu.
 *
 * <p>The payload is a {@code @GuiSync} string on the menu. Decoding it is only
 * done when the string actually changes, never per frame.</p>
 */
public final class CpuDiagnosisClient {

    private static String cachedPayload;
    private static Map<AEKey, DiagEntry> cached = Map.of();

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

    private static Map<AEKey, DiagEntry> payload() {
        String payload = payloadString();
        if (payload == null || payload.isEmpty()) {
            cached = Map.of();
            cachedPayload = payload;
            return cached;
        }
        if (!payload.equals(cachedPayload)) {
            cachedPayload = payload;
            cached = DiagCodec.decode(payload);
            CpuUiPlus.debug("diagnosis applied: {} rows (payload {} chars)",
                    cached.size(), payload.length());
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
