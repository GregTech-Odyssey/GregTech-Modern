package com.gregtechceu.gtceu.api.machine.multiblockpro.assembly;

import com.gregtechceu.gtceu.api.machine.multiblockpro.StructureDefinition;
import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureComposition;
import com.gregtechceu.gtceu.api.machine.multiblockpro.constraint.StructureCellPredicate;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.CompiledPiece;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.Orientation;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.Placement;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.StructurePortKey;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.StructureShape;
import com.gregtechceu.gtceu.api.pattern.predicates.PredicateDirections;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntComparator;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class StructureLayout {

    public record Cell(int x, int y, int z, StructureCellPredicate predicate, int layer, int node) {}

    private static final int REACH = 2;
    private static final int[] EMPTY_NODES = new int[0];
    private static final int[] PREVIEW_MIRROR = previewMirror();
    private static final double HORIZONTAL_BONUS = 1000;

    private final List<Cell> cells;
    private final LongOpenHashSet positions;
    private final int minX, minY, minZ, maxX, maxY, maxZ;
    private final int[] outward;
    private final RelativeDirection[] required;
    @Nullable
    private final boolean[] excludedNodes;
    @Nullable
    private final boolean[] excluded;
    @Nullable
    private final StructureLayout whole;
    @Nullable
    private final StructureDefinition source;
    @Nullable
    private final int[][] shared;

    private StructureLayout(StructureLayout base, boolean[] nodes) {
        this.shared = base.shared;
        this.whole = base.whole != null ? base.whole : base;
        this.source = base.source;
        this.cells = base.cells;
        this.positions = base.positions;
        this.minX = base.minX;
        this.minY = base.minY;
        this.minZ = base.minZ;
        this.maxX = base.maxX;
        this.maxY = base.maxY;
        this.maxZ = base.maxZ;
        this.outward = base.outward;
        this.required = base.required;
        this.excludedNodes = nodes.clone();
        this.excluded = new boolean[cells.size()];
        for (int i = 0; i < excluded.length; i++) {
            int node = cells.get(i).node;
            excluded[i] = node >= 0 && node < nodes.length && nodes[node];
        }
    }

    public StructureLayout(List<Cell> cells, @Nullable StructureDefinition source) {
        this(cells, source, null);
    }

    public StructureLayout(List<Cell> cells, @Nullable StructureDefinition source, @Nullable int[][] shared) {
        this.shared = shared;
        this.source = source;
        this.whole = null;
        this.excludedNodes = null;
        this.excluded = null;
        this.cells = cells;
        this.positions = new LongOpenHashSet(cells.size());
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (var cell : cells) {
            positions.add(BlockPos.asLong(cell.x, cell.y, cell.z));
            minX = Math.min(minX, cell.x);
            minY = Math.min(minY, cell.y);
            minZ = Math.min(minZ, cell.z);
            maxX = Math.max(maxX, cell.x);
            maxY = Math.max(maxY, cell.y);
            maxZ = Math.max(maxZ, cell.z);
        }
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;
        this.outward = new int[cells.size()];
        this.required = new RelativeDirection[cells.size()];
        for (int i = 0; i < required.length; i++) {
            for (var simple : cells.get(i).predicate().common) {
                if (simple instanceof PredicateDirections directions && directions.getDirections().length > 0) {
                    required[i] = directions.getDirections()[0];
                    break;
                }
            }
        }
        double cx = (minX + maxX) / 2.0, cy = (minY + maxY) / 2.0, cz = (minZ + maxZ) / 2.0;
        for (int i = 0; i < outward.length; i++) {
            var cell = cells.get(i);
            int best = -1;
            double bestDot = Double.NEGATIVE_INFINITY;
            for (int d = 0; d < 6; d++) {
                int direction = d;
                if (positions.contains(BlockPos.asLong(cell.x + Orientation.vector(direction, 0), cell.y + Orientation.vector(direction, 1), cell.z + Orientation.vector(direction, 2)))) continue;
                double dot = Orientation.vector(direction, 0) * (cell.x - cx) + Orientation.vector(direction, 1) * (cell.y - cy) + Orientation.vector(direction, 2) * (cell.z - cz) + (Orientation.vector(direction, 1) == 0 ? HORIZONTAL_BONUS : 0);
                if (dot > bestDot) {
                    bestDot = dot;
                    best = d;
                }
            }
            outward[i] = best;
        }
    }

    public List<Cell> cells() {
        return cells;
    }

    public StructureLayout exclude(boolean[] nodes) {
        for (boolean node : nodes) {
            if (node) return new StructureLayout(this, nodes);
        }
        return whole != null ? whole : this;
    }

    public boolean isExcluded(int index) {
        return excluded != null && excluded[index];
    }

    public boolean[] excludedNodes() {
        return excludedNodes == null ? new boolean[0] : excludedNodes.clone();
    }

    @Nullable
    public StructureDefinition source() {
        return source;
    }

    public int[] sharedNodes(int index) {
        var others = shared == null ? null : shared[index];
        return others == null ? EMPTY_NODES : others;
    }

    public BlockPos previewPos(int index, boolean flip) {
        var cell = cells.get(index);
        if (!flip) return new BlockPos(cell.x, cell.y, cell.z);
        int[] m = PREVIEW_MIRROR;
        return new BlockPos(cell.x * m[0] + cell.y * m[3] + cell.z * m[6], cell.x * m[1] + cell.y * m[4] + cell.z * m[7],
                cell.x * m[2] + cell.y * m[5] + cell.z * m[8]);
    }

    @Nullable
    public Direction outwardPreview(int index, boolean flip) {
        if (!flip) return outwardPreview(index);
        var world = outwardWorld(index, Direction.NORTH, Direction.NORTH, true);
        if (world == null) return null;
        var w = Orientation.world(Direction.NORTH, Direction.NORTH, false);
        int wx = world.getStepX(), wy = world.getStepY(), wz = world.getStepZ();
        return Direction.fromDelta(wx * w.coefficient(0) + wy * w.coefficient(1) + wz * w.coefficient(2), wx * w.coefficient(3) + wy * w.coefficient(4) + wz * w.coefficient(5), wx * w.coefficient(6) + wy * w.coefficient(7) + wz * w.coefficient(8));
    }

    private static int[] previewMirror() {
        var w = Orientation.world(Direction.NORTH, Direction.NORTH, false);
        var f = Orientation.world(Direction.NORTH, Direction.NORTH, true);
        int[] m = new int[9];
        for (int col = 0; col < 3; col++) {
            int fx = f.coefficient(col * 3), fy = f.coefficient(col * 3 + 1), fz = f.coefficient(col * 3 + 2);
            m[col * 3] = fx * w.coefficient(0) + fy * w.coefficient(1) + fz * w.coefficient(2);
            m[col * 3 + 1] = fx * w.coefficient(3) + fy * w.coefficient(4) + fz * w.coefficient(5);
            m[col * 3 + 2] = fx * w.coefficient(6) + fy * w.coefficient(7) + fz * w.coefficient(8);
        }
        return m;
    }

    public int[] nodes() {
        var nodes = new int[cells.size()];
        for (int i = 0; i < nodes.length; i++) nodes[i] = cells.get(i).node;
        return nodes;
    }

    public int[] layers() {
        var layers = new int[cells.size()];
        for (int i = 0; i < layers.length; i++) layers[i] = cells.get(i).layer;
        return layers;
    }

    public List<StructureCellPredicate> predicates() {
        var list = new ArrayList<StructureCellPredicate>(cells.size());
        for (int i = 0; i < cells.size(); i++) list.add(isExcluded(i) ? null : cells.get(i).predicate);
        return list;
    }

    public int width() {
        return maxX - minX + 1;
    }

    public int height() {
        return maxY - minY + 1;
    }

    public int depth() {
        return maxZ - minZ + 1;
    }

    public boolean isOutward(int index) {
        return outward[index] >= 0;
    }

    private boolean isHorizontal(int index) {
        return outward[index] >= 0 && Orientation.vector(outward[index], 1) == 0;
    }

    public IntComparator placementOrder() {
        return (a, b) -> {
            int c = Boolean.compare(!isOutward(a), !isOutward(b));
            if (c != 0) return c;
            c = Boolean.compare(!isHorizontal(a), !isHorizontal(b));
            if (c != 0) return c;
            c = Boolean.compare(cells.get(a).y - minY > REACH, cells.get(b).y - minY > REACH);
            if (c != 0) return c;
            return Integer.compare(distance(cells.get(a)), distance(cells.get(b)));
        };
    }

    private static int distance(Cell cell) {
        return Math.abs(cell.x) + Math.abs(cell.y) + Math.abs(cell.z);
    }

    public BlockPos worldPos(BlockPos controller, int index, Direction front, Direction up, boolean flip) {
        var w = Orientation.world(front, up, flip);
        var cell = cells.get(index);
        return new BlockPos(controller.getX() + cell.x * w.coefficient(0) + cell.y * w.coefficient(3) + cell.z * w.coefficient(6),
                controller.getY() + cell.x * w.coefficient(1) + cell.y * w.coefficient(4) + cell.z * w.coefficient(7),
                controller.getZ() + cell.x * w.coefficient(2) + cell.y * w.coefficient(5) + cell.z * w.coefficient(8));
    }

    public BlockPos.MutableBlockPos worldPos(BlockPos controller, int index, Direction front, Direction up, boolean flip, BlockPos.MutableBlockPos into) {
        var w = Orientation.world(front, up, flip);
        var cell = cells.get(index);
        return into.set(controller.getX() + cell.x * w.coefficient(0) + cell.y * w.coefficient(3) + cell.z * w.coefficient(6),
                controller.getY() + cell.x * w.coefficient(1) + cell.y * w.coefficient(4) + cell.z * w.coefficient(7),
                controller.getZ() + cell.x * w.coefficient(2) + cell.y * w.coefficient(5) + cell.z * w.coefficient(8));
    }

    @Nullable
    public Direction outwardWorld(int index, Direction front, Direction up, boolean flip) {
        if (required[index] != null) return required[index].getRelative(front, up, flip);
        int d = outward[index];
        if (d < 0) return null;
        var w = Orientation.world(front, up, flip);
        int direction = d;
        return Direction.fromDelta(Orientation.vector(direction, 0) * w.coefficient(0) + Orientation.vector(direction, 1) * w.coefficient(3) + Orientation.vector(direction, 2) * w.coefficient(6), Orientation.vector(direction, 0) * w.coefficient(1) + Orientation.vector(direction, 1) * w.coefficient(4) + Orientation.vector(direction, 2) * w.coefficient(7),
                Orientation.vector(direction, 0) * w.coefficient(2) + Orientation.vector(direction, 1) * w.coefficient(5) + Orientation.vector(direction, 2) * w.coefficient(8));
    }

    @Nullable
    public Direction outwardPreview(int index) {
        if (required[index] != null) {
            var world = required[index].getRelative(Direction.NORTH, Direction.NORTH, false);
            var w = Orientation.world(Direction.NORTH, Direction.NORTH, false);
            int wx = world.getStepX(), wy = world.getStepY(), wz = world.getStepZ();
            return Direction.fromDelta(wx * w.coefficient(0) + wy * w.coefficient(1) + wz * w.coefficient(2), wx * w.coefficient(3) + wy * w.coefficient(4) + wz * w.coefficient(5), wx * w.coefficient(6) + wy * w.coefficient(7) + wz * w.coefficient(8));
        }
        int d = outward[index];
        if (d < 0) return null;
        int direction = d;
        return Direction.fromDelta(Orientation.vector(direction, 0), Orientation.vector(direction, 1), Orientation.vector(direction, 2));
    }

    public static StructureLayout project(StructureDefinition source, CompiledStructure compiled, int[] values) {
        var projection = new Projection(source.tree(), compiled, values);
        projection.traverse(Placement.root(compiled.root()), compiled.root());
        var list = new ArrayList<Cell>(projection.predicates.size());
        for (var it = projection.predicates.long2ObjectEntrySet().fastIterator(); it.hasNext();) {
            var entry = it.next();
            long pos = entry.getLongKey();
            list.add(new Cell(BlockPos.getX(pos), BlockPos.getY(pos), BlockPos.getZ(pos), entry.getValue(), projection.layers.get(pos), projection.nodes.get(pos)));
        }
        int[][] shared = null;
        if (!projection.shared.isEmpty()) {
            shared = new int[list.size()][];
            for (int i = 0; i < shared.length; i++) {
                var cell = list.get(i);
                var others = projection.shared.get(BlockPos.asLong(cell.x(), cell.y(), cell.z()));
                if (others != null) shared[i] = others.toIntArray();
            }
        }
        return new StructureLayout(List.copyOf(list), source, shared);
    }

    private static final class Projection extends StructurePlacementTraversal<Placement, CompiledPiece> {

        private final CompiledStructure compiled;
        private final Long2ObjectLinkedOpenHashMap<StructureCellPredicate> predicates = new Long2ObjectLinkedOpenHashMap<>();
        private final Long2IntOpenHashMap layers = new Long2IntOpenHashMap();
        private final Long2IntOpenHashMap nodes = new Long2IntOpenHashMap();
        private final Long2ObjectOpenHashMap<IntArrayList> shared = new Long2ObjectOpenHashMap<>();
        private int nextLayer;

        private Projection(StructureComposition tree, CompiledStructure compiled, int[] values) {
            super(tree, values);
            this.compiled = compiled;
        }

        @Override
        CompiledPiece piece(int node, StructureShape template) {
            return compiled.piece(node);
        }

        @Override
        StructureShape.Port port(CompiledPiece piece, StructurePortKey key) {
            return piece.port(key);
        }

        @Override
        @Nullable
        Placement attach(Placement host, StructureShape.Port hostPort, CompiledPiece piece, StructureShape.Port in) {
            return host.attach(hostPort, piece, in);
        }

        @Override
        void visit(Placement placement, int node) {
            var piece = placement.getPiece();
            int i = 0;
            for (int aisle = 0; aisle < piece.aisleCount(); aisle++) {
                int layer = nextLayer++;
                for (int end = piece.aisleEnd(aisle); i < end; i++) {
                    long pos = BlockPos.asLong(placement.relX(i), placement.relY(i), placement.relZ(i));
                    if (predicates.putIfAbsent(pos, piece.predicate(i)) == null) {
                        layers.put(pos, layer);
                        nodes.put(pos, node);
                    } else if (nodes.get(pos) != node) {
                        var others = shared.computeIfAbsent(pos, k -> new IntArrayList(1));
                        if (!others.contains(node)) others.add(node);
                    }
                }
            }
        }
    }
}
