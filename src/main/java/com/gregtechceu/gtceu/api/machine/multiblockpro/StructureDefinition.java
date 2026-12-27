package com.gregtechceu.gtceu.api.machine.multiblockpro;

import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblockpro.assembly.CompiledStructure;
import com.gregtechceu.gtceu.api.machine.multiblockpro.assembly.StructureAssembly;
import com.gregtechceu.gtceu.api.machine.multiblockpro.assembly.StructureBounds;
import com.gregtechceu.gtceu.api.machine.multiblockpro.assembly.StructureIssue;
import com.gregtechceu.gtceu.api.machine.multiblockpro.assembly.StructureLayout;
import com.gregtechceu.gtceu.api.machine.multiblockpro.assembly.StructureMatcher;
import com.gregtechceu.gtceu.api.machine.multiblockpro.assembly.StructureSelection;
import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureComposition;
import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureParameterKey;
import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureSize;
import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureSizeControl;
import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureSlot;
import com.gregtechceu.gtceu.api.machine.multiblockpro.connection.StructureConnection;
import com.gregtechceu.gtceu.api.machine.multiblockpro.constraint.CompiledConstraints.CountLimit;
import com.gregtechceu.gtceu.api.machine.multiblockpro.constraint.StructureCellPredicate;
import com.gregtechceu.gtceu.api.machine.multiblockpro.constraint.StructureConstraints;
import com.gregtechceu.gtceu.api.machine.multiblockpro.constraint.StructureMeasurement;
import com.gregtechceu.gtceu.api.machine.multiblockpro.constraint.StructureMeasurement.Measure;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.Orientation;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.StructurePortKey;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.StructureShape;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.predicates.PredicateDirections;
import com.gregtechceu.gtceu.api.pattern.predicates.SimplePredicate;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import com.gregtechceu.gtceu.utils.GTUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import it.unimi.dsi.fastutil.chars.Char2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceLinkedOpenHashSet;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

public final class StructureDefinition {

    private static final StructureSize NO_SIZE = new StructureSize(new StructureParameterKey[0], new int[0]);
    private static final int RESOLVED_LIMIT = 64;
    private static final int[][] MIRRORS = mirrors();
    private static final Direction[] HORIZONTAL_FACINGS = { Direction.SOUTH, Direction.NORTH, Direction.EAST, Direction.WEST };

    private final StructureShape root;
    private final List<StructureSlot.Binding> bindings;
    private final StructureMeasurement measurement;
    private final StructureParameterKey[] measureKeys;
    @Nullable
    private final Predicate<StructureSize> requirement;
    private final boolean perSize;
    private final boolean optionalSlots;
    private final StructureConstraints constraints;
    @Nullable
    private volatile CompiledStructure concreteDefault;
    @Nullable
    private volatile int[] dimensions;
    @Nullable
    private volatile Boolean mirrorSymmetric;
    @Nullable
    private volatile Direction[] freeFacings;
    private final List<CountLimit> limits;
    private final List<Option> options;
    private final List<StructureSizeControl> controls;
    private final StructureComposition tree;
    private Object selectionSchema = new Object();
    private final int optionalModuleCount;
    private final StructureConnection[] protocols;
    private final LinkedHashMap<StructureSize, CompiledStructure> resolved = new LinkedHashMap<>(16, 0.75f, true) {

        @Override
        protected boolean removeEldestEntry(Map.Entry<StructureSize, CompiledStructure> eldest) {
            return size() > RESOLVED_LIMIT;
        }
    };

