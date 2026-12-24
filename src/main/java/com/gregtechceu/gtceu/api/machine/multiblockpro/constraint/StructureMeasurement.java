package com.gregtechceu.gtceu.api.machine.multiblockpro.constraint;

import com.gregtechceu.gtceu.api.machine.multiblockpro.assembly.StructureIssue;
import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureParameterKey;
import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureSize;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.Orientation;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import com.suried.gtoutils.level.LoadedChunks;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiConsumer;
import java.util.function.Predicate;

public final class StructureMeasurement {

    public record Measure(StructureParameterKey key, int direction, StructureCellPredicate until, int min, int max) {}

    private final Measure[] measures;
    private final StructureParameterKey[] keys;
    @Nullable
    private final Predicate<StructureSize> requirement;

    public StructureMeasurement(Measure[] measures, StructureParameterKey[] keys, @Nullable Predicate<StructureSize> requirement) {
        this.measures = measures.clone();
        this.keys = keys.clone();
        this.requirement = requirement;
    }

    @Nullable
    public StructureSize measure(MultiblockState measuring, BlockPos center, Direction front, Direction up, boolean flip,
                                 BiConsumer<BlockPos, StructureIssue> failure) {
        var w = Orientation.world(front, up, flip);
        int[] values = new int[measures.length];
        for (int i = 0; i < measures.length; i++) {
            var measure = measures[i];
            int direction = measure.direction();
            int dx = Orientation.vector(direction, 0) * w.coefficient(0) + Orientation.vector(direction, 1) * w.coefficient(3) + Orientation.vector(direction, 2) * w.coefficient(6);
            int dy = Orientation.vector(direction, 0) * w.coefficient(1) + Orientation.vector(direction, 1) * w.coefficient(4) + Orientation.vector(direction, 2) * w.coefficient(7);
            int dz = Orientation.vector(direction, 0) * w.coefficient(2) + Orientation.vector(direction, 1) * w.coefficient(5) + Orientation.vector(direction, 2) * w.coefficient(8);
            int found = -1;
            BlockPos pos = center;
            for (int step = 1; step <= measure.max(); step++) {
                pos = new BlockPos(center.getX() + dx * step, center.getY() + dy * step, center.getZ() + dz * step);
                measuring.update(pos, measure.until());
                if (measuring.getBlockState() == LoadedChunks.UNLOADED) {
                    failure.accept(pos, StructureIssue.unloaded());
                    return null;
                }
                if (matchesAny(measure.until(), measuring)) {
                    found = step;
                    break;
                }
            }
            if (found < measure.min()) {
                failure.accept(pos, StructureIssue.size(measure.key(), found, measure.min(), measure.max()));
                return null;
            }
            values[i] = found;
        }
        var size = new StructureSize(keys, values);
        if (requirement != null && !requirement.test(size)) {
            failure.accept(center, StructureIssue.sizeCombination());
            return null;
        }
        return size;
    }

    public static boolean matchesAny(StructureCellPredicate edge, MultiblockState measuring) {
        for (var simple : edge.common) {
            if (simple.predicate.test(measuring)) return true;
        }
        for (var simple : edge.limited) {
            if (simple.predicate.test(measuring)) return true;
        }
        return false;
    }
}
