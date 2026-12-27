package com.gregtechceu.gtceu.api.machine.multiblockpro.assembly;

import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureComposition;
import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureSize;
import com.gregtechceu.gtceu.api.machine.multiblockpro.constraint.StructureConstraints;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.Orientation;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.StructurePortKey;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.StructureShape;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import org.jetbrains.annotations.Nullable;

/** Default dimensions without compiling predicates or expanding pieces into layout cells. */
public final class StructureBounds {

    private StructureBounds() {}

    public static int[] dimensions(StructureShape root, StructureComposition tree, StructureConstraints rules, int[] values, StructureSize size) {
        var projection = new Projection(tree, rules, values, size);
        var geometry = projection.piece(0, root);
        // Centering on the controller only translates the whole assembly, leaving dimensions unchanged.
        projection.traverse(new Pose(geometry, 0, 0, 0, 0), geometry);
        return projection.dimensions();
    }

    private static final class Projection extends StructurePlacementTraversal<Pose, Geometry> {

        private final StructureConstraints rules;
        private final StructureSize size;
        private final Reference2ObjectOpenHashMap<StructureShape, Geometry> pieces;
        private final int[] bounds = { Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE };

        private Projection(StructureComposition tree, StructureConstraints rules, int[] values, StructureSize size) {
            super(tree, values);
            this.rules = rules;
            this.size = size;
            this.pieces = new Reference2ObjectOpenHashMap<>(tree.nodeCount());
        }

        private int[] dimensions() {
            return bounds[0] == Integer.MAX_VALUE ? new int[3] :
                    new int[] { bounds[3] - bounds[0] + 1, bounds[4] - bounds[1] + 1, bounds[5] - bounds[2] + 1 };
        }

        @Override
        Geometry piece(int node, StructureShape template) {
            var geometry = pieces.get(template);
            if (geometry == null) {
                var piece = template.resolve(size);
                geometry = new Geometry(piece, piece.bounds(rules));
                pieces.put(template, geometry);
            }
            return geometry;
        }

        @Override
        StructureShape.Port port(Geometry geometry, StructurePortKey key) {
            return geometry.piece.port(key);
        }

        @Override
        @Nullable
        Pose attach(Pose host, StructureShape.Port hostPort, Geometry geometry, StructureShape.Port in) {
            return Orientation.attach(host.rot, host.x, host.y, host.z, hostPort, geometry, in, Pose.FACTORY);
        }

        @Override
        void visit(Pose pose, int node) {
            var local = pose.geometry.bounds;
            if (local[0] == Integer.MAX_VALUE) return;
            for (int axis = 0; axis < 3; axis++) {
                int offset = axis == 0 ? pose.x : axis == 1 ? pose.y : pose.z;
                int low = offset + Orientation.rotate(pose.rot, axis, local[0], local[1], local[2]);
                int high = offset + Orientation.rotate(pose.rot, axis, local[3], local[4], local[5]);
                bounds[axis] = Math.min(bounds[axis], Math.min(low, high));
                bounds[axis + 3] = Math.max(bounds[axis + 3], Math.max(low, high));
            }
        }
    }

    private record Geometry(StructureShape piece, int[] bounds) {}

    private record Pose(Geometry geometry, int rot, int x, int y, int z) {

        private static final Orientation.PlacementFactory<Geometry, Pose> FACTORY = Pose::new;
    }
}