    private StructureDefinition(Builder builder) {
        if (builder.constraints == null) throw new IllegalStateException("structure needs constraints(...)");
        this.constraints = builder.constraints.copy();
        this.root = builder.root;
        this.bindings = List.copyOf(builder.bindings);
        this.limits = List.copyOf(builder.limits);
        var index = new Index(constraints, builder.measures);
        index.root(root, bindings);
        var measures = new Measure[builder.measures.size()];
        for (int i = 0; i < measures.length; i++) {
            var spec = builder.measures.get(i);
            var until = spec.untilPredicate != null ? spec.untilPredicate : constraints.get(spec.untilSymbol);
            measures[i] = new Measure(spec.param, spec.toward.ordinal(), until, spec.min, spec.max);
        }
        this.measureKeys = new StructureParameterKey[measures.length];
        for (int i = 0; i < measures.length; i++) measureKeys[i] = measures[i].key();
        if (!root.isSized()) StructureSlot.validateBindings(root, bindings);
        if (index.sized && measures.length == 0) throw new IllegalStateException("sized pieces need at least one measure");
        this.options = List.copyOf(index.options);
        this.optionalSlots = index.optional;
        this.controls = controls(builder.controls);
        this.requirement = combine(builder.requirement, controls, measureKeys);
        this.measurement = new StructureMeasurement(measures, measureKeys, requirement);
        var hidden = new boolean[measures.length];
        for (var control : controls) {
            hidden[control.low()] = true;
            hidden[control.high()] = true;
        }
        var sizes = new IntArrayList();
        for (int i = 0; i < measures.length; i++) {
            if (!hidden[i]) sizes.add(i);
        }
        this.tree = new StructureComposition(index.nodes, index.slots, index.childPorts, sizes.toIntArray());
        if (measures.length > 0 && requirement != null && !requirement.test(sizeOf(defaultValues()))) {
            throw new IllegalStateException("default measures violate the structure's size requirements");
        }
        int modules = 0;
        for (var node : index.nodes) {
            if (node.isOptionalModule()) modules++;
        }
        this.optionalModuleCount = modules;
        this.protocols = index.protocols.toArray(new StructureConnection[0]);
        this.perSize = measures.length > 0 && (index.sized || !limits.isEmpty());
    }

    public CompiledStructure concreteDefault() {
        var concrete = concreteDefault;
        if (concrete != null) return concrete;
        synchronized (this) {
            concrete = concreteDefault;
            if (concrete == null) {
                if (perSize) {
                    concrete = forSize(sizeOf(defaultValues()));
                } else {
                    concrete = new CompiledStructure(root, tree, constraints, bindings, limits, NO_SIZE);
                }
                concreteDefault = concrete;
            }
        }
        return concrete;
    }

    public Collection<StructureCellPredicate> predicates() {
        return concreteDefault().predicates();
    }

    public List<Option> options() {
        return options;
    }

    public StructureComposition tree() {
        return tree;
    }

    public List<StructureSizeControl> controls() {
        return controls;
    }

    private List<StructureSizeControl> controls(List<ControlSpec> specs) {
        var list = new ArrayList<StructureSizeControl>(specs.size());
        for (var spec : specs) {
            int low = measureIndex(spec.low()), high = measureIndex(spec.high());
            list.add(new StructureSizeControl(spec.key(), spec.kind(), low, high, spec.bias(), spec.min(), spec.max(), options.get(low), options.get(high)));
        }
        return List.copyOf(list);
    }

    private int measureIndex(StructureParameterKey key) {
        for (int i = 0; i < measureKeys.length; i++) {
            if (measureKeys[i] == key) return i;
        }
        throw new IllegalStateException("size control refers to an unmeasured key: " + key);
    }

    @Nullable
    private static Predicate<StructureSize> combine(@Nullable Predicate<StructureSize> requirement, List<StructureSizeControl> controls, StructureParameterKey[] keys) {
        var spans = controls.stream().filter(StructureSizeControl::spans).toArray(StructureSizeControl[]::new);
        if (spans.length == 0) return requirement;
        return size -> {
            for (var control : spans) {
                if (!control.accepts(size.get(keys[control.low()]), size.get(keys[control.high()]))) return false;
            }
            return requirement == null || requirement.test(size);
        };
    }

    public int optionalModuleCount() {
        return optionalModuleCount;
    }

    public int[] defaultValues() {
        var values = new int[options.size()];
        fillDefaultValues(values);
        return values;
    }

