package com.gregtechceu.gtceu.api.machine.multiblockpro.shape;

import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureSize;
import com.gregtechceu.gtceu.api.machine.multiblockpro.constraint.StructureConstraints;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;

import com.gto.fastcollection.fastutil.OpenCacheHashSet;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

public final class StructureShape {

    private static final int PORT_POINT = 0;
    private static final int PORT_BEFORE = 1;
    private static final int PORT_AFTER = 2;

    final RelativeDirection[] dirs;
    final Reference2ObjectArrayMap<StructurePortKey, Port> ports;
    private final List<String[]> aisles;
    private final List<PortSpec> portSpecs;
    @Nullable
    private final Function<StructureSize, StructureShape> sizer;

    private StructureShape(Function<StructureSize, StructureShape> sizer) {
        this.sizer = sizer;
        this.dirs = new RelativeDirection[0];
        this.aisles = Collections.emptyList();
        this.portSpecs = Collections.emptyList();
        this.ports = new Reference2ObjectArrayMap<>();
    }

    private StructureShape(RelativeDirection[] dirs, List<String[]> aisles, List<PortSpec> portSpecs) {
        this.sizer = null;
        this.dirs = dirs;
        this.aisles = aisles;
        this.portSpecs = portSpecs;
        int[] charVec = Orientation.VEC[dirs[0].ordinal()];
        int[] stringVec = Orientation.VEC[dirs[1].ordinal()];
        int[] aisleVec = Orientation.VEC[dirs[2].ordinal()];
        this.ports = new Reference2ObjectArrayMap<>(portSpecs.size());
        for (var spec : portSpecs) {
            if (ports.put(spec.key, resolve(spec, charVec, stringVec, aisleVec)) != null) throw new IllegalStateException("duplicate port " + spec.key);
        }
    }

    private Port resolve(PortSpec spec, int[] charVec, int[] stringVec, int[] aisleVec) {
        int aisleDir = dirs[2].ordinal();
        return switch (spec.kind) {
            case PORT_BEFORE -> port(spec.key, new int[] { 0, 0, 0 }, Orientation.OPPOSITE[aisleDir]);
            case PORT_AFTER -> {
                int last = aisles.size() - 1;
                yield port(spec.key, new int[] { last * aisleVec[0], last * aisleVec[1], last * aisleVec[2] }, aisleDir);
            }
            default -> {
                var cells = new IntArrayList();
                for (int c = 0; c < aisles.size(); c++) {
                    var aisle = aisles.get(c);
                    for (int b = 0; b < aisle.length; b++) {
                        var row = aisle[b];
                        for (int a = 0; a < row.length(); a++) {
                            if (row.charAt(a) != spec.symbol) continue;
                            cells.add(a * charVec[0] + b * stringVec[0] + c * aisleVec[0]);
                            cells.add(a * charVec[1] + b * stringVec[1] + c * aisleVec[1]);
                            cells.add(a * charVec[2] + b * stringVec[2] + c * aisleVec[2]);
                        }
                    }
                }
                if (cells.isEmpty()) throw new IllegalStateException("port symbol '" + spec.symbol + "' does not appear in the piece");
                yield port(spec.key, cells.toIntArray(), spec.facing == null ? -1 : spec.facing.ordinal());
            }
        };
    }

    private static Port port(StructurePortKey key, int[] cells, int facing) {
        return new Port(key, cells[0], cells[1], cells[2], facing, facing < 0 ? -1 : Orientation.upFor(facing), cells);
    }

    public static Builder start(RelativeDirection charDir, RelativeDirection stringDir, RelativeDirection aisleDir) {
        return new Builder(charDir, stringDir, aisleDir);
    }

    public static StructureShape sized(Function<StructureSize, StructureShape> sizer) {
        return new StructureShape(sizer);
    }

    public boolean isSized() {
        return sizer != null;
    }

    public StructureShape resolve(StructureSize size) {
        if (sizer == null) return this;
        var piece = sizer.apply(size);
        if (piece.sizer != null) throw new IllegalStateException("sized piece must build a plain piece");
        return piece;
    }

