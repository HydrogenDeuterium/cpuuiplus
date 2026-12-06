package com.deu.cpuuiplus.server;

import appeng.api.config.LockCraftingMode;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.crafting.execution.CraftingCpuLogic;
import appeng.crafting.execution.ExecutingCraftingJob;
import appeng.crafting.inv.ListCraftingInventory;
import appeng.helpers.patternprovider.PatternProviderLogic;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import appeng.me.service.CraftingService;
import com.deu.cpuuiplus.CpuUiPlus;
import com.deu.cpuuiplus.diag.DiagCode;
import com.deu.cpuuiplus.diag.DiagEntry;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Server-side, read-only diagnosis of the tasks of one crafting CPU.
 *
 * <p>For every pattern in the running job it decides, from the CPU inventory,
 * the waiting-for inventory and the pattern providers, why the pattern cannot
 * be dispatched right now:</p>
 *
 * <ul>
 *     <li>{@link DiagCode#MISSING}: at least one input is not in the inventory</li>
 *     <li>{@link DiagCode#WAITING_UPSTREAM}: that input is being crafted upstream</li>
 *     <li>{@link DiagCode#NO_PROVIDER}: no pattern provider accepts the pattern</li>
 *     <li>{@link DiagCode#LOCKED}: the provider is locked</li>
 *     <li>{@link DiagCode#BUSY}: the provider is busy with another pattern</li>
 *     <li>{@link DiagCode#READY}: the pattern could be dispatched</li>
 *     <li>{@link DiagCode#OUTPUT_BLOCKED}: the final output cannot be stored</li>
 * </ul>
 *
 * <p>This is a heuristic snapshot, not a change to AE2's behaviour: AE2 has no
 * dispatch queue, so for several patterns with the same output the attribution
 * is a best guess. All failures degrade to "no diagnosis" and are logged once.</p>
 */
public final class CpuDiagnosisService {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_MISSING = 4;

    private static boolean errorLogged;
    private static final Field JOB_FIELD = field(CraftingCpuLogic.class, "job");
    private static final Field TASKS_FIELD = field(ExecutingCraftingJob.class, "tasks");
    private static final Field WAITING_FOR_FIELD = field(ExecutingCraftingJob.class, "waitingFor");

    private CpuDiagnosisService() {
    }

    private static Field field(Class<?> owner, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.warn("[cpuuiplus] AE2 field {}.{} is not accessible, " +
                    "server-side diagnosis disabled", owner.getSimpleName(), name);
            return null;
        }
    }

    /**
     * @return one entry per primary output of the running job; empty when the
     * CPU has no job or the diagnosis is unavailable
     */
    public static List<DiagEntry> diagnose(CraftingCPUCluster cluster) {
        try {
            return diagnoseUnsafe(cluster);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            if (!errorLogged) {
                errorLogged = true;
                LOGGER.error("[cpuuiplus] server-side diagnosis failed, " +
                        "rows fall back to the client-side status chip", e);
            }
            return List.of();
        }
    }

    private static List<DiagEntry> diagnoseUnsafe(CraftingCPUCluster cluster) throws ReflectiveOperationException {
        if (cluster == null || JOB_FIELD == null || TASKS_FIELD == null || WAITING_FOR_FIELD == null) {
            return List.of();
        }
        CraftingCpuLogic logic = cluster.craftingLogic;
        if (logic == null || !logic.hasJob()) {
            return List.of();
        }
        Object job = JOB_FIELD.get(logic);
        if (!(TASKS_FIELD.get(job) instanceof Map<?, ?> rawTasks) || rawTasks.isEmpty()) {
            return List.of();
        }
        ListCraftingInventory inventory = logic.getInventory();
        ListCraftingInventory waitingFor;
        try {
            waitingFor = (ListCraftingInventory) WAITING_FOR_FIELD.get(job);
        } catch (ReflectiveOperationException e) {
            waitingFor = null;
        }
        CraftingService crafting = craftingService(cluster);
        boolean cantStore = logic.isCantStoreItems();
        GenericStack finalOutput = logic.getFinalJobOutput();

        Set<AEKey> upstreamOutputs = new LinkedHashSet<>();
        for (Object taskPattern : rawTasks.keySet()) {
            if (taskPattern instanceof IPatternDetails details) {
                GenericStack output = details.getPrimaryOutput();
                if (output != null && output.what() != null) {
                    upstreamOutputs.add(output.what());
                }
            }
        }

        List<DiagEntry> result = new ArrayList<>(rawTasks.size());
        Set<AEKey> seen = new LinkedHashSet<>();
        for (Object key : rawTasks.keySet()) {
            if (!(key instanceof IPatternDetails pattern)) {
                continue;
            }
            GenericStack primary = pattern.getPrimaryOutput();
            if (primary == null || primary.what() == null || !seen.add(primary.what())) {
                continue;
            }
            result.add(diagnosePattern(pattern, primary.what(), inventory, waitingFor,
                    upstreamOutputs, crafting, cantStore, finalOutput));
        }
        return result;
    }

    private static CraftingService craftingService(CraftingCPUCluster cluster) {
        try {
            if (cluster.getGrid() != null
                    && cluster.getGrid().getCraftingService() instanceof CraftingService service) {
                return service;
            }
        } catch (RuntimeException ignored) {
            // grid not formed yet; diagnosis without provider checks
        }
        return null;
    }

    private static DiagEntry diagnosePattern(IPatternDetails pattern, AEKey output,
                                             ListCraftingInventory inventory,
                                             ListCraftingInventory waitingFor,
                                             Set<AEKey> upstreamOutputs,
                                             CraftingService crafting,
                                             boolean cantStore,
                                             GenericStack finalOutput) {
        if (cantStore && finalOutput != null && output.equals(finalOutput.what())) {
            return new DiagEntry(output, DiagCode.OUTPUT_BLOCKED, List.of());
        }

        List<DiagEntry.Missing> missing = new ArrayList<>(MAX_MISSING);
        boolean inFlight = false;
        boolean queuedUpstream = false;
        for (IPatternDetails.IInput input : pattern.getInputs()) {
            GenericStack[] possible = input.getPossibleInputs();
            if (possible == null || possible.length == 0) {
                continue;
            }
            long needed = Math.max(1L, input.getMultiplier());
            AEKey chosen = possible[0].what();
            long available = -1L;
            for (GenericStack stack : possible) {
                if (stack.what() == null) {
                    continue;
                }
                long amount = inventory.list.get(stack.what());
                if (amount >= needed) {
                    chosen = stack.what();
                    available = amount;
                    break;
                }
                if (amount > available) {
                    chosen = stack.what();
                    available = amount;
                }
            }
            if (available >= needed) {
                continue;
            }
            if (waitingFor != null && waitingFor.list.get(chosen) > 0) {
                // Already extracted for a dispatched pattern: on its way back.
                inFlight = true;
            } else if (chosen != null && upstreamOutputs.contains(chosen)) {
                // Produced by a task of this job that has not been dispatched yet.
                queuedUpstream = true;
            }
            if (missing.size() < MAX_MISSING) {
                missing.add(new DiagEntry.Missing(chosen, needed - Math.max(0L, available)));
            }
        }
        if (!missing.isEmpty()) {
            DiagCode code = inFlight ? DiagCode.WAITING_UPSTREAM
                    : queuedUpstream ? DiagCode.UPSTREAM_PENDING
                    : DiagCode.MISSING;
            return new DiagEntry(output, code, missing);
        }

        boolean anyProvider = false;
        boolean locked = false;
        boolean busy = false;
        if (crafting != null) {
            for (ICraftingProvider provider : crafting.getProviders(pattern)) {
                anyProvider = true;
                if (provider instanceof PatternProviderLogic providerLogic) {
                    try {
                        LockCraftingMode mode = providerLogic.getCraftingLockedReason();
                        if (mode != null && mode != LockCraftingMode.NONE) {
                            locked = true;
                        }
                    } catch (RuntimeException ignored) {
                        // provider does not expose a lock reason; keep the rest of the check
                    }
                }
                try {
                    if (provider.isBusy()) {
                        busy = true;
                    }
                } catch (RuntimeException ignored) {
                    // ignore a single misbehaving provider
                }
            }
        }
        if (!anyProvider) {
            return new DiagEntry(output, DiagCode.NO_PROVIDER, List.of());
        }
        if (locked) {
            return new DiagEntry(output, DiagCode.LOCKED, List.of());
        }
        if (busy) {
            return new DiagEntry(output, DiagCode.BUSY, List.of());
        }
        return new DiagEntry(output, DiagCode.READY, List.of());
    }
}