    public void fillDefaultValues(int[] values) {
        for (int i = 0, size = options.size(); i < size; i++) values[i] = options.get(i).defaultValue();
    }

    public int[] minimumValues() {
        var values = new int[options.size()];
        for (int i = 0; i < values.length; i++) values[i] = options.get(i).min();
        return values;
    }

    public int[] valuesOf(StructureAssembly assembly) {
        var selection = selectionOf(assembly);
        return selection == null ? defaultValues() : selection.values();
    }

    @Nullable
    public StructureSelection selectionOf(StructureAssembly assembly) {
        var selection = assembly.selection();
        return selection != null && selection.belongsTo(selectionSchema, options.size()) ? selection : null;
    }

    public boolean accepts(int[] values) {
        if (values.length != options.size()) return false;
        for (int i = 0; i < values.length; i++) {
            var option = options.get(i);
            if (values[i] < option.min() || values[i] > option.max()) return false;
        }
        return requirement == null || requirement.test(sizeOf(values));
    }

    private StructureSize sizeOf(int[] values) {
        var sizes = Arrays.copyOf(values, measureKeys.length);
        return new StructureSize(measureKeys, sizes);
    }

    @Nullable
    public StructureLayout layout(int[] values) {
        if (!accepts(values)) return null;
        values = values.clone();
        var concrete = !hasMeasures() ? concreteDefault() : forSize(sizeOf(values));
        return StructureLayout.project(this, concrete, values);
    }

    public CompiledStructure forSize(StructureSize size) {
        if (!perSize) return concreteDefault();
        synchronized (resolved) {
            var cached = resolved.get(size);
            if (cached != null) return cached;
        }
        var created = new CompiledStructure(root, tree, constraints, bindings, limits, size);
        synchronized (resolved) {
            var cached = resolved.putIfAbsent(size, created);
            return cached != null ? cached : created;
        }
    }

    public static Builder root(StructureShape root) {
        return new Builder(root);
    }

    public static void addWhitelistBlockEntity(Class<?> clazz) {
        StructureMatcher.addWhitelistBlockEntity(clazz);
    }

    public StructureDefinition bind(MultiblockMachineDefinition definition, Object selectionSchema) {
        this.selectionSchema = selectionSchema;
        for (var protocol : protocols) protocol.addHost(definition);
        return this;
    }

    public boolean match(MultiblockState state, boolean save) {
        var controller = state.controller;
        var center = state.controllerPos;
        var up = controller.self().getUpwardsFacing();
        var facings = controller.hasFrontFacing() ? new Direction[] { controller.self().getFrontFacing() } : freeFacings(up);
        boolean allowsFlip = controller.self().allowFlip();
        StructureIssue issue = null;
        int progress = -1;
        for (var facing : facings) {
            for (int f = 0; f < (allowsFlip ? 2 : 1); f++) {
                if (matchAt(state, center, facing, up, f == 1, save)) {
                    if (!save) state.report(null);
                    return true;
                }
                if (state.cache.size() > progress) {
                    progress = state.cache.size();
                    issue = state.getIssue();
                }
            }
        }
        state.setIssue(issue);
        if (!save) state.report(issue);
        return false;
    }

    public Direction[] freeFacings(Direction up) {
        if (up != Direction.NORTH) return HORIZONTAL_FACINGS.clone();
        var result = freeFacings;
        if (result == null) {
            result = computeFreeFacings();
            freeFacings = result;
        }
        return result.clone();
    }

    private Direction[] computeFreeFacings() {
        if (hasMeasures() || optionalSlots || perSize) return HORIZONTAL_FACINGS;
        var values = defaultValues();
        var layout = accepts(values) ? layout(values) : null;
        if (layout == null) return HORIZONTAL_FACINGS;
        var cells = layout.cells();
        for (var cell : cells) {
            if (directional(cell.predicate())) return HORIZONTAL_FACINGS;
        }
        var south = placed(cells, Direction.SOUTH);
        if (sameAs(south, cells, Direction.EAST)) return new Direction[] { Direction.SOUTH };
        if (sameAs(south, cells, Direction.NORTH)) return new Direction[] { Direction.SOUTH, Direction.EAST };
        return HORIZONTAL_FACINGS;
    }

