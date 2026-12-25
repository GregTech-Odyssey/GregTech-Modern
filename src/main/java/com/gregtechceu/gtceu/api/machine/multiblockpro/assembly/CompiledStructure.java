package com.gregtechceu.gtceu.api.machine.multiblockpro.assembly;

import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureComposition;
import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureSize;
import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureSlot;
import com.gregtechceu.gtceu.api.machine.multiblockpro.constraint.CompiledConstraints;
import com.gregtechceu.gtceu.api.machine.multiblockpro.constraint.StructureCellPredicate;
import com.gregtechceu.gtceu.api.machine.multiblockpro.constraint.StructureConstraints;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.CompiledPiece;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.StructureShape;

import it.unimi.dsi.fastutil.objects.Reference2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceLinkedOpenHashSet;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

public final class CompiledStructure {

    private final CompiledPiece root;
    private final CompiledPiece[] pieces;
    private final Collection<StructureCellPredicate> predicates;
    private final CompiledConstraints constraints;

    public CompiledStructure(StructureShape root, StructureComposition composition, StructureConstraints rules, List<StructureSlot.Binding> bindings,
                             List<CompiledConstraints.CountLimit> limits, StructureSize size) {
        var compiled = new Reference2ObjectLinkedOpenHashMap<StructureShape, CompiledPiece>();
        this.root = compile(root, size, rules, compiled);
        if (!this.root.hasController()) throw new IllegalStateException("root piece must contain the controller");
        if (root.isSized()) StructureSlot.validateBindings(this.root.template(), bindings);
        this.pieces = new CompiledPiece[composition.nodeCount()];
        for (int node = 1; node < composition.nodeCount(); node++) {
            if (!(composition.slot(node) instanceof StructureSlot.PieceSlot slot)) continue;
            var piece = compile(slot.piece(), size, rules, compiled);
            pieces[node] = piece;
            if (slot.piece().isSized()) slot.validatePorts(piece.template());
        }
        var all = new ReferenceLinkedOpenHashSet<StructureCellPredicate>();
        for (var piece : compiled.values()) {
            piece.addPredicatesTo(all);
        }
        this.predicates = Collections.unmodifiableSet(all);
        this.constraints = new CompiledConstraints(limits, size, compiled.values());
    }

    public Collection<StructureCellPredicate> predicates() {
        return predicates;
    }

    public CompiledPiece root() {
        return root;
    }

    public CompiledPiece piece(int node) {
        return pieces[node];
    }

    public CompiledConstraints constraints() {
        return constraints;
    }

    private static CompiledPiece compile(StructureShape piece, StructureSize size, StructureConstraints symbols, Reference2ObjectLinkedOpenHashMap<StructureShape, CompiledPiece> compiled) {
        var concrete = compiled.get(piece);
        if (concrete == null) {
            concrete = piece.resolve(size).compile(symbols);
            compiled.put(piece, concrete);
        }
        return concrete;
    }
}
