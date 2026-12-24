package com.gregtechceu.gtceu.api.machine.multiblockpro.constraint;

import com.gregtechceu.gtceu.api.machine.multiblockpro.assembly.StructureIssue;
import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureSize;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.CompiledPiece;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.predicates.SimplePredicate;

import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

public final class CompiledConstraints {

    private final Limit[] limits;
    @Nullable
    private final Reference2ObjectOpenHashMap<CompiledPiece, CellMasks> placementMasks;

    public CompiledConstraints(Collection<CountLimit> specs, StructureSize size, Collection<CompiledPiece> pieces) {
        limits = new Limit[specs.size()];
        int index = 0;
        for (var spec : specs) limits[index++] = new Limit(spec.predicates, spec.maximum.applyAsInt(size));
        placementMasks = limits.length == 0 ? null : placementMasks(pieces);
    }

    @Nullable
    public CellMasks masks(CompiledPiece piece) {
        return placementMasks == null ? null : placementMasks.get(piece);
    }

    public int mask(StructureCellPredicate predicate, Reference2IntOpenHashMap<StructureCellPredicate> cache) {
        if (limits.length == 0) return 0;
        int cached = cache.getInt(predicate);
        if (cached != 0 || cache.containsKey(predicate)) return cached;
        int mask = mask(predicate);
        cache.put(predicate, mask);
        return mask;
    }

    private int mask(StructureCellPredicate predicate) {
        int mask = 0;
        for (int i = 0; i < limits.length; i++) {
            for (var simple : limits[i].predicates) {
                if (predicate.common.contains(simple) || predicate.limited.contains(simple)) {
                    mask |= 1 << i;
                    break;
                }
            }
        }
        return mask;
    }

    private Reference2ObjectOpenHashMap<CompiledPiece, CellMasks> placementMasks(Collection<CompiledPiece> pieces) {
        var masks = new Reference2ObjectOpenHashMap<CompiledPiece, CellMasks>();
        for (var piece : pieces) {
            var cells = new int[piece.size()];
            boolean any = false;
            for (int cell = 0; cell < cells.length; cell++) {
                cells[cell] = mask(piece.predicate(cell));
                any |= cells[cell] != 0;
            }
            if (any) masks.put(piece, new CellMasks(cells));
        }
        return masks;
    }

    public boolean countLimits(MultiblockState state, int mask, @Nullable Consumer<StructureIssue> report) {
        var global = state.getGlobalCount();
        for (int i = 0; i < limits.length; i++) {
            if ((mask & 1 << i) == 0) continue;
            var limit = limits[i];
            for (var simple : limit.predicates) {
                if (!simple.predicate.test(state)) continue;
                if (global.mergeInt(simple, 1, Integer::sum) > limit.maximum) {
                    state.setIssue(StructureIssue.tooMany(simple, limit.maximum));
                    if (report == null) return false;
                    report.accept(state.getIssue());
                }
            }
        }
        return true;
    }

    @Nullable
    public StructureIssue globalMinimum(SimplePredicate predicate, int actual) {
        return actual < predicate.minCount ? StructureIssue.tooFew(predicate, predicate.minCount, actual) : null;
    }

    @Nullable
    public StructureIssue layerMinimum(SimplePredicate predicate, int actual) {
        return actual < predicate.minLayerCount ? StructureIssue.tooFewInLayer(predicate, predicate.minLayerCount, actual) : null;
    }

    public record CountLimit(SimplePredicate[] predicates, ToIntFunction<StructureSize> maximum) {}

    public static final class CellMasks {

        private final int[] masks;

        private CellMasks(int[] masks) {
            this.masks = masks;
        }

        public int at(int index) {
            return masks[index];
        }
    }

    private record Limit(SimplePredicate[] predicates, int maximum) {}
}