    private static Long2ObjectOpenHashMap<StructureLayout.Cell> placed(List<StructureLayout.Cell> cells, Direction front) {
        var w = Orientation.world(front, Direction.NORTH, false);
        var map = new Long2ObjectOpenHashMap<StructureLayout.Cell>(cells.size());
        for (var cell : cells) map.put(rotated(w, cell), cell);
        return map;
    }

    private static boolean sameAs(Long2ObjectOpenHashMap<StructureLayout.Cell> base, List<StructureLayout.Cell> cells, Direction front) {
        var w = Orientation.world(front, Direction.NORTH, false);
        for (var cell : cells) {
            var other = base.get(rotated(w, cell));
            if (other == null || other.predicate() != cell.predicate()) return false;
        }
        return true;
    }

    private static long rotated(Orientation.Basis w, StructureLayout.Cell cell) {
        return BlockPos.asLong(cell.x() * w.coefficient(0) + cell.y() * w.coefficient(3) + cell.z() * w.coefficient(6), cell.x() * w.coefficient(1) + cell.y() * w.coefficient(4) + cell.z() * w.coefficient(7),
                cell.x() * w.coefficient(2) + cell.y() * w.coefficient(5) + cell.z() * w.coefficient(8));
    }

    private boolean matchAt(MultiblockState state, BlockPos center, Direction front, Direction up, boolean flip, boolean save) {
        boolean result = StructureMatcher.match(this, selectionSchema, state, center, front, up, flip, save);
        if (result && !flip && optionalSlots && fuller(state, center, front, up)) {
            return StructureMatcher.match(this, selectionSchema, state, center, front, up, true, save);
        }
        return result;
    }

    private boolean fuller(MultiblockState state, BlockPos center, Direction front, Direction up) {
        if (mirrorSymmetric()) return false;
        var assembly = state.getAssembly();
        if (assembly == null || assembly.getOptionalMissing() == 0 || !state.controller.self().allowFlip()) return false;
        var probe = MultiblockState.probe(state);
        if (!StructureMatcher.match(this, selectionSchema, probe, center, front, up, true, false)) return false;
        var flipped = probe.getAssembly();
        return flipped != null && flipped.getOptionalFormed() > assembly.getOptionalFormed();
    }

    private int[] dimensions() {
        var result = dimensions;
        if (result == null) {
            var values = defaultValues();
            result = accepts(values) ? StructureBounds.dimensions(root, tree, constraints, values, sizeOf(values)) : new int[3];
            dimensions = result;
        }
        return result;
    }

    public int getWidth() {
        return dimensions()[0];
    }

    public int getHeight() {
        return dimensions()[1];
    }

    public int getDepth() {
        return dimensions()[2];
    }

    private boolean mirrorSymmetric() {
        var result = mirrorSymmetric;
        if (result == null) {
            result = computeMirrorSymmetric();
            mirrorSymmetric = result;
        }
        return result;
    }

    private boolean computeMirrorSymmetric() {
        if (!optionalSlots || perSize) return false;
        var values = defaultValues();
        for (int i = 0; i < tree.nodeCount(); i++) {
            var node = tree.node(i);
            int option = node.option();
            if (option < 0 || option >= values.length) continue;
            if (node.kind() == StructureComposition.Kind.CHOICE && node.max() > 1) return false;
            if (node.isOptionalModule()) values[option] = 1;
        }
        var layout = layout(values);
        if (layout == null) return false;
        var cells = layout.cells();
        var index = new Long2IntOpenHashMap(cells.size());
        index.defaultReturnValue(-1);
        for (int i = 0; i < cells.size(); i++) {
            var cell = cells.get(i);
            if (directional(cell.predicate())) return false;
            index.put(BlockPos.asLong(cell.x(), cell.y(), cell.z()), i);
        }
        for (var m : MIRRORS) {
            for (var cell : cells) {
                int x = m[0] * cell.x() + m[1] * cell.y() + m[2] * cell.z();
                int y = m[3] * cell.x() + m[4] * cell.y() + m[5] * cell.z();
                int z = m[6] * cell.x() + m[7] * cell.y() + m[8] * cell.z();
                int j = index.get(BlockPos.asLong(x, y, z));
                if (j < 0) return false;
                var other = cells.get(j);
                if (other.predicate() != cell.predicate() || other.node() != cell.node()) return false;
            }
        }
        return true;
    }

