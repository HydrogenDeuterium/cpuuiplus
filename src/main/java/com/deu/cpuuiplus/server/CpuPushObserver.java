package com.deu.cpuuiplus.server;

import appeng.api.crafting.IPatternDetails;

import java.util.Collections;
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
 * A success clears the entry, and an entry older than
 * {@link #FRESH_NANOS} is ignored so a failed attempt from a previous CPU state
 * cannot stick around forever.</p>
 *
 * <p>Keys are weak patterns, not providers: the same pattern is the key used by
 * AE2's task map, and recording by pattern keeps the mixin independent of which
 * wrapper object is registered in the crafting service.</p>
 */
public final class CpuPushObserver {

    private static final long FRESH_NANOS = TimeUnit.SECONDS.toNanos(1L);
    private static final Map<IPatternDetails, Long> REFUSALS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private CpuPushObserver() {
    }

    public static void record(IPatternDetails pattern, boolean accepted) {
        if (pattern == null) {
            return;
        }
        if (accepted) {
            REFUSALS.remove(pattern);
        } else {
            REFUSALS.put(pattern, System.nanoTime());
        }
    }

    public static boolean recentlyRejected(IPatternDetails pattern) {
        if (pattern == null) {
            return false;
        }
        Long when = REFUSALS.get(pattern);
        return when != null && System.nanoTime() - when <= FRESH_NANOS;
    }
}
