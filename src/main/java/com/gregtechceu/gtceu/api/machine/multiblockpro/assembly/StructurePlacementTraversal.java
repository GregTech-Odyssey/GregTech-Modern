package com.gregtechceu.gtceu.api.machine.multiblockpro.assembly;

import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureComposition;
import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureSlot;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.StructurePortKey;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.StructureShape;

import org.jetbrains.annotations.Nullable;

abstract class StructurePlacementTraversal<P, G> {

    private final StructureComposition tree;
    private final int[] values;

    StructurePlacementTraversal(StructureComposition tree, int[] values) {
        this.tree = tree;
        this.values = values;
    }

    final void traverse(P root, G geometry) {
        visit(root, 0);
        children(root, geometry, 0);
    }

    private void children(P host, G geometry, int parent) {
        for (int i = 0, count = tree.childCount(parent); i < count; i++) {
            walk(host, port(geometry, tree.port(parent, i)), tree.child(parent, i));
        }
    }

    private void walk(P host, StructureShape.Port hostPort, int node) {
        int option = tree.node(node).option();
        var slot = tree.slot(node);
        if (slot instanceof StructureSlot.PieceSlot pieceSlot) {
            int count = option >= 0 ? values[option] : pieceSlot.min();
            if (count == 0) {
                for (int i = 0, continuations = tree.continuationCount(node); i < continuations; i++) {
                    walk(host, hostPort, tree.continuation(node, i));
                }
                return;
            }
            var geometry = piece(node, pieceSlot.piece());
            var reflexiveOut = pieceSlot.reflexiveOut() == null ? null : port(geometry, pieceSlot.reflexiveOut());
            var reflexiveIn = pieceSlot.reflexiveIn() == null ? null : port(geometry, pieceSlot.reflexiveIn());
            var previous = host;
            var previousPort = hostPort;
            var enterPort = port(geometry, pieceSlot.in());
            P last = null;
            for (int i = 0; i < count; i++) {
                var placement = attach(previous, previousPort, geometry, enterPort);
                if (placement == null) return;
                visit(placement, node);
                last = placement;
                if (reflexiveOut == null || reflexiveIn == null) break;
                previous = placement;
                previousPort = reflexiveOut;
                enterPort = reflexiveIn;
            }
            children(last, geometry, node);
        } else if (slot instanceof StructureSlot.ChoiceSlot) {
            int chosen = option >= 0 ? values[option] : 1;
            if (chosen > 0) walk(host, hostPort, tree.child(node, chosen - 1));
        }
    }

    abstract G piece(int node, StructureShape template);

    abstract StructureShape.Port port(G geometry, StructurePortKey key);

    @Nullable
    abstract P attach(P host, StructureShape.Port hostPort, G geometry, StructureShape.Port in);

    abstract void visit(P placement, int node);
}
