package com.gregtechceu.gtceu.api.misc;

import com.gregtechceu.gtceu.api.capability.ComputationContext;
import com.gregtechceu.gtceu.api.capability.IOpticalComputationProvider;

import java.util.List;

public final class ComputationProviderList implements IOpticalComputationProvider {

    public static final ComputationProviderList EMPTY = new ComputationProviderList();

    public final IOpticalComputationProvider[] providers;

    public ComputationProviderList(List<IOpticalComputationProvider> providers) {
        this.providers = providers.toArray(new IOpticalComputationProvider[0]);
    }

    public ComputationProviderList(IOpticalComputationProvider... providers) {
        this.providers = providers;
    }

    @Override
    public long requestCWU(long cwu, boolean simulate) {
        return ComputationContext.request(this, cwu, simulate);
    }

    @Override
    public long requestCWU(long cwu, boolean simulate, ComputationContext context) {
        if (cwu <= 0 || providers.length == 0) return 0;
        if (providers.length == 1) return providers[0].requestCWU(cwu, simulate, context);
        long result = 0;
        for (IOpticalComputationProvider provider : providers) {
            long remaining = cwu - result;
            long provided = provider.requestCWU(remaining, simulate, context);
            if (provided > 0) {
                if (provided >= remaining) return cwu;
                result += provided;
            }
        }
        return result;
    }

    @Override
    public boolean canBridge() {
        for (IOpticalComputationProvider provider : providers) {
            if (!provider.canBridge()) return false;
        }
        return true;
    }
}