    private static boolean directional(StructureCellPredicate predicate) {
        if (predicate.direction != GTUtil.NULL_FUNCTION) return true;
        for (var simple : predicate.common) {
            if (simple instanceof PredicateDirections) return true;
        }
        for (var simple : predicate.limited) {
            if (simple instanceof PredicateDirections) return true;
        }
        return false;
    }

    private static int[][] mirrors() {
        List<int[]> mirrors = new ArrayList<>();
        for (var front : Direction.values()) {
            for (var up : Direction.Plane.HORIZONTAL) {
                var plain = Orientation.world(front, up, false);
                var flipped = Orientation.world(front, up, true);
                int[] m = new int[9];
                for (int row = 0; row < 3; row++) {
                    for (int column = 0; column < 3; column++) {
                        m[row * 3 + column] = plain.coefficient(row * 3) * flipped.coefficient(column * 3) + plain.coefficient(row * 3 + 1) * flipped.coefficient(column * 3 + 1) +
                                plain.coefficient(row * 3 + 2) * flipped.coefficient(column * 3 + 2);
                    }
                }
                boolean known = false;
                for (var existing : mirrors) known |= Arrays.equals(existing, m);
                if (!known) mirrors.add(m);
            }
        }
        return mirrors.toArray(int[][]::new);
    }

    public record Option(Kind kind, @Nullable StructureParameterKey key, int min, int max, int defaultValue) {

        public enum Kind {
            SIZE,
            COUNT,
            CHOICE
        }
    }

    public boolean hasMeasures() {
        return measureKeys.length > 0;
    }

    @Nullable
    public StructureSize measure(MultiblockState probe, BlockPos center, Direction front, Direction up, boolean flip,
                                 BiConsumer<BlockPos, StructureIssue> failure) {
        return measurement.measure(probe, center, front, up, flip, failure);
    }

    private static final class Index {

        final StructureConstraints constraints;
        final ArrayList<StructureSlot> slots = new ArrayList<>();
        final ArrayList<StructurePortKey[]> childPorts = new ArrayList<>();
        final ArrayList<StructureComposition.Node> nodes = new ArrayList<>();
        final ArrayList<Option> options = new ArrayList<>();
        final ReferenceLinkedOpenHashSet<StructureConnection> protocols = new ReferenceLinkedOpenHashSet<>();
        final Char2ObjectOpenHashMap<StructureConnection> machineSymbols = new Char2ObjectOpenHashMap<>();
        boolean optional;
        boolean sized;

        Index(StructureConstraints constraints, List<MeasureBuilder> measures) {
            this.constraints = constraints;
            for (var measure : measures) options.add(new Option(Option.Kind.SIZE, measure.param, measure.min, measure.max, measure.preset > 0 ? measure.preset : measure.min));
        }

        void root(StructureShape root, List<StructureSlot.Binding> bindings) {
            sized = root.isSized();
            int index = reserve(null);
            var children = new int[bindings.size()];
            var ports = new StructurePortKey[bindings.size()];
            for (int i = 0; i < children.length; i++) {
                var binding = bindings.get(i);
                ports[i] = binding.port();
                children[i] = visit(index, root, binding.port(), binding.slot(), -1, false);
            }
            finish(index, new StructureComposition.Node(-1, StructureComposition.Kind.ROOT, -1, null, 0, 0, -1, false, children, null), ports);
        }

