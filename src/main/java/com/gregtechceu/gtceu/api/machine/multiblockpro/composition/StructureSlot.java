package com.gregtechceu.gtceu.api.machine.multiblockpro.composition;

import com.gregtechceu.gtceu.api.machine.multiblockpro.connection.StructureConnection;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.StructurePortKey;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.StructureShape;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public abstract sealed class StructureSlot permits StructureSlot.PieceSlot, StructureSlot.ChoiceSlot, StructureSlot.MachineSlot {

    @Nullable
    private StructureParameterKey param;
    final List<Binding> children = new ArrayList<>();

    private StructureSlot() {}

    public static PieceSlot one(StructureShape piece, StructurePortKey in) {
        return new PieceSlot(piece, in, null, null, 1, 1);
    }

    public static PieceSlot optional(StructureShape piece, StructurePortKey in) {
        return new PieceSlot(piece, in, null, null, 0, 1);
    }

    public static PieceSlot chain(StructureShape piece, StructurePortKey in, StructurePortKey reflexiveOut, StructurePortKey reflexiveIn) {
        return new PieceSlot(piece, in, reflexiveOut, reflexiveIn, -1, -1);
    }

    public static MachineSlot machines(StructureConnection protocol) {
        return new MachineSlot(protocol);
    }

    public static ChoiceSlot choice(StructureSlot... options) {
        if (options.length == 0) throw new IllegalArgumentException("choice needs at least one option");
        return new ChoiceSlot(options);
    }

    @Nullable
    public final StructureParameterKey parameter() {
        return param;
    }

    final void parameter(StructureParameterKey parameter) {
        this.param = parameter;
    }

    public final List<Binding> bindings() {
        return List.copyOf(children);
    }

    public abstract void validate();

    public static void attachable(StructureShape.Port port) {
        if (port.cellCount() != 1 || port.facing() < 0) throw new IllegalStateException("port " + port.key() + " attaches a piece and needs exactly one cell and a facing");
    }

    public static void validateBindings(StructureShape template, List<Binding> bindings) {
        for (var binding : bindings) {
            var port = template.port(binding.port());
            if (!(binding.slot() instanceof MachineSlot)) attachable(port);
        }
    }

    public record Binding(StructurePortKey port, StructureSlot slot) {}

    public static final class PieceSlot extends StructureSlot {

        private final StructureShape piece;
        private final StructurePortKey in;
        @Nullable
        private final StructurePortKey reflexiveOut;
        @Nullable
        private final StructurePortKey reflexiveIn;
        private int min;
        private int max;
        private boolean backtrack;

        private PieceSlot(StructureShape piece, StructurePortKey in, @Nullable StructurePortKey reflexiveOut, @Nullable StructurePortKey reflexiveIn, int min, int max) {
            this.piece = piece;
            this.in = in;
            this.reflexiveOut = reflexiveOut;
            this.reflexiveIn = reflexiveIn;
            this.min = min;
            this.max = max;
        }

        public PieceSlot count(StructureParameterKey param) {
            parameter(param);
            return this;
        }

        public PieceSlot count(StructureParameterKey param, int min, int max) {
            if (min < 0 || max < 1 || min > max) throw new IllegalArgumentException("invalid count range " + min + ".." + max);
            parameter(param);
            this.min = min;
            this.max = max;
            return this;
        }

        public PieceSlot backtrack() {
            this.backtrack = true;
            return this;
        }

        public PieceSlot atPort(StructurePortKey port, StructureSlot slot) {
            children.add(new Binding(port, slot));
            return this;
        }

        public StructureShape piece() {
            return piece;
        }

        public StructurePortKey in() {
            return in;
        }

        @Nullable
        public StructurePortKey reflexiveOut() {
            return reflexiveOut;
        }

        @Nullable
        public StructurePortKey reflexiveIn() {
            return reflexiveIn;
        }

        public int min() {
            return min;
        }

        public int max() {
            return max;
        }

        public boolean allowsBacktracking() {
            return backtrack;
        }

        private boolean repeats() {
            return reflexiveOut != null && reflexiveIn != null;
        }

        @Override
        public void validate() {
            if (min < 0) throw new IllegalStateException("chain slot needs count(param, min, max)");
            if (!repeats() && max > 1) throw new IllegalStateException("slot repeating more than once needs reflexive ports");
            if (!piece.isSized()) validatePorts(piece);
        }

        public void validatePorts(StructureShape template) {
            attachable(template.port(in));
            if (repeats()) {
                attachable(template.port(reflexiveOut));
                attachable(template.port(reflexiveIn));
            }
            validateBindings(template, children);
        }
    }

    public static final class MachineSlot extends StructureSlot {

        private final StructureConnection protocol;

        public StructureConnection protocol() {
            return protocol;
        }

        private MachineSlot(StructureConnection protocol) {
            this.protocol = protocol;
        }

        @Override
        public void validate() {
            if (!children.isEmpty()) throw new IllegalStateException("machine slots have no children");
        }
    }

    public static final class ChoiceSlot extends StructureSlot {

        private final StructureSlot[] options;
        private boolean optional;

        public int choiceCount() {
            return options.length;
        }

        public StructureSlot choice(int index) {
            return options[index];
        }

        public boolean isOptional() {
            return optional;
        }

        private ChoiceSlot(StructureSlot[] options) {
            this.options = options;
        }

        public ChoiceSlot optional() {
            this.optional = true;
            return this;
        }

        public ChoiceSlot count(StructureParameterKey param) {
            parameter(param);
            return this;
        }

        @Override
        public void validate() {
            if (!children.isEmpty()) throw new IllegalStateException("attach children to the options of a choice");
        }
    }
}
