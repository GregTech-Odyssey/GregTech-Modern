package com.gregtechceu.gtceu.api.capability;

/**
 * Capability for optical computation providers and aggregators.
 * Must be queried from the server tick thread; simulated calls must not mutate live state.
 */
public interface IOpticalComputationProvider {

    /**
     * Requests up to {@code cwu} CWU/t for the current tick.
     * When {@code simulate} is {@code true}, no live allocation or rollover state may be mutated.
     */
    long requestCWU(long cwu, boolean simulate);

    /**
     * Context-aware variant sharing cycle detection and per-simulation state across a traversal.
     * Call {@link ComputationContext#markUnavailable()} for a temporary rejection.
     * Legacy providers do not distinguish a temporary rejection from exhaustion.
     */
    default long requestCWU(long cwu, boolean simulate, ComputationContext context) {
        long provided = requestCWU(cwu, simulate);
        if (!simulate && provided == 0) context.markUnavailable();
        return provided;
    }

    default boolean canBridge() {
        return true;
    }
}