        private int visit(int parent, StructureShape host, StructurePortKey port, StructureSlot slot, int branch, boolean reflexive) {
            slot.validate();
            if (slot instanceof StructureSlot.PieceSlot pieceSlot) {
                sized |= pieceSlot.piece().isSized();
                int option = -1;
                if (pieceSlot.min() != pieceSlot.max()) {
                    boolean toggle = pieceSlot.min() == 0 && pieceSlot.max() == 1;
                    optional |= toggle;
                    option = options.size();
                    options.add(new Option(Option.Kind.COUNT, slot.parameter(), pieceSlot.min(), pieceSlot.max(),
                            toggle ? 0 : Math.min(pieceSlot.max(), Math.max(pieceSlot.min(), 1))));
                }
                int index = reserve(slot);
                var bindings = pieceSlot.bindings();
                var children = new int[bindings.size()];
                var ports = new StructurePortKey[children.length];
                for (int i = 0; i < children.length; i++) {
                    var child = bindings.get(i);
                    ports[i] = child.port();
                    children[i] = visit(index, pieceSlot.piece(), child.port(), child.slot(), -1, child.port() == pieceSlot.reflexiveOut());
                }
                var kind = pieceSlot.min() == pieceSlot.max() ? StructureComposition.Kind.FIXED :
                        pieceSlot.min() == 0 && pieceSlot.max() == 1 ? StructureComposition.Kind.TOGGLE : StructureComposition.Kind.COUNT;
                finish(index, new StructureComposition.Node(parent, kind, option, slot.parameter(), pieceSlot.min(), pieceSlot.max(), branch, reflexive, children, null),
                        ports);
                return index;
            }
            if (slot instanceof StructureSlot.ChoiceSlot choice) {
                optional |= choice.isOptional();
                int option = options.size();
                int min = choice.isOptional() ? 0 : 1;
                options.add(new Option(Option.Kind.CHOICE, slot.parameter(), min, choice.choiceCount(), min));
                int index = reserve(slot);
                var children = new int[choice.choiceCount()];
                for (int i = 0; i < children.length; i++) children[i] = visit(index, host, port, choice.choice(i), i, false);
                finish(index, new StructureComposition.Node(parent, StructureComposition.Kind.CHOICE, option, slot.parameter(), min, choice.choiceCount(), branch, reflexive, children, null),
                        null);
                return index;
            }
            var machines = (StructureSlot.MachineSlot) slot;
            defineMachinePort(host, port, machines.protocol());
            protocols.add(machines.protocol());
            int index = reserve(slot);
            var children = new int[0];
            finish(index, new StructureComposition.Node(parent, StructureComposition.Kind.MACHINES, -1, null, 0, 0, branch, reflexive, children, machines.protocol()),
                    null);
            return index;
        }

        private int reserve(@Nullable StructureSlot slot) {
            int index = slots.size();
            slots.add(slot);
            childPorts.add(null);
            nodes.add(null);
            return index;
        }

        private void finish(int index, StructureComposition.Node node, StructurePortKey[] ports) {
            nodes.set(index, node);
            childPorts.set(index, ports);
        }

        private void defineMachinePort(StructureShape host, StructurePortKey port, StructureConnection protocol) {
            char symbol = host.portSymbol(port);
            if (symbol == '\0') return;
            var bound = machineSymbols.get(symbol);
            if (bound != null) {
                if (bound != protocol) throw new IllegalStateException("port symbol '" + symbol + "' is used by protocols " + bound + " and " + protocol);
                return;
            }
            if (constraints.has(symbol)) return;
            machineSymbols.put(symbol, protocol);
            constraints.where(symbol, protocol.cell());
        }
    }

    public static final class MeasureBuilder {

        @Nullable
        private StructureParameterKey param;
        @Nullable
        private RelativeDirection toward;
        @Nullable
        private StructureCellPredicate untilPredicate;
        private char untilSymbol;
        private boolean hasUntil;
        private int min = -1;
        private int max = -1;
        private int preset;

        private MeasureBuilder() {}

        public MeasureBuilder param(StructureParameterKey param) {
            this.param = param;
            return this;
        }

