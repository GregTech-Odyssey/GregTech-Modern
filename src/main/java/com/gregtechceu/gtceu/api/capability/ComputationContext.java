package com.gregtechceu.gtceu.api.capability;

import it.unimi.dsi.fastutil.objects.Reference2LongOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;

import java.util.Arrays;

/**
 * Thread-confined, pooled request context for optical computation traversal.
 * Tracks cycle hits across both real and simulated calls and isolates simulated
 * deductions and saturation within a single simulation without mutating live state.
 */
public final class ComputationContext {

    private static final ThreadLocal<Pool> POOL = ThreadLocal.withInitial(Pool::new);
    private static Pool last;

    private final Reference2LongOpenHashMap<Object> simulatedAllocated = new Reference2LongOpenHashMap<>(8);
    private final ReferenceOpenHashSet<Object> simulatedSaturated = new ReferenceOpenHashSet<>(8);
    // 单源模拟快速内联槽，避免最常见的单 HPCA/超算模拟触碰哈希表与清表
    private Object firstProvider;
    private long firstAllocated;
    private boolean simulate;
    private int cycleHits;
    private int unavailableSources;
    private ComputationContext previous;

    private ComputationContext() {}

    /**
     * Dispatches a computation request using the active context on the current thread
     * when {@code simulate} matches, or opens a fresh nested frame otherwise.
     */
    public static long request(IOpticalComputationProvider provider, long cwu, boolean simulate) {
        if (cwu <= 0) return 0;
        var pool = pool();
        var active = pool.active;
        if (active != null && active.simulate == simulate) {
            return provider.requestCWU(cwu, simulate, active);
        }
        var ctx = pool.push(simulate);
        try {
            return provider.requestCWU(cwu, simulate, ctx);
        } finally {
            pool.pop(ctx);
        }
    }

    /**
     * Opens an isolated simulation frame shared across multiple read-only queries.
     * Must be paired with {@link #closeSimulation(ComputationContext)} in a {@code finally} block.
     */
    public static ComputationContext openSimulation() {
        return pool().push(true);
    }

    /** Closes a simulation frame opened by {@link #openSimulation()}. */
    public static void closeSimulation(ComputationContext context) {
        pool().pop(context);
    }

    /** Returns the cumulative cycle-hit count seen in this request frame. */
    public int cycleHits() {
        return cycleHits;
    }

    /** Records that traversal hit an active reentrancy guard (cycle) in this frame. */
    public void markCycleHit() {
        cycleHits++;
    }

    /** A zero result caused by a missing or inactive source may change before the tick ends. */
    public void markUnavailable() {
        unavailableSources++;
    }

    /** A change during a real request means its zero result cannot be cached for the tick. */
    public int blockedPaths() {
        return cycleHits + unavailableSources;
    }

    /** Returns whether {@code aggregator} already yielded zero CWU in this simulation. */
    public boolean isSimulatedSaturated(Object aggregator) {
        return !simulatedSaturated.isEmpty() && simulatedSaturated.contains(aggregator);
    }

    /** Marks {@code aggregator} as exhausted for the remainder of this simulation. */
    public void markSimulatedSaturated(Object aggregator) {
        simulatedSaturated.add(aggregator);
    }

    /**
     * Simulates allocating up to {@code requested} CWU from {@code provider} given its live
     * remaining capacity {@code available}, tracking prior deductions in this simulation.
     */
    public long simulateAllocate(Object provider, long available, long requested) {
        if (requested <= 0 || available <= 0) return 0;
        if (firstProvider == null) {
            long granted = Math.min(requested, available);
            firstProvider = provider;
            firstAllocated = granted;
            return granted;
        }
        if (firstProvider == provider) {
            long remaining = available - firstAllocated;
            if (remaining <= 0) return 0;
            long granted = Math.min(requested, remaining);
            firstAllocated += granted;
            return granted;
        }
        long used = simulatedAllocated.isEmpty() ? 0 : simulatedAllocated.getLong(provider);
        long remaining = available - used;
        if (remaining <= 0) return 0;
        long granted = Math.min(requested, remaining);
        simulatedAllocated.put(provider, used + granted);
        return granted;
    }

    private void reset(boolean simulate, ComputationContext previous) {
        this.simulate = simulate;
        this.cycleHits = 0;
        this.unavailableSources = 0;
        this.previous = previous;
    }

    private void clear() {
        firstProvider = null;
        firstAllocated = 0;
        if (!simulatedAllocated.isEmpty()) simulatedAllocated.clear();
        if (!simulatedSaturated.isEmpty()) simulatedSaturated.clear();
        cycleHits = 0;
        previous = null;
    }

    private static Pool pool() {
        var p = last;
        if (p != null && p.owner == Thread.currentThread()) return p;
        p = POOL.get();
        last = p;
        return p;
    }

    private static final class Pool {

        private final Thread owner = Thread.currentThread();
        private ComputationContext[] stack = new ComputationContext[4];
        private int depth;
        private ComputationContext active;

        ComputationContext push(boolean simulate) {
            int d = depth;
            if (d == stack.length) stack = Arrays.copyOf(stack, d << 1);
            var ctx = stack[d];
            if (ctx == null) {
                ctx = new ComputationContext();
                stack[d] = ctx;
            }
            ctx.reset(simulate, active);
            active = ctx;
            depth = d + 1;
            return ctx;
        }

        void pop(ComputationContext ctx) {
            depth--;
            active = ctx.previous;
            ctx.clear();
        }
    }
}
