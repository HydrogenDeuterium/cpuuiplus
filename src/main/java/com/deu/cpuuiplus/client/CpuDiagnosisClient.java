package com.deu.cpuuiplus.client;

import appeng.api.stacks.AEKey;
import com.deu.cpuuiplus.CpuUiPlus;
import com.deu.cpuuiplus.CpuUiPlus.CpuUiConfig;
import com.deu.cpuuiplus.diag.Consumer;
import com.deu.cpuuiplus.diag.CpuDiagnosisAccessor;
import com.deu.cpuuiplus.diag.DiagCodec;
import com.deu.cpuuiplus.diag.DiagEntry;
import com.deu.cpuuiplus.diag.DiagPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.AbstractContainerMenu;

import java.util.List;

/**
 * Client-side cache of the diagnosis payload synced by the crafting CPU menu.
 *
 * <p>The payload is a {@code @GuiSync} string on the menu. Decoding it is only
 * done when the string actually changes, never per frame.</p>
 */
public final class CpuDiagnosisClient {

    private static String cachedPayload;
    private static DiagPayload cached = DiagPayload.EMPTY;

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
        return payload().entries().get(key);
    }

    /**
     * @param key a missing input
     * @return the tasks of this job that consume that input, largest first
     */
    public static List<Consumer> consumers(AEKey key) {
        if (key == null || !CpuUiConfig.enabled()) {
            return List.of();
        }
        return payload().usage().getOrDefault(key, List.of());
    }

    private static DiagPayload payload() {
        String payload = payloadString();
        if (payload == null || payload.isEmpty()) {
            cached = DiagPayload.EMPTY;
            cachedPayload = payload;
            return cached;
        }
        if (!payload.equals(cachedPayload)) {
            cachedPayload = payload;
            cached = DiagCodec.decode(payload);
            CpuUiPlus.debug("diagnosis applied: {} rows, {} missing keys with usage (payload {} chars)",
                    cached.entries().size(), cached.usage().size(), payload.length());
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
