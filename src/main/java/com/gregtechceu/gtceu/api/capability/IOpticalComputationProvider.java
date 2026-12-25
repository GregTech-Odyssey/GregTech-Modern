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
     * Implementations that do not override this fall back to {@link #requestCWU(long, boolean)}.
     */
    default long requestCWU(long cwu, boolean simulate, ComputationContext context) {
        return requestCWU(cwu, simulate);
    }

    default boolean canBridge() {
        return true;
    }
}