    public int[] bounds(StructureConstraints symbols) {
        int[] bounds = { Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE };
        int[] charVec = Orientation.VEC[dirs[0].ordinal()];
        int[] stringVec = Orientation.VEC[dirs[1].ordinal()];
        int[] aisleVec = Orientation.VEC[dirs[2].ordinal()];
        int height = aisles.getFirst().length;
        int width = aisles.getFirst()[0].length();
        for (int c = 0; c < aisles.size(); c++) {
            var aisle = aisles.get(c);
            for (int b = 0; b < height; b++) {
                var row = aisle[b];
                int first = 0;
                while (first < width && !symbols.hasCell(row.charAt(first))) first++;
                if (first == width) continue;
                int last = width - 1;
                while (last > first && !symbols.hasCell(row.charAt(last))) last--;
                // Only the occupied row endpoints can extend its axis-aligned bounds.
                for (int axis = 0; axis < 3; axis++) {
                    int offset = b * stringVec[axis] + c * aisleVec[axis];
                    int low = offset + first * charVec[axis];
                    int high = offset + last * charVec[axis];
                    bounds[axis] = Math.min(bounds[axis], Math.min(low, high));
                    bounds[axis + 3] = Math.max(bounds[axis + 3], Math.max(low, high));
                }
            }
        }
        return bounds;
    }

    public CompiledPiece compile(StructureConstraints symbols) {
        if (sizer != null) throw new IllegalStateException("sized piece must be resolved before compiling");
        int axes = 0;
        for (var dir : dirs) {
            switch (dir) {
                case UP, DOWN -> axes |= 0x1;
                case LEFT, RIGHT -> axes |= 0x2;
                case FRONT, BACK -> axes |= 0x4;
            }
        }
        if (axes != 0x7) throw new IllegalArgumentException("Must have 3 different axes!");
        int height = 0;
        int width = 0;
        for (int c = 0; c < aisles.size(); c++) {
            var aisle = aisles.get(c);
            for (var row : aisle) {
                for (int i = 0; i < row.length(); i++) {
                    char symbol = row.charAt(i);
                    if (symbol != ' ' && !symbols.has(symbol)) throw new IllegalStateException("symbol '" + symbol + "' is not defined in the structure symbols");
                }
            }
            if (aisle.length == 0 || aisle[0].isEmpty()) throw new IllegalArgumentException("Empty pattern for aisle");
            if (c == 0) {
                height = aisle.length;
                width = aisle[0].length();
            }
            if (aisle.length != height) {
                throw new IllegalArgumentException("Expected aisle with height of " + height + ", but was given one with a height of " + aisle.length);
            }
        }
        return new CompiledPiece(this, aisles, symbols.cells(), height, width);
    }

    public Port port(StructurePortKey key) {
        if (sizer != null) throw new IllegalStateException("sized piece has no ports before it is resolved");
        var port = ports.get(key);
        if (port == null) throw new IllegalArgumentException("piece has no port " + key);
        return port;
    }

    public char portSymbol(StructurePortKey key) {
        for (var spec : portSpecs) {
            if (spec.key == key) return spec.symbol;
        }
        return '\0';
    }

    public record Port(StructurePortKey key, int x, int y, int z, int facing, int up, int[] cells) {

        @Override
        public int[] cells() {
            return cells.clone();
        }

        public int coordinate(int cell, int axis) {
            return cells[cell * 3 + axis];
        }

        public int cellCount() {
            return cells.length / 3;
        }
    }

    private record PortSpec(StructurePortKey key, int kind, char symbol, @Nullable RelativeDirection facing) {}

    public static final class Builder {

        private final RelativeDirection[] dirs;
        private final List<String[]> aisles = new ArrayList<>();
        private final List<PortSpec> ports = new ArrayList<>();
        private final OpenCacheHashSet<String> rows = new OpenCacheHashSet<>();

        private Builder(RelativeDirection charDir, RelativeDirection stringDir, RelativeDirection aisleDir) {
            this.dirs = new RelativeDirection[] { charDir, stringDir, aisleDir };
        }

        public Builder aisle(String... aisle) {
            var shared = new String[aisle.length];
            for (int i = 0; i < aisle.length; i++) shared[i] = rows.addOrGet(aisle[i]);
            aisles.add(shared);
            return this;
        }

        public Builder portBefore(StructurePortKey key) {
            ports.add(new PortSpec(key, PORT_BEFORE, '\0', null));
            return this;
        }

        public Builder portAfter(StructurePortKey key) {
            ports.add(new PortSpec(key, PORT_AFTER, '\0', null));
            return this;
        }

        public Builder port(char symbol, StructurePortKey key, RelativeDirection facing) {
            ports.add(new PortSpec(key, PORT_POINT, symbol, facing));
            return this;
        }

        public Builder port(char symbol, StructurePortKey key) {
            ports.add(new PortSpec(key, PORT_POINT, symbol, null));
            return this;
        }

        public StructureShape build() {
            if (aisles.isEmpty()) throw new IllegalStateException("piece has no aisle");
            return new StructureShape(dirs, List.copyOf(aisles), List.copyOf(ports));
        }
    }
}
