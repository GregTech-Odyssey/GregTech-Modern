package com.gregtechceu.gtceu.api.machine.multiblockpro.constraint;

import com.gregtechceu.gtceu.api.pattern.Predicates;
import com.gregtechceu.gtceu.api.pattern.predicates.SimplePredicate;

import net.minecraft.world.level.block.Block;

import it.unimi.dsi.fastutil.chars.Char2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.chars.Char2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class StructureConstraints {

    private static volatile StructureCellPredicate utilityAbilities;

    private final Char2ObjectLinkedOpenHashMap<StructureCellPredicate> predicates;

    private StructureConstraints(Char2ObjectLinkedOpenHashMap<StructureCellPredicate> predicates) {
        this.predicates = predicates;
    }

    public static StructureConstraints create() {
        return new StructureConstraints(new Char2ObjectLinkedOpenHashMap<>());
    }

    public StructureConstraints where(char symbol, StructureCellPredicate predicate) {
        predicates.put(symbol, predicate);
        return this;
    }

    public StructureConstraints wherePart(char symbol, StructureCellPredicate base) {
        return where(symbol, base.or(utilityAbilities()));
    }

    public StructureConstraints wherePart(char symbol, StructureCellPredicate base, StructureCellPredicate exclusions) {
        return where(symbol, base.or(utilityExcluding(utilityAbilities(), exclusions)));
    }

    public StructureConstraints copy() {
        return new StructureConstraints(predicates.clone());
    }

    public boolean has(char symbol) {
        return predicates.containsKey(symbol);
    }

    public boolean hasCell(char symbol) {
        var predicate = predicates.get(symbol);
        return predicate != null && !predicate.isAny();
    }

    public StructureCellPredicate get(char symbol) {
        var predicate = predicates.get(symbol);
        if (predicate == null) throw new IllegalArgumentException("symbol '" + symbol + "' is not defined");
        return predicate;
    }

    public Char2ObjectOpenHashMap<StructureCellPredicate> cells() {
        var cells = new Char2ObjectOpenHashMap<StructureCellPredicate>(predicates.size());
        for (var it = predicates.char2ObjectEntrySet().fastIterator(); it.hasNext();) {
            var entry = it.next();
            var predicate = entry.getValue();
            if (predicate.isAny()) continue;
            cells.put(entry.getCharKey(), predicate.isAir() ? StructureCellPredicate.AIR : predicate.sort());
        }
        return cells;
    }

    private static StructureCellPredicate utilityAbilities() {
        var predicate = utilityAbilities;
        if (predicate == null) {
            synchronized (StructureConstraints.class) {
                predicate = utilityAbilities;
                if (predicate == null) utilityAbilities = predicate = Predicates.utilityAbilities();
            }
        }
        return predicate;
    }

    private static StructureCellPredicate utilityExcluding(StructureCellPredicate utilityAbilities, StructureCellPredicate exclusions) {
        var excludedBlocks = candidateBlocks(exclusions, "wherePart exclusions");
        var allowedUtilities = new StructureCellPredicate();
        for (SimplePredicate predicate : utilityAbilities.common) {
            var candidates = candidateBlocks(predicate, "utility ability");
            var allowed = candidates.stream()
                    .filter(block -> !excludedBlocks.contains(block))
                    .toArray(Block[]::new);
            if (allowed.length > 0) {
                allowedUtilities = allowedUtilities.or(Predicates.blocks(allowed).setPreviewCount(0));
            }
        }
        for (SimplePredicate predicate : utilityAbilities.limited) {
            var candidates = candidateBlocks(predicate, "utility ability");
            if (Collections.disjoint(candidates, excludedBlocks)) {
                allowedUtilities.limited.add(predicate);
            } else if (!excludedBlocks.containsAll(candidates)) {
                throw new IllegalArgumentException(
                        "wherePart exclusions cannot partially exclude a globally limited utility ability");
            }
        }
        return allowedUtilities;
    }

    private static ReferenceOpenHashSet<Block> candidateBlocks(StructureCellPredicate predicate, String description) {
        var blocks = new ReferenceOpenHashSet<Block>();
        for (SimplePredicate simplePredicate : predicate.common) {
            blocks.addAll(candidateBlocks(simplePredicate, description));
        }
        for (SimplePredicate simplePredicate : predicate.limited) {
            blocks.addAll(candidateBlocks(simplePredicate, description));
        }
        if (blocks.isEmpty()) {
            throw new IllegalArgumentException(description + " must provide at least one block candidate");
        }
        return blocks;
    }

    private static List<Block> candidateBlocks(SimplePredicate predicate, String description) {
        if (predicate.candidates == null) {
            throw new IllegalArgumentException(description + " must provide enumerable block candidates");
        }
        var candidates = predicate.candidates.get();
        if (candidates == null) {
            throw new IllegalArgumentException(description + " returned null block candidates");
        }
        return Arrays.asList(candidates);
    }
}
