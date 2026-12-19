package com.deu.cpuuiplus.server;

import appeng.api.crafting.IPatternDetails;
import com.deu.cpuuiplus.CpuUiPlus;

import java.util.Collections;
import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Remembers the result of AE2's own {@code pushPattern} calls.
 *
 * <p>The server-side diagnosis must not ask a provider whether it would accept a
 * pattern: AE2 has no read-only query for that, and its dispatch logic keeps
 * changing. Instead the provider mixins report the boolean AE2 already got when
 * it tried to dispatch, and the diagnosis only replays that observed refusal.
 * A success clears the entry. A refusal stays fresh for at least two diagnosis
 * scans (see {@link #freshnessNanos()}); expired entries are ignored and swept
 * on read, so a failure from a previous CPU state cannot stick around forever
 * even when the scan interval is raised.</p>
 *
 * <p>Keys are weak patterns, not providers: the same pattern is the key used by
 * AE2's task map, and recording by pattern keeps the mixin independent of which
 * wrapper object is registered in the crafting service.</p>
 */
public final class CpuPushObserver {

    /** One Minecraft tick. */
    private static final long NANOS_PER_TICK = TimeUnit.MILLISECONDS.toNanos(50L);
    private static final long DEFAULT_SCAN_INTERVAL_TICKS = 5L;
    private static final Map<IPatternDetails, Long> REFUSALS =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static long nextSweepNanos = Long.MIN_VALUE;

    private CpuPushObserver() {
    }

    /**
     * Keep a refusal alive for two full diagnosis scans, using the same COMMON
     * config the server uses to schedule those scans. Fall back to the default
     * interval before the config is loaded.
     */
    private static long freshnessNanos() {
        long ticks = CpuUiPlus.CpuServerConfig.SPEC.isLoaded()
                ? CpuUiPlus.CpuServerConfig.scanIntervalTicks()
                : DEFAULT_SCAN_INTERVAL_TICKS;
        return Math.max(1L, ticks) * 2L * NANOS_PER_TICK;
    }

    /** Sweep all expired entries, throttled to at most once per freshness window. */
    private static void purgeExpired(long now, long maxAge) {
        if (nextSweepNanos != Long.MIN_VALUE && now - nextSweepNanos < 0L) {
            return;
        }
        nextSweepNanos = now + maxAge;
        Iterator<Map.Entry<IPatternDetails, Long>> iterator = REFUSALS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<IPatternDetails, Long> entry = iterator.next();
            if (now - entry.getValue() > maxAge) {
                iterator.remove();
            }
        }
    }

    public static void record(IPatternDetails pattern, boolean accepted) {
        if (pattern == null) {
            return;
        }
        synchronized (REFUSALS) {
            if (accepted) {
                REFUSALS.remove(pattern);
            } else {
                REFUSALS.put(pattern, System.nanoTime());
            }
        }
    }

    public static boolean recentlyRejected(IPatternDetails pattern) {
        if (pattern == null) {
            return false;
        }
        long now = System.nanoTime();
        long maxAge = freshnessNanos();
        synchronized (REFUSALS) {
            purgeExpired(now, maxAge);
            Long when = REFUSALS.get(pattern);
            return when != null && now - when <= maxAge;
        }
    }
}
