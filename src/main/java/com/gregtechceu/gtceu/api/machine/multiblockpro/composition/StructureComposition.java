package com.gregtechceu.gtceu.api.machine.multiblockpro.composition;

import com.gregtechceu.gtceu.api.machine.multiblockpro.connection.StructureConnection;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.StructurePortKey;

import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class StructureComposition {

    public enum Kind {
        ROOT,
        FIXED,
        TOGGLE,
        COUNT,
        CHOICE,
        MACHINES
    }

    public record Node(int parent, Kind kind, int option, @Nullable StructureParameterKey key, int min, int max, int branch, boolean reflexive,
                       int[] children, @Nullable StructureConnection protocol) {

        public Node {
            children = children.clone();
        }

        @Override
        public int[] children() {
            return children.clone();
        }

        public boolean isOptionalModule() {
            return kind == Kind.TOGGLE || kind == Kind.CHOICE && min == 0;
        }
    }

    private final Node[] nodes;
    private final StructureSlot[] slots;
    private final StructurePortKey[][] ports;
    private final int[][] continuations;
    private final int[] sizes;

    public StructureComposition(List<Node> nodes, List<StructureSlot> slots, List<StructurePortKey[]> ports, int[] sizes) {
        this.nodes = nodes.toArray(new Node[0]);
        this.slots = slots.toArray(StructureSlot[]::new);
        this.ports = ports.toArray(StructurePortKey[][]::new);
        this.sizes = sizes.clone();
        this.continuations = new int[this.nodes.length][];
        int[] empty = new int[0];
        for (int node = 0; node < this.nodes.length; node++) {
            var children = this.nodes[node].children;
            int count = 0;
            for (int child : children) {
                if (this.nodes[child].reflexive()) count++;
            }
            var continuation = count == 0 ? empty : new int[count];
            int i = 0;
            for (int child : children) {
                if (this.nodes[child].reflexive()) continuation[i++] = child;
            }
            continuations[node] = continuation;
        }
    }

    public Node[] nodes() {
        return nodes.clone();
    }

    public int nodeCount() {
        return nodes.length;
    }

    public Node node(int index) {
        return nodes[index];
    }

    public StructureSlot slot(int index) {
        return slots[index];
    }

    public int childCount(int node) {
        return nodes[node].children.length;
    }

    public int child(int node, int index) {
        return nodes[node].children[index];
    }

    public StructurePortKey port(int node, int index) {
        return ports[node][index];
    }

    public int continuationCount(int node) {
        return continuations[node].length;
    }

    public int continuation(int node, int index) {
        return continuations[node][index];
    }

    public Node root() {
        return nodes[0];
    }

    public int[] sizes() {
        return sizes.clone();
    }

    public boolean active(int index, int[] values) {
        var node = nodes[index];
        if (node.parent() < 0) return true;
        var parent = nodes[node.parent()];
        if (!active(node.parent(), values)) return false;
        return switch (parent.kind()) {
            case CHOICE -> value(node.parent(), values) == node.branch() + 1;
            case FIXED, TOGGLE, COUNT -> node.reflexive() || value(node.parent(), values) > 0;
            case ROOT, MACHINES -> true;
        };
    }

    public int value(int index, int[] values) {
        var node = nodes[index];
        if (node.option() >= 0 && node.option() < values.length) return values[node.option()];
        return node.kind() == Kind.CHOICE ? 1 : node.min();
    }
}
