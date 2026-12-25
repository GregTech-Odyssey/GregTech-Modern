package com.gregtechceu.gtceu.api.pattern;

import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblockpro.constraint.StructureCellPredicate;
import com.gregtechceu.gtceu.api.pattern.predicates.PredicateBlocks;

public final class ControllerPredicate extends StructureCellPredicate {

    ControllerPredicate(MachineDefinition definition) {
        super(PredicateBlocks.of(definition.get()));
    }
}
