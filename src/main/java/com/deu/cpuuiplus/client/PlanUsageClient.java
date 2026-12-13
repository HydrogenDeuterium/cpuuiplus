package com.deu.cpuuiplus.client;

import appeng.api.stacks.AEKey;
import com.deu.cpuuiplus.diag.Consumer;
import com.deu.cpuuiplus.diag.DiagCodec;
import com.deu.cpuuiplus.diag.PlanUsageAccessor;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.Map;

/** Client-side cache for the plan preview's missing-material usage payload. */
public final class PlanUsageClient {

    private PlanUsageClient() {
    }

    private static String cachedRaw = "";
    private static Map<AEKey, List<Consumer>> cached = Map.of();

    /** @return the recipes consuming {@code key}, largest requirement first; empty if unknown */
    public static List<Consumer> consumers(AEKey key) {
        if (key == null) {
            return List.of();
        }
        refresh();
        return cached.getOrDefault(key, List.of());
    }

    /**
     * @return the whole decoded payload of the current plan preview; empty when
     * the preview is not open or the server did not send one
     */
    public static Map<AEKey, List<Consumer>> snapshot() {
        refresh();
        return cached;
    }

    private static void refresh() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.player == null
                || !(minecraft.player.containerMenu instanceof PlanUsageAccessor accessor)) {
            cachedRaw = "";
            cached = Map.of();
            return;
        }
        String raw = accessor.cpuuiplus$planUsage();
        if (!raw.equals(cachedRaw)) {
            cachedRaw = raw;
            cached = raw.isEmpty() ? Map.of() : DiagCodec.decodeUsageOnly(raw);
        }
    }
}
