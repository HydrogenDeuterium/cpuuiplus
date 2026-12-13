package com.deu.cpuuiplus.server;

import appeng.api.config.LockCraftingMode;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.crafting.execution.CraftingCpuLogic;
import appeng.crafting.execution.ExecutingCraftingJob;
import appeng.crafting.inv.ListCraftingInventory;
import appeng.crafting.pattern.AEProcessingPattern;
import appeng.helpers.patternprovider.PatternProviderLogic;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import appeng.me.service.CraftingService;
import com.deu.cpuuiplus.CpuUiPlus;
import com.deu.cpuuiplus.diag.Consumer;
import com.deu.cpuuiplus.diag.DiagCode;
import com.deu.cpuuiplus.diag.DiagEntry;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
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
    /** Upper bound of input requirements sent per row (tooltip shows the first few). */
    private static final int MAX_REQUIREMENTS = 8;

    /** How many consuming tasks are kept per missing input. */
    private static final int MAX_USAGE_PER_KEY = 3;

    /**
     * Interfaces used by GTL's batch dispatch: a provider of one of these types
     * receives the whole remaining task progress in a single push, so the
     * inputs of one dispatch are {@code input.getMultiplier() * remainingBatches}.
     */
    private static final String GTL_ME_PATTERN_PART = "IMEPatternPartMachine";
    private static final String GTL_ME_CRAFT_IO_PART = "IMECraftIOPart";

    private static boolean errorLogged;
    private static final Field JOB_FIELD = field(CraftingCpuLogic.class, "job");
    private static final Field TASKS_FIELD = field(ExecutingCraftingJob.class, "tasks");
    private static final Field WAITING_FOR_FIELD = field(ExecutingCraftingJob.class, "waitingFor");
    private static final Field TASK_VALUE_FIELD = fieldByName(
            "appeng.crafting.execution.ExecutingCraftingJob$TaskProgress", "value");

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

    private static Field fieldByName(String className, String name) {
        try {
            return field(Class.forName(className), name);
        } catch (ClassNotFoundException | RuntimeException e) {
            return null;
        }
    }

    /** @return the remaining batches of one job task, at least 1 */
    private static long remainingBatches(Object taskProgress) {
        if (TASK_VALUE_FIELD == null || taskProgress == null) {
            return 1L;
        }
        try {
            return Math.max(1L, TASK_VALUE_FIELD.getLong(taskProgress));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 1L;
        }
    }

    /**
     * @return true when the provider dispatches a whole task batch at once
     * (GTL ME pattern buffers / ME crafting IO parts)
     */
    private static boolean isBatchProvider(ICraftingProvider provider) {
        Class<?> type = provider.getClass();
        return implementsNamed(type, GTL_ME_PATTERN_PART)
                || implementsNamed(type, GTL_ME_CRAFT_IO_PART);
    }

    private static boolean implementsNamed(Class<?> type, String namePart) {
        if (type == null) {
            return false;
        }
        if (type.getName().contains(namePart)) {
            return true;
        }
        for (Class<?> itf : type.getInterfaces()) {
            if (implementsNamed(itf, namePart)) {
                return true;
            }
        }
        return implementsNamed(type.getSuperclass(), namePart);
    }

    /**
     * @return one entry per primary output of the running job plus the consumers
     * of the missing materials; empty when the CPU has no job or the diagnosis
     * is unavailable
     */
    public static DiagnosisResult diagnose(CraftingCPUCluster cluster) {
        try {
            return diagnoseUnsafe(cluster);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            if (!errorLogged) {
                errorLogged = true;
                LOGGER.error("[cpuuiplus] server-side diagnosis failed, " +
                        "rows fall back to the client-side status chip", e);
            }
            return DiagnosisResult.EMPTY;
        }
    }

    private static DiagnosisResult diagnoseUnsafe(CraftingCPUCluster cluster) throws ReflectiveOperationException {
        if (cluster == null || JOB_FIELD == null || TASKS_FIELD == null || WAITING_FOR_FIELD == null) {
            return DiagnosisResult.EMPTY;
        }
        CraftingCpuLogic logic = cluster.craftingLogic;
        if (logic == null || !logic.hasJob()) {
            return DiagnosisResult.EMPTY;
        }
        Object job = JOB_FIELD.get(logic);
        if (!(TASKS_FIELD.get(job) instanceof Map<?, ?> rawTasks) || rawTasks.isEmpty()) {
            return DiagnosisResult.EMPTY;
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
        for (Map.Entry<?, ?> task : rawTasks.entrySet()) {
            if (!(task.getKey() instanceof IPatternDetails pattern)) {
                continue;
            }
            GenericStack primary = pattern.getPrimaryOutput();
            if (primary == null || primary.what() == null || !seen.add(primary.what())) {
                continue;
            }
            List<ICraftingProvider> providers = providersOf(crafting, pattern);
            result.add(diagnosePattern(pattern, primary.what(), remainingBatches(task.getValue()),
                    providers, batchDispatch(pattern, providers),
                    inventory, waitingFor, upstreamOutputs, cantStore, finalOutput));
        }

        Set<AEKey> missingKeys = new LinkedHashSet<>();
        for (DiagEntry entry : result) {
            for (DiagEntry.Missing missing : entry.missing()) {
                if (missing.isMissing()) {
                    missingKeys.add(missing.key());
                }
            }
        }
        Map<AEKey, List<Consumer>> usage = missingKeys.isEmpty()
                ? Map.of()
                : buildUsage(rawTasks, crafting, inventory, missingKeys);
        return new DiagnosisResult(result, usage);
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

    private static List<ICraftingProvider> providersOf(CraftingService crafting, IPatternDetails pattern) {
        List<ICraftingProvider> providers = new ArrayList<>();
        if (crafting != null) {
            for (ICraftingProvider provider : crafting.getProviders(pattern)) {
                providers.add(provider);
            }
        }
        return providers;
    }

    private static boolean batchDispatch(IPatternDetails pattern, List<ICraftingProvider> providers) {
        // GTL's executeCrafting extracts the remaining task progress in one go when
        // the pattern is pushed to an ME pattern buffer / ME crafting IO part.
        return pattern instanceof AEProcessingPattern
                && providers.stream().anyMatch(CpuDiagnosisService::isBatchProvider);
    }

    /**
     * Mirrors AE2's input selection: prefer a possible input that fully covers the
     * requirement, otherwise report the one with the most stock.
     *
     * @param availableOut receives the stock of the chosen key ({@code -1} if none)
     */
    private static AEKey chooseInput(ListCraftingInventory inventory, GenericStack[] possible,
                                     long needed, long[] availableOut) {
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
        availableOut[0] = available;
        return chosen;
    }

    private static DiagEntry diagnosePattern(IPatternDetails pattern, AEKey output,
                                             long remainingBatches,
                                             List<ICraftingProvider> providers,
                                             boolean batchDispatch,
                                             ListCraftingInventory inventory,
                                             ListCraftingInventory waitingFor,
                                             Set<AEKey> upstreamOutputs,
                                             boolean cantStore,
                                             GenericStack finalOutput) {
        if (cantStore && finalOutput != null && output.equals(finalOutput.what())) {
            return new DiagEntry(output, DiagCode.OUTPUT_BLOCKED, List.of());
        }

        // All requirements (missing and already covered) are sent: the tooltip lists
        // them so the player can tell missing inputs from sufficiently stocked ones.
        // Missing inputs are collected first so they always survive the per-row cap.
        List<DiagEntry.Missing> requirements = new ArrayList<>(MAX_REQUIREMENTS);
        List<DiagEntry.Missing> coveredInputs = new ArrayList<>(MAX_REQUIREMENTS);
        boolean anyMissing = false;
        boolean inFlight = false;
        boolean queuedUpstream = false;
        for (IPatternDetails.IInput input : pattern.getInputs()) {
            GenericStack[] possible = input.getPossibleInputs();
            if (possible == null || possible.length == 0) {
                continue;
            }
            long multiplier = Math.max(1L, input.getMultiplier());
            long needed = batchDispatch ? saturatingMultiply(multiplier, remainingBatches) : multiplier;
            long[] availableOut = {-1L};
            AEKey chosen = chooseInput(inventory, possible, needed, availableOut);
            long available = availableOut[0];
            if (chosen == null) {
                continue;
            }
            // waitingFor holds the outputs that dispatched upstream patterns still
            // owe this CPU, i.e. the part of the input that is already being
            // produced. Counting it into "have" makes the have/need ratio track
            // upstream progress instead of staying at the inventory value.
            long inTransit = waitingFor == null ? 0L : Math.max(0L, waitingFor.list.get(chosen));
            long have = Math.max(0L, available) + inTransit;
            DiagEntry.Missing requirement = new DiagEntry.Missing(chosen, have, needed);
            boolean covered = available >= needed;
            if (covered) {
                if (coveredInputs.size() < MAX_REQUIREMENTS) {
                    coveredInputs.add(requirement);
                }
                continue;
            }
            anyMissing = true;
            if (inTransit > 0L) {
                // Already extracted for a dispatched pattern: on its way back.
                inFlight = true;
            } else if (upstreamOutputs.contains(chosen)) {
                // Produced by a task of this job that has not been dispatched yet.
                queuedUpstream = true;
            }
            if (requirements.size() < MAX_REQUIREMENTS) {
                requirements.add(requirement);
            }
        }
        requirements.addAll(coveredInputs);
        if (anyMissing) {
            DiagCode code = inFlight ? DiagCode.WAITING_UPSTREAM
                    : queuedUpstream ? DiagCode.UPSTREAM_PENDING
                    : DiagCode.MISSING;
            return new DiagEntry(output, code, requirements);
        }

        boolean locked = false;
        boolean busy = false;
        for (ICraftingProvider provider : providers) {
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
        if (providers.isEmpty()) {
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

    /**
     * For every missing input, totals how much of it each task of this job still
     * needs, and keeps the three largest consumers. This answers "what is this
     * material missing for?" when the same key is used by several recipes.
     */
    private static Map<AEKey, List<Consumer>> buildUsage(Map<?, ?> rawTasks, CraftingService crafting,
                                                         ListCraftingInventory inventory,
                                                         Set<AEKey> missingKeys) {
        Map<AEKey, Map<AEKey, Long>> totals = new LinkedHashMap<>();
        for (Map.Entry<?, ?> task : rawTasks.entrySet()) {
            if (!(task.getKey() instanceof IPatternDetails pattern)) {
                continue;
            }
            GenericStack primary = pattern.getPrimaryOutput();
            if (primary == null || primary.what() == null) {
                continue;
            }
            List<ICraftingProvider> providers = providersOf(crafting, pattern);
            boolean batch = batchDispatch(pattern, providers);
            long remaining = remainingBatches(task.getValue());
            for (IPatternDetails.IInput input : pattern.getInputs()) {
                GenericStack[] possible = input.getPossibleInputs();
                if (possible == null || possible.length == 0) {
                    continue;
                }
                long multiplier = Math.max(1L, input.getMultiplier());
                long needed = batch ? saturatingMultiply(multiplier, remaining) : multiplier;
                long[] availableOut = {-1L};
                AEKey chosen = chooseInput(inventory, possible, needed, availableOut);
                if (chosen == null || !missingKeys.contains(chosen)) {
                    continue;
                }
                totals.computeIfAbsent(chosen, k -> new LinkedHashMap<>())
                        .merge(primary.what(), needed, CpuDiagnosisService::saturatingAdd);
            }
        }
        Map<AEKey, List<Consumer>> usage = new LinkedHashMap<>();
        for (Map.Entry<AEKey, Map<AEKey, Long>> entry : totals.entrySet()) {
            List<Consumer> consumers = new ArrayList<>(entry.getValue().size());
            entry.getValue().forEach((target, amount) -> consumers.add(new Consumer(target, amount)));
            consumers.sort(Comparator.comparingLong(Consumer::amount).reversed());
            usage.put(entry.getKey(), List.copyOf(consumers.subList(0, Math.min(consumers.size(), MAX_USAGE_PER_KEY))));
        }
        return usage;
    }

    private static long saturatingAdd(long left, long right) {
        try {
            return Math.addExact(left, right);
        } catch (ArithmeticException e) {
            return Long.MAX_VALUE;
        }
    }

    private static long saturatingMultiply(long left, long right) {
        try {
            return Math.multiplyExact(left, right);
        } catch (ArithmeticException e) {
            return Long.MAX_VALUE;
        }
    }
}

