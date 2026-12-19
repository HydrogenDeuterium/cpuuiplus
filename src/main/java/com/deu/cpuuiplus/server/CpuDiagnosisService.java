package com.deu.cpuuiplus.server;

import appeng.api.config.LockCraftingMode;
import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.implementations.blockentities.ICraftingMachine;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import appeng.blockentity.crafting.MolecularAssemblerBlockEntity;
import appeng.capabilities.Capabilities;
import appeng.crafting.execution.CraftingCpuLogic;
import appeng.crafting.execution.ExecutingCraftingJob;
import appeng.crafting.inv.ListCraftingInventory;
import appeng.crafting.pattern.AEProcessingPattern;
import appeng.helpers.patternprovider.PatternProviderLogic;
import appeng.helpers.patternprovider.PatternProviderLogicHost;
import appeng.helpers.patternprovider.PatternProviderTarget;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import appeng.me.service.CraftingService;
import com.deu.cpuuiplus.CpuUiPlus;
import com.deu.cpuuiplus.diag.CpuLoad;
import com.deu.cpuuiplus.diag.DiagCode;
import com.deu.cpuuiplus.diag.DiagEntry;
import com.deu.cpuuiplus.diag.DiagSnapshot;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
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
 *     <li>{@link DiagCode#MISSING}: at least one input is not in the inventory and
 *         is neither in transit nor produced by a task of this job</li>
 *     <li>{@link DiagCode#WAITING_UPSTREAM}: a missing input is already in transit</li>
 *     <li>{@link DiagCode#UPSTREAM_PENDING}: a missing input is produced by a task
 *         of this job that has not been dispatched yet</li>
 *     <li>{@link DiagCode#NO_PROVIDER}: no pattern provider accepts the pattern</li>
 *     <li>{@link DiagCode#LOCKED}: all usable providers are locked</li>
 *     <li>{@link DiagCode#BUSY}: no provider accepts the pattern right now because
 *         at least one usable provider is still busy with the previous push</li>
 *     <li>{@link DiagCode#CONTAINER_ITEM_ONLY}, {@link DiagCode#CONTAINER_FLUID_ONLY},
 *         {@link DiagCode#CONTAINER_NONE}: all matching providers' target
 *         containers reject the pattern by accepted key type</li>
 *     <li>{@link DiagCode#CONTAINER_REJECTED}: a provider's target container
 *         rejects the pattern's inputs, but the rejection cannot be classified
 *         as item/fluid-only</li>
 *     <li>{@link DiagCode#READY}: the pattern could be dispatched</li>
 *     <li>{@link DiagCode#OUTPUT_BLOCKED}: the final output cannot be stored</li>
 * </ul>
 *
 * <p>Terminal missing inputs take priority over upstream/in-transit inputs, so a
 * row with one truly missing input is never hidden behind an in-flight one.
 * Providers are checked together: a single free provider makes the row ready;
 * only when none is free is the row reported as locked or waiting for a push.</p>
 *
 * <p>This is a heuristic snapshot, not a change to AE2's behaviour: AE2 has no
 * dispatch queue, so for several patterns with the same output the attribution
 * is a best guess. All failures degrade to "no diagnosis" and are logged once.</p>
 */
public final class CpuDiagnosisService {

    private static final Logger LOGGER = LogUtils.getLogger();
    /** Upper bound of input requirements sent per row (tooltip shows the first few). */
    private static final int MAX_REQUIREMENTS = 8;


    /**
     * Interfaces used by GTL's batch dispatch: a provider of one of these types
     * receives the whole remaining task progress in a single push, so the
     * inputs of one dispatch are {@code input.getMultiplier() * remainingBatches}.
     */
    private static final String GTL_ME_PATTERN_PART = "IMEPatternPartMachine";
    private static final String GTL_ME_CRAFT_IO_PART = "IMECraftIOPart";

    /**
     * How a provider's target container reacts to one pattern.
     *
     * <p>The categories deliberately describe the container, not one particular
     * mod: an item-only molecular assembler / GTL ME crafting IO part, a
     * fluid-only hatch, and a target with no usable storage all stall the same
     * way ({@code pushPattern} returns false while {@code isBusy()} stays
     * false).</p>
     */
    private enum ProviderAcceptance {
        ACCEPT,
        ITEM_ONLY,
        FLUID_ONLY,
        NOTHING,
        REJECTED
    }

    private enum InputKind {
        ITEM,
        FLUID,
        OTHER
    }

    private record InputProbe(AEKey key, InputKind kind) {
    }

    private static ProviderAcceptance providerAcceptance(ICraftingProvider provider, IPatternDetails pattern) {
        if (implementsNamed(provider.getClass(), GTL_ME_CRAFT_IO_PART)) {
            // GTL's molecular assembler IO part only stores the first output;
            // it returns false for a fluid (or any other non-item) output.
            GenericStack[] outputs = pattern.getOutputs();
            return outputs.length > 0 && outputs[0] != null && outputs[0].what() instanceof AEItemKey
                    ? ProviderAcceptance.ACCEPT : ProviderAcceptance.ITEM_ONLY;
        }
        if (provider instanceof PatternProviderLogic logic) {
            try {
                return patternProviderAcceptance(logic, pattern);
            } catch (RuntimeException ignored) {
                // A container whose state cannot be read must not be reported as
                // a proven mismatch; keep AE2's own display authoritative.
                return ProviderAcceptance.ACCEPT;
            }
        }
        return ProviderAcceptance.ACCEPT;
    }

    /**
     * Mirrors the checks {@code PatternProviderLogic.pushPattern} performs on
     * its target: a molecular assembler only accepts crafting patterns, and an
     * adapter target must accept every input. The simulation is read-only.
     */
    private static ProviderAcceptance patternProviderAcceptance(PatternProviderLogic logic, IPatternDetails pattern) {
        if (!pattern.supportsPushInputsToExternalInventory() || PROVIDER_HOST_FIELD == null) {
            return ProviderAcceptance.ACCEPT;
        }
        PatternProviderLogicHost host;
        try {
            Object hostObject = PROVIDER_HOST_FIELD.get(logic);
            if (!(hostObject instanceof PatternProviderLogicHost providerHost)) {
                return ProviderAcceptance.ACCEPT;
            }
            host = providerHost;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return ProviderAcceptance.ACCEPT;
        }
        BlockEntity providerBlock = host.getBlockEntity();
        if (providerBlock == null || !(providerBlock.getLevel() instanceof ServerLevel level)) {
            return ProviderAcceptance.ACCEPT;
        }
        Set<Direction> sides = activeSides(logic, host);
        if (sides.isEmpty()) {
            return ProviderAcceptance.NOTHING;
        }
        List<InputProbe> probes = inputProbes(pattern);
        if (probes.isEmpty()) {
            return ProviderAcceptance.ACCEPT;
        }
        IActionSource source = actionSource(logic);
        boolean anyTarget = false;
        ProviderAcceptance rejection = null;
        boolean mixedRejection = false;
        for (Direction side : sides) {
            BlockPos targetPos = providerBlock.getBlockPos().relative(side);
            BlockEntity targetBlock = level.getBlockEntity(targetPos);
            if (targetBlock == null) {
                continue;
            }
            ICraftingMachine machine = ICraftingMachine.of(level, targetPos, side, targetBlock);
            if (machine != null && machine.acceptsPlans()) {
                if (targetBlock instanceof MolecularAssemblerBlockEntity
                        || targetBlock.getClass().getName().contains("MolecularAssembler")) {
                    // The assembler only supports crafting-table patterns. A
                    // processing pattern (e.g. one producing a fluid) is
                    // rejected even though the assembler is idle.
                    if (pattern instanceof IMolecularAssemblerSupportedPattern) {
                        return ProviderAcceptance.ACCEPT;
                    }
                    anyTarget = true;
                    if (rejection == null) {
                        rejection = ProviderAcceptance.ITEM_ONLY;
                    } else if (rejection != ProviderAcceptance.ITEM_ONLY) {
                        mixedRejection = true;
                    }
                    // Other sides may still accept the pattern; keep checking.
                    continue;
                }
                // Another crafting machine may have its own pattern rules;
                // without a way to ask it read-only, do not claim a mismatch.
                return ProviderAcceptance.ACCEPT;
            }
            PatternProviderTarget target =
                    PatternProviderTarget.get(level, targetPos, targetBlock, side, source);
            if (target == null) {
                continue;
            }
            anyTarget = true;
            boolean hasItemCap = hasCapability(targetBlock, side, ForgeCapabilities.ITEM_HANDLER);
            boolean hasFluidCap = hasCapability(targetBlock, side, ForgeCapabilities.FLUID_HANDLER);
            boolean hasStorageCap = hasCapability(targetBlock, side, Capabilities.STORAGE);
            boolean itemRejected = false;
            boolean fluidRejected = false;
            boolean allAccepted = true;
            for (InputProbe probe : probes) {
                long inserted;
                try {
                    inserted = target.insert(probe.key, 1L, Actionable.SIMULATE);
                } catch (RuntimeException ignored) {
                    return ProviderAcceptance.ACCEPT;
                }
                if (inserted <= 0L) {
                    allAccepted = false;
                    if (probe.kind == InputKind.ITEM) {
                        itemRejected = true;
                    } else if (probe.kind == InputKind.FLUID) {
                        fluidRejected = true;
                    }
                }
            }
            if (allAccepted) {
                return ProviderAcceptance.ACCEPT;
            }
            // Only claim "only items/only fluids" when the capability data
            // agrees with the rejected key types; unusual filtered containers
            // fall back to the generic "container rejects" reason instead of a
            // wrong label.
            ProviderAcceptance sideRejection;
            if (fluidRejected && hasItemCap && !hasFluidCap && !hasStorageCap) {
                sideRejection = ProviderAcceptance.ITEM_ONLY;
            } else if (itemRejected && hasFluidCap && !hasItemCap && !hasStorageCap) {
                sideRejection = ProviderAcceptance.FLUID_ONLY;
            } else if (!hasItemCap && !hasFluidCap && !hasStorageCap) {
                sideRejection = ProviderAcceptance.NOTHING;
            } else {
                sideRejection = ProviderAcceptance.REJECTED;
            }
            if (rejection == null) {
                rejection = sideRejection;
            } else if (rejection != sideRejection) {
                mixedRejection = true;
            }
        }
        if (!anyTarget) {
            return ProviderAcceptance.NOTHING;
        }
        if (mixedRejection) {
            return ProviderAcceptance.REJECTED;
        }
        return rejection == null ? ProviderAcceptance.NOTHING : rejection;
    }

    private static List<InputProbe> inputProbes(IPatternDetails pattern) {
        List<InputProbe> probes = new ArrayList<>();
        for (IPatternDetails.IInput input : pattern.getInputs()) {
            GenericStack[] possible = input.getPossibleInputs();
            if (possible == null) {
                continue;
            }
            for (GenericStack stack : possible) {
                if (stack == null || stack.what() == null) {
                    continue;
                }
                AEKey key = stack.what();
                InputKind kind = key instanceof AEItemKey ? InputKind.ITEM
                        : key instanceof AEFluidKey ? InputKind.FLUID : InputKind.OTHER;
                probes.add(new InputProbe(key, kind));
                break;
            }
        }
        return probes;
    }

    private static Set<Direction> activeSides(PatternProviderLogic logic, PatternProviderLogicHost host) {
        if (PROVIDER_ACTIVE_SIDES_METHOD != null) {
            try {
                Object result = PROVIDER_ACTIVE_SIDES_METHOD.invoke(logic);
                if (result instanceof Set<?> rawSides) {
                    Set<Direction> sides = EnumSet.noneOf(Direction.class);
                    for (Object side : rawSides) {
                        if (side instanceof Direction direction) {
                            sides.add(direction);
                        }
                    }
                    return sides;
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // fall back to the configured targets below
            }
        }
        EnumSet<Direction> targets = host.getTargets();
        return targets == null ? Set.of() : EnumSet.copyOf(targets);
    }

    private static IActionSource actionSource(PatternProviderLogic logic) {
        if (PROVIDER_ACTION_SOURCE_FIELD != null) {
            try {
                Object source = PROVIDER_ACTION_SOURCE_FIELD.get(logic);
                if (source instanceof IActionSource actionSource) {
                    return actionSource;
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // the empty source is enough for read-only capability probes
            }
        }
        return IActionSource.empty();
    }

    private static boolean hasCapability(BlockEntity block, Direction side,
                                         net.minecraftforge.common.capabilities.Capability<?> capability) {
        try {
            return block.getCapability(capability, side).isPresent();
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static boolean errorLogged;
    private static final Field JOB_FIELD = field(CraftingCpuLogic.class, "job");
    private static final Field TASKS_FIELD = field(ExecutingCraftingJob.class, "tasks");
    private static final Field WAITING_FOR_FIELD = field(ExecutingCraftingJob.class, "waitingFor");
    private static final Field TASK_VALUE_FIELD = fieldByName(
            "appeng.crafting.execution.ExecutingCraftingJob$TaskProgress", "value");
    private static final Field USED_OPS_FIELD = field(CraftingCpuLogic.class, "usedOps");
    private static final Field PROVIDER_HOST_FIELD = optionalField(PatternProviderLogic.class, "host");
    private static final Field PROVIDER_ACTION_SOURCE_FIELD =
            optionalField(PatternProviderLogic.class, "actionSource");
    private static final Method PROVIDER_ACTIVE_SIDES_METHOD =
            optionalMethod(PatternProviderLogic.class, "getActiveSides");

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

    /** Optional AE2 internals; missing fields/methods only disable that extra check. */
    private static Field optionalField(Class<?> owner, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static Method optionalMethod(Class<?> owner, String name) {
        try {
            Method method = owner.getDeclaredMethod(name);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException | RuntimeException e) {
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
     * @return one entry per primary output of the running job plus the CPU load;
     * an empty snapshot when the CPU has no job or the diagnosis is unavailable
     */
    public static DiagSnapshot diagnose(CraftingCPUCluster cluster) {
        try {
            return diagnoseUnsafe(cluster);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            if (!errorLogged) {
                errorLogged = true;
                LOGGER.error("[cpuuiplus] server-side diagnosis failed, " +
                        "rows fall back to AE2's own display", e);
            }
            return DiagSnapshot.EMPTY;
        }
    }

    private static DiagSnapshot diagnoseUnsafe(CraftingCPUCluster cluster) throws ReflectiveOperationException {
        if (cluster == null || JOB_FIELD == null || TASKS_FIELD == null || WAITING_FOR_FIELD == null) {
            return DiagSnapshot.EMPTY;
        }
        CraftingCpuLogic logic = cluster.craftingLogic;
        if (logic == null || !logic.hasJob()) {
            return DiagSnapshot.EMPTY;
        }
        Object job = JOB_FIELD.get(logic);
        if (!(TASKS_FIELD.get(job) instanceof Map<?, ?> rawTasks) || rawTasks.isEmpty()) {
            return DiagSnapshot.EMPTY;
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
        Map<AEKey, Integer> layers = computeLayers(rawTasks);

        Map<AEKey, DiagEntry> result = new LinkedHashMap<>();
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
            result.put(primary.what(), diagnosePattern(pattern, primary.what(), remainingBatches(task.getValue()),
                    providers, batchDispatch(pattern, providers),
                    inventory, waitingFor, upstreamOutputs, cantStore, finalOutput,
                    layers.getOrDefault(primary.what(), 0)));
        }
        return new DiagSnapshot(result, loadOf(cluster, logic, result));
    }

    /**
     * Snapshots AE2's dispatch budget without changing it. A row counts as ready
     * exactly when {@link #diagnosePattern} returned {@link DiagCode#READY} and
     * the row is not already active (active rows are hidden by the UI); if there
     * are such rows and no slot is free, the CPU is parallel-saturated.
     */
    private static CpuLoad loadOf(CraftingCPUCluster cluster, CraftingCpuLogic logic,
                                  Map<AEKey, DiagEntry> entries) {
        long ready = entries.values().stream()
                .filter(entry -> entry.code() == DiagCode.READY
                        && logic.getWaitingFor(entry.key()) <= 0L)
                .count();
        long budget = Math.max(1L, (long) cluster.getCoProcessors() + 1L);
        long used = 0L;
        if (USED_OPS_FIELD != null) {
            try {
                if (USED_OPS_FIELD.get(logic) instanceof int[] ops) {
                    for (int op : ops) {
                        used += Math.max(0, op);
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // no load snapshot; row diagnosis still works
            }
        }
        return new CpuLoad((int) Math.min(Integer.MAX_VALUE, budget),
                (int) Math.min(Integer.MAX_VALUE, used),
                (int) Math.min(Integer.MAX_VALUE, ready));
    }

    /**
     * Builds the dependency layer of every task output: a pattern's output gets
     * layer 0 when no other task of the job consumes it (the final product), and
     * {@code 1 + max(consumer layer)} otherwise. Cycles (which AE2 does not allow
     * for real, but broken NBT could produce) are cut at their first revisit and
     * traversal is capped in depth.
     *
     * @return output key to layer; missing entries mean "unknown" and sort last
     */
    private static Map<AEKey, Integer> computeLayers(Map<?, ?> tasks) {
        Map<AEKey, Set<AEKey>> consumers = new HashMap<>();
        Set<AEKey> outputs = new LinkedHashSet<>();
        for (Object patternObject : tasks.keySet()) {
            if (!(patternObject instanceof IPatternDetails pattern)) {
                continue;
            }
            GenericStack primary = pattern.getPrimaryOutput();
            if (primary == null || primary.what() == null) {
                continue;
            }
            AEKey output = primary.what();
            outputs.add(output);
            for (IPatternDetails.IInput input : pattern.getInputs()) {
                GenericStack[] possible = input.getPossibleInputs();
                if (possible == null) {
                    continue;
                }
                for (GenericStack stack : possible) {
                    if (stack != null && stack.what() != null) {
                        consumers.computeIfAbsent(stack.what(), key -> new LinkedHashSet<>()).add(output);
                    }
                }
            }
        }
        Map<AEKey, Integer> layers = new HashMap<>();
        for (AEKey output : outputs) {
            layerOf(output, consumers, layers, new LinkedHashSet<>(), 0);
        }
        return layers;
    }

    private static int layerOf(AEKey key, Map<AEKey, Set<AEKey>> consumers,
                               Map<AEKey, Integer> memo, Set<AEKey> visiting, int depth) {
        Integer cached = memo.get(key);
        if (cached != null) {
            return cached;
        }
        if (depth > 64 || !visiting.add(key)) {
            return 0;
        }
        int layer = 0;
        Set<AEKey> next = consumers.get(key);
        if (next != null) {
            for (AEKey consumer : next) {
                layer = Math.max(layer, 1 + layerOf(consumer, consumers, memo, visiting, depth + 1));
            }
        }
        visiting.remove(key);
        memo.put(key, layer);
        return layer;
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
                                             GenericStack finalOutput,
                                             int layer) {
        if (cantStore && finalOutput != null && output.equals(finalOutput.what())) {
            return new DiagEntry(output, DiagCode.OUTPUT_BLOCKED, layer, List.of());
        }

        // Only inputs that still have a deficit after counting in-transit
        // production are sent; fully covered inputs are noise in the tooltip.
        // Terminal missing inputs are collected separately so they survive the cap.
        List<DiagEntry.Missing> terminalRequirements = new ArrayList<>(MAX_REQUIREMENTS);
        List<DiagEntry.Missing> inFlightRequirements = new ArrayList<>(MAX_REQUIREMENTS);
        boolean anyMissing = false;
        boolean anyTerminalMissing = false;
        int missingKinds = 0;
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
            if (chosen == null) {
                continue;
            }
            long stock = Math.max(0L, availableOut[0]);
            // waitingFor holds the outputs that dispatched upstream patterns still
            // owe this CPU, i.e. the part of the input that is already being
            // produced. It is kept separate from the inventory so the tooltip can
            // show "in stock" and "in transit" without conflating them.
            long inTransit = waitingFor == null ? 0L : Math.max(0L, waitingFor.list.get(chosen));
            long have = saturatingAdd(stock, inTransit);
            if (stock >= needed) {
                continue;
            }
            anyMissing = true;
            boolean producedByJob = upstreamOutputs.contains(chosen);
            boolean terminal = inTransit == 0L && !producedByJob;
            if (terminal) {
                anyTerminalMissing = true;
                missingKinds++;
            } else if (inTransit > 0L) {
                // Already extracted for a dispatched pattern: on its way back.
                inFlight = true;
            } else {
                // Produced by a task of this job that has not been dispatched yet.
                queuedUpstream = true;
            }
            if (have < needed) {
                DiagEntry.Missing requirement =
                        new DiagEntry.Missing(chosen, stock, inTransit, needed, terminal);
                List<DiagEntry.Missing> target = terminal ? terminalRequirements : inFlightRequirements;
                if (target.size() < MAX_REQUIREMENTS) {
                    target.add(requirement);
                }
            }
        }
        if (anyMissing) {
            List<DiagEntry.Missing> requirements = new ArrayList<>(MAX_REQUIREMENTS);
            requirements.addAll(terminalRequirements);
            for (DiagEntry.Missing requirement : inFlightRequirements) {
                if (requirements.size() >= MAX_REQUIREMENTS) {
                    break;
                }
                requirements.add(requirement);
            }
            // A terminal shortage must never be hidden behind another input that
            // happens to be in transit or waiting for an upstream task.
            DiagCode code = anyTerminalMissing ? DiagCode.MISSING
                    : inFlight ? DiagCode.WAITING_UPSTREAM
                    : queuedUpstream ? DiagCode.UPSTREAM_PENDING
                    : DiagCode.MISSING;
            return new DiagEntry(output, code, layer, requirements,
                    anyTerminalMissing ? missingKinds : 0);
        }

        if (providers.isEmpty()) {
            return new DiagEntry(output, DiagCode.NO_PROVIDER, layer, List.of());
        }
        // A provider can be idle and still reject the pattern because its
        // target container only accepts the other key type, accepts nothing,
        // or is a molecular assembler that does not support this pattern.
        List<ICraftingProvider> usableProviders = new ArrayList<>(providers.size());
        ProviderAcceptance rejection = null;
        boolean mixedRejection = false;
        for (ICraftingProvider provider : providers) {
            ProviderAcceptance acceptance = providerAcceptance(provider, pattern);
            if (acceptance == ProviderAcceptance.ACCEPT) {
                usableProviders.add(provider);
            } else if (rejection == null) {
                rejection = acceptance;
            } else if (rejection != acceptance) {
                mixedRejection = true;
            }
        }
        if (usableProviders.isEmpty()) {
            if (rejection == null || mixedRejection) {
                return new DiagEntry(output, DiagCode.CONTAINER_REJECTED, layer, List.of());
            }
            return new DiagEntry(output, switch (rejection) {
                case ITEM_ONLY -> DiagCode.CONTAINER_ITEM_ONLY;
                case FLUID_ONLY -> DiagCode.CONTAINER_FLUID_ONLY;
                case NOTHING -> DiagCode.CONTAINER_NONE;
                default -> DiagCode.CONTAINER_REJECTED;
            }, layer, List.of());
        }
        boolean allLocked = true;
        boolean anyBusy = false;
        for (ICraftingProvider provider : usableProviders) {
            boolean locked = false;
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
            if (!locked) {
                allLocked = false;
                try {
                    if (!provider.isBusy()) {
                        // One free provider is enough for AE2 to accept this pattern.
                        return new DiagEntry(output, DiagCode.READY, layer, List.of());
                    }
                    anyBusy = true;
                } catch (RuntimeException ignored) {
                    // A provider whose busy state cannot be read is not safely free.
                    anyBusy = true;
                }
            }
        }
        if (allLocked) {
            return new DiagEntry(output, DiagCode.LOCKED, layer, List.of());
        }
        if (anyBusy) {
            return new DiagEntry(output, DiagCode.BUSY, layer, List.of());
        }
        return new DiagEntry(output, DiagCode.READY, layer, List.of());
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
