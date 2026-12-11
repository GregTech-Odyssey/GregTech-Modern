package com.gregtechceu.gtceu.api.machine.trait;

import com.gregtechceu.gtceu.api.capability.IExhaustSteamContainer;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import appeng.api.stacks.AEFluidKey;

/**
 * 乏气容器：内容物是乏汽流体，以 {@link IExhaustSteamContainer} 能力暴露。
 */
public class ExhaustSteamContainer extends SteamContainer implements IExhaustSteamContainer {

    public ExhaustSteamContainer(MetaMachine machine, long capacity, long maxPressure, IO capabilityIO) {
        this(machine, capacity, maxPressure, maxPressure, capabilityIO);
    }

    public ExhaustSteamContainer(MetaMachine machine, long capacity, long minPressure, long maxPressure,
                                 IO capabilityIO) {
        super(machine, capacity, minPressure, maxPressure, capabilityIO,
                AEFluidKey.of(GTMaterials.ExhaustSteam.getFluid()));
    }
}