        public MeasureBuilder toward(RelativeDirection direction) {
            this.toward = direction;
            return this;
        }

        public MeasureBuilder until(char symbol) {
            this.untilSymbol = symbol;
            this.untilPredicate = null;
            this.hasUntil = true;
            return this;
        }

        public MeasureBuilder until(StructureCellPredicate edge) {
            this.untilPredicate = edge;
            this.hasUntil = true;
            return this;
        }

        public MeasureBuilder range(int min, int max) {
            this.min = min;
            this.max = max;
            return this;
        }

        public MeasureBuilder preset(int value) {
            this.preset = value;
            return this;
        }

        private void validate() {
            if (param == null || toward == null || !hasUntil) throw new IllegalStateException("measure needs param, toward and until");
            if (min < 1 || max < min) throw new IllegalStateException("invalid measure range " + min + ".." + max);
            if (preset != 0 && (preset < min || preset > max)) throw new IllegalStateException("measure preset " + preset + " outside " + min + ".." + max);
        }
    }

    private record ControlSpec(StructureParameterKey key, StructureSizeControl.Kind kind, StructureParameterKey low, StructureParameterKey high, int bias, int min, int max) {}

    public static final class Builder {

        private final StructureShape root;
        private final List<StructureSlot.Binding> bindings = new ArrayList<>();
        private final List<MeasureBuilder> measures = new ArrayList<>();
        private final List<CountLimit> limits = new ArrayList<>();
        private final List<ControlSpec> controls = new ArrayList<>();
        @Nullable
        private StructureConstraints constraints;
        @Nullable
        private Predicate<StructureSize> requirement;

        private Builder(StructureShape root) {
            this.root = root;
        }

        public Builder constraints(StructureConstraints constraints) {
            this.constraints = constraints;
            return this;
        }

        public Builder atPort(StructurePortKey port, StructureSlot slot) {
            bindings.add(new StructureSlot.Binding(port, slot));
            return this;
        }

        public Builder measure(Consumer<MeasureBuilder> spec) {
            var measure = new MeasureBuilder();
            spec.accept(measure);
            measure.validate();
            for (var existing : measures) {
                if (existing.param == measure.param) throw new IllegalStateException("measured twice: " + measure.param);
            }
            measures.add(measure);
            return this;
        }

        public Builder require(Predicate<StructureSize> requirement) {
            this.requirement = requirement;
            return this;
        }

        public Builder span(StructureParameterKey size, StructureParameterKey position, StructureParameterKey low, StructureParameterKey high, int bias, int min, int max) {
            controls.add(new ControlSpec(size, StructureSizeControl.Kind.SPAN, low, high, bias, min, max));
            controls.add(new ControlSpec(position, StructureSizeControl.Kind.POSITION, low, high, bias, min, max));
            return this;
        }

        public Builder symmetric(StructureParameterKey size, StructureParameterKey low, StructureParameterKey high, int bias, int min, int max) {
            controls.add(new ControlSpec(size, StructureSizeControl.Kind.SYMMETRIC, low, high, bias, min, max));
            return this;
        }

        public Builder centered(StructureParameterKey size, StructureParameterKey low, StructureParameterKey high, int bias, int min, int max) {
            controls.add(new ControlSpec(size, StructureSizeControl.Kind.CENTERED, low, high, bias, min, max));
            return this;
        }

        public Builder limit(StructureCellPredicate predicate, ToIntFunction<StructureSize> max) {
            if (limits.size() == Integer.SIZE) throw new IllegalStateException("too many limits");
            var simples = new ArrayList<SimplePredicate>(predicate.common);
            simples.addAll(predicate.limited);
            for (var simple : simples) {
                if (simple.minCount != -1 || simple.maxCount != -1) throw new IllegalArgumentException("limit() predicate must not use setMin/MaxGlobalLimited");
            }
            limits.add(new CountLimit(simples.toArray(SimplePredicate[]::new), max));
            return this;
        }

        public StructureDefinition build() {
            return new StructureDefinition(this);
        }
    }
}
