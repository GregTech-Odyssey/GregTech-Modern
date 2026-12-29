package com.gregtechceu.gtceu.common.pipelike.item;

/**
 * Selects which subset of {@link ItemRoutePath} entries to query from an {@link ItemPipeNet}.
 */
public enum ItemRoutePathSet {

    /**
     * All reachable routes from the entry pipe side.
     */
    FULL,
    /**
     * Only routes that do not traverse any restrictive item pipe.
     */
    NONRESTRICTED,
    /**
     * Only routes that traverse at least one restrictive item pipe.
     */
    RESTRICTED
}
