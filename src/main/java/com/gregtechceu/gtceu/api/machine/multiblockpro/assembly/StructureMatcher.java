package com.gregtechceu.gtceu.api.machine.multiblockpro.assembly;

import com.gregtechceu.gtceu.api.block.ActiveBlock;
import com.gregtechceu.gtceu.api.blockentity.GTBlockEntity;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.machine.multiblockpro.StructureDefinition;
import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureParameterKey;
import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureSize;
import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureSlot;
import com.gregtechceu.gtceu.api.machine.multiblockpro.connection.StructureConnection;
import com.gregtechceu.gtceu.api.machine.multiblockpro.constraint.StructureCellPredicate;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.Orientation;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.Placement;
import com.gregtechceu.gtceu.api.machine.multiblockpro.shape.StructureShape;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.Predicates;
import com.gregtechceu.gtceu.api.pattern.predicates.SimplePredicate;
import com.gregtechceu.gtceu.api.pattern.util.PatternMatchContext;
import com.gregtechceu.gtceu.core.Iblock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import com.gto.datasynclib.datastream.DataComponentKey;
import com.suried.gtoutils.level.LoadedChunks;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Set;

public final class StructureMatcher {

    private static final Set<Class<?>> WHITELIST = new ReferenceOpenHashSet<>();
    private static final ThreadLocal<StructureMatcher> LOCAL = ThreadLocal.withInitial(StructureMatcher::new);
    private static final DataComponentKey<?>[] UNDONE_BY_POSITION = { Predicates.DataKey.ACTIVE_BLOCKS, Predicates.DataKey.RENDER_MASK };
    private static final int CELL_PASS = 0;
    private static final int CELL_FAIL = 1;
    private static final int CELL_ABORT = 2;

    private final ArrayList<Placement> log = new ArrayList<>();
    private final ArrayList<Mark> marks = new ArrayList<>();
    private final Reference2IntOpenHashMap<StructureParameterKey> params = new Reference2IntOpenHashMap<>();
    private int[] values = new int[0];
    private int optionCount;
    private final LongOpenHashSet scratch = new LongOpenHashSet();
    private final ArrayList<StructureConnection> machineProtocols = new ArrayList<>();
    private final ArrayList<MetaMachine> machines = new ArrayList<>();
    private final ArrayList<StructureConnection> portProtocols = new ArrayList<>();
    private final ArrayList<BlockPos> ports = new ArrayList<>();
    private int markDepth;
    private int optionalFormed;
    private int optionalMissing;
    private boolean busy;
    private MultiblockState state;
    private boolean save;
    private boolean checkOverlap;
    private boolean aborted;
    private Orientation.Basis world;
    private int cx, cy, cz;
    @Nullable
    private Long2ObjectOpenHashMap<?> savedPredicates;
    @Nullable
    private StructureIssue deepest;
    private int deepestDepth;
    private int formedWidth;
    private int formedHeight;
    private int formedDepth;
    @Nullable
    private StructureSize measured;
    private CompiledStructure current;
    private StructureDefinition definition;

    private StructureMatcher() {}

    public static void addWhitelistBlockEntity(Class<?> clazz) {
        WHITELIST.add(clazz);
    }

    public static boolean match(StructureDefinition structure, Object selectionSchema, MultiblockState state, BlockPos center, Direction front, Direction up, boolean flip, boolean save) {
        return acquire().matchFacing(structure, selectionSchema, state, center, front, up, flip, save);
    }

    private static StructureMatcher acquire() {
        var matcher = LOCAL.get();
        return matcher.busy ? new StructureMatcher() : matcher;
    }

    private boolean matchFacing(StructureDefinition structure, Object selectionSchema, MultiblockState state, BlockPos center, Direction front, Direction up, boolean flip, boolean save) {
        busy = true;
        try {
            if (structure.hasMeasures()) return matchMeasured(structure, selectionSchema, state, center, front, up, flip, save);
            return matchSingle(structure, structure.concreteDefault(), selectionSchema, state, center, front, up, flip, save);
        } finally {
            busy = false;
            this.state = null;
            this.current = null;
            this.definition = null;
            this.savedPredicates = null;
            this.deepest = null;
            log.clear();
            params.clear();
            machineProtocols.clear();
            machines.clear();
            portProtocols.clear();
            ports.clear();
            for (int i = 0, size = marks.size(); i < size; i++) marks.get(i).clear();
        }
    }

    private boolean matchMeasured(StructureDefinition structure, Object selectionSchema, MultiblockState state, BlockPos center, Direction front, Direction up, boolean flip, boolean save) {
        state.clear();
        var measuring = new MultiblockState(state.controller, state.world, center);
        var size = structure.measure(measuring, center, front, up, flip, (pos, issue) -> {
            state.update(pos, null);
            state.setIssue(issue);
        });
        if (size == null) return false;
        measured = size;
        try {
            return matchSingle(structure, structure.forSize(size), selectionSchema, state, center, front, up, flip, save);
        } finally {
            measured = null;
        }
    }

    private boolean matchSingle(StructureDefinition definition, CompiledStructure structure, Object selectionSchema, MultiblockState state, BlockPos center, Direction front, Direction up, boolean flip, boolean save) {
        state.clear();
        this.state = state;
        this.current = structure;
        this.definition = definition;
        this.save = save;
        this.checkOverlap = definition.tree().childCount(0) > 0;
        this.aborted = false;
        this.world = Orientation.world(front, up, flip);
        this.cx = center.getX();
        this.cy = center.getY();
        this.cz = center.getZ();
        this.deepest = null;
        this.deepestDepth = -1;
        this.markDepth = 0;
        this.optionalFormed = 0;
        this.optionalMissing = 0;
        this.savedPredicates = save ? state.getMatchContext().getPredicates() : null;
        optionCount = definition.options().size();
        if (values.length < optionCount) values = new int[optionCount];
        definition.fillDefaultValues(values);
        var root = Placement.root(structure.root());
        root.toWorld(world, cx, cy, cz);
        if (!test(root, false)) return false;
        log.add(root);
        if (!bindings(root, 0)) {
            if (!aborted && deepest != null) state.setIssue(deepest);
            return false;
        }
        for (var it = state.getGlobalCount().reference2IntEntrySet().fastIterator(); it.hasNext();) {
            var entry = it.next();
            var issue = structure.constraints().globalMinimum(entry.getKey(), entry.getIntValue());
            if (issue != null) {
                state.setIssue(issue);
                return false;
            }
        }
        if (measured != null) {
            for (int i = 0; i < measured.size(); i++) {
                values[i] = measured.value(i);
                params.put(measured.key(i), values[i]);
            }
        }
        calculateDimensions();
        var context = state.getMatchContext();
        var selection = new StructureSelection(selectionSchema, values, optionCount, front, up, flip);
        state.setAssembly(new StructureAssembly(selection, params, optionalFormed, optionalMissing, formedWidth, formedHeight, formedDepth, machineProtocols, machines,
                portProtocols, ports, context.snapshot(), context.getParts()));
        state.setNeededFlip(flip);
        state.setIssue(null);
        return true;
    }

    private void calculateDimensions() {
        if (log.isEmpty()) {
            formedWidth = 0;
            formedHeight = 0;
            formedDepth = 0;
            return;
        }
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (var placement : log) {
            minX = Math.min(minX, placement.getMinX());
            minY = Math.min(minY, placement.getMinY());
            minZ = Math.min(minZ, placement.getMinZ());
            maxX = Math.max(maxX, placement.getMaxX());
            maxY = Math.max(maxY, placement.getMaxY());
            maxZ = Math.max(maxZ, placement.getMaxZ());
        }
        formedWidth = maxX - minX + 1;
        formedHeight = maxY - minY + 1;
        formedDepth = maxZ - minZ + 1;
    }

    private boolean bindings(Placement host, int node) {
        int childCount = definition.tree().childCount(node);
        for (int i = 0; i < childCount; i++) {
            if (!slot(host, host.getPiece().port(definition.tree().port(node, i)), definition.tree().child(node, i))) return false;
        }
        return true;
    }

    private boolean slot(Placement host, StructureShape.Port port, int node) {
        var slot = definition.tree().slot(node);
        if (slot instanceof StructureSlot.PieceSlot pieceSlot) return pieceSlot(host, port, node, pieceSlot);
        if (slot instanceof StructureSlot.MachineSlot machineSlot) return machineSlot(host, port, machineSlot);
        return choiceSlot(host, port, node, (StructureSlot.ChoiceSlot) slot);
    }

    private boolean machineSlot(Placement host, StructureShape.Port port, StructureSlot.MachineSlot slot) {
        for (int i = 0, count = port.cellCount(); i < count; i++) {
            var pos = host.worldPos(port.coordinate(i, 0), port.coordinate(i, 1), port.coordinate(i, 2));
            portProtocols.add(slot.protocol());
            ports.add(pos);
            if (LoadedChunks.blockEntity(state.world, pos) instanceof MetaMachineBlockEntity holder && slot.protocol().accepts(holder.getMetaMachine().getDefinition())) {
                machineProtocols.add(slot.protocol());
                machines.add(holder.getMetaMachine());
            }
        }
        return true;
    }

    private boolean pieceSlot(Placement host, StructureShape.Port port, int node, StructureSlot.PieceSlot slot) {
        int base = markDepth;
        var piece = current.piece(node);
        var in = piece.port(slot.in());
        var reflexiveOut = slot.reflexiveOut() == null ? null : piece.port(slot.reflexiveOut());
        var reflexiveIn = slot.reflexiveIn() == null ? null : piece.port(slot.reflexiveIn());
        Mark[] steps = slot.allowsBacktracking() && definition.tree().childCount(node) > 0 ? new Mark[slot.max()] : null;
        Placement previous = host;
        StructureShape.Port previousPort = port;
        StructureShape.Port enterPort = in;
        int count = 0;
        while (count < slot.max()) {
            var placement = previous.attach(previousPort, piece, enterPort);
            if (placement == null) break;
            placement.toWorld(world, cx, cy, cz);
            var mark = mark(count >= slot.min());
            if (!test(placement, checkOverlap && overlaps(placement))) {
                if (aborted) return fail(base);
                noteFailure();
                rollback(mark, placement);
                break;
            }
            log.add(placement);
            if (steps != null) steps[count] = mark;
            else release(mark);
            count++;
            if (reflexiveOut == null || reflexiveIn == null) break;
            previous = placement;
            previousPort = reflexiveOut;
            enterPort = reflexiveIn;
        }
        if (count < slot.min()) return fail(base);
        if (steps == null && definition.tree().childCount(node) > 0) {
            if (!children(node, count, host, port)) return fail(base);
        } else if (steps != null) {
            while (true) {
                var mark = mark(count > slot.min());
                if (children(node, count, host, port)) {
                    release(mark);
                    break;
                }
                if (aborted) return fail(base);
                noteFailure();
                rollback(mark, null);
                if (count <= slot.min()) return fail(base);
                rollback(steps[--count], null);
            }
        }
        markDepth = base;
        if (slot.min() == 0 && slot.max() == 1) {
            if (count > 0) optionalFormed++;
            else optionalMissing++;
        }
        select(node, slot.parameter(), count);
        return true;
    }

    private boolean children(int node, int count, Placement host, StructureShape.Port port) {
        if (count > 0) return bindings(log.getLast(), node);
        for (int i = 0, continuations = definition.tree().continuationCount(node); i < continuations; i++) {
            if (!slot(host, port, definition.tree().continuation(node, i))) return false;
        }
        return true;
    }

    private boolean choiceSlot(Placement host, StructureShape.Port port, int node, StructureSlot.ChoiceSlot slot) {
        int choices = definition.tree().childCount(node);
        for (int i = 0; i < choices; i++) {
            var mark = mark(slot.isOptional() || i + 1 < choices);
            if (slot(host, port, definition.tree().child(node, i))) {
                release(mark);
                if (slot.isOptional()) optionalFormed++;
                select(node, slot.parameter(), i + 1);
                return true;
            }
            if (aborted) return false;
            noteFailure();
            rollback(mark, null);
        }
        if (!slot.isOptional()) return false;
        optionalMissing++;
        select(node, slot.parameter(), 0);
        return true;
    }

    private void select(int node, @Nullable StructureParameterKey key, int value) {
        int option = definition.tree().node(node).option();
        if (option >= 0) values[option] = value;
        if (key != null) params.put(key, value);
    }

    private boolean fail(int base) {
        markDepth = base;
        return false;
    }

    private boolean overlaps(Placement placement) {
        for (int i = 0, size = log.size(); i < size; i++) {
            if (placement.intersects(log.get(i))) return true;
        }
        return false;
    }

    private boolean test(Placement placement, boolean overlap) {
        var piece = placement.getPiece();
        var layerCount = state.getLayerCount();
        var constraints = current.constraints();
        var masks = constraints.masks(piece);
        int i = 0;
        for (int aisle = 0; aisle < piece.aisleCount(); aisle++) {
            layerCount.clear();
            for (int end = piece.aisleEnd(aisle); i < end; i++) {
                var pos = new BlockPos(placement.worldX(i), placement.worldY(i), placement.worldZ(i));
                if (overlap && claimed(pos.asLong())) {
                    placement.setTested(i);
                    state.update(pos, piece.predicate(i));
                    state.setIssue(StructureIssue.mismatch());
                    return false;
                }
                int result = testCell(state, pos, piece.predicate(i), save);
                if (result != CELL_PASS) {
                    placement.setTested(i + 1);
                    if (result == CELL_ABORT) {
                        aborted = true;
                    } else if (!state.hasIssue()) {
                        state.setIssue(StructureIssue.mismatch());
                    }
                    return false;
                }
                if (masks != null && masks.at(i) != 0 && !constraints.countLimits(state, masks.at(i), null)) {
                    placement.setTested(i + 1);
                    return false;
                }
            }
            if (!layerCount.isEmpty()) {
                for (var it = layerCount.reference2IntEntrySet().fastIterator(); it.hasNext();) {
                    var entry = it.next();
                    var issue = constraints.layerMinimum(entry.getKey(), entry.getIntValue());
                    if (issue != null) {
                        placement.setTested(i);
                        state.setIssue(issue);
                        return false;
                    }
                }
            }
        }
        placement.setTested(i);
        return true;
    }

    private static int testCell(MultiblockState worldState, BlockPos pos, StructureCellPredicate predicate, boolean savePredicate) {
        worldState.update(pos, predicate);
        long posLong = pos.asLong();
        boolean success = predicate.test(worldState);
        if (success && !predicate.testOnly()) {
            var matchContext = worldState.getMatchContext();
            if (savePredicate) {
                matchContext.getPredicates().put(posLong, predicate);
            }
            var block = worldState.getBlockState().getBlock();
            var data = worldState.data;
            if (data != null && !((Iblock) block).gtceu$canMultiShared()) {
                if (data.hasShared(posLong)) {
                    success = false;
                    worldState.setIssue(StructureIssue.shared());
                } else {
                    worldState.sharedCache.add(posLong);
                }
            }
            if (success) {
                if (block instanceof ActiveBlock) {
                    if (!savePredicate)
                        matchContext.getOrCreate(Predicates.DataKey.ACTIVE_BLOCKS, LongOpenHashSet::new).add(posLong);
                } else {
                    var blockentity = worldState.getTileEntity();
                    if (blockentity != null) {
                        if (blockentity instanceof MetaMachineBlockEntity machineBlockEntity) {
                            if (machineBlockEntity.metaMachine instanceof IMultiPart part && part != worldState.controller) {
                                if (!worldState.world.isLoaded(pos)) {
                                    worldState.setIssue(StructureIssue.unloaded());
                                    return CELL_ABORT;
                                }
                                part.addToAssembly(matchContext.getParts());
                            }
                        } else if (!(blockentity instanceof GTBlockEntity) && !WHITELIST.contains(blockentity.getClass())) {
                            worldState.blockEntityCache.add(posLong);
                        }
                    }
                }
            }
        }
        if (success) {
            if (!savePredicate) worldState.cache.add(posLong);
            return CELL_PASS;
        }
        if (worldState.blockState == LoadedChunks.UNLOADED) {
            worldState.setIssue(StructureIssue.unloaded());
        }
        return CELL_FAIL;
    }

    private boolean claimed(long pos) {
        return save ? savedPredicates.containsKey(pos) : state.cache.contains(pos);
    }

    private void noteFailure() {
        if (log.size() >= deepestDepth) {
            deepestDepth = log.size();
            deepest = state.getIssue();
        }
    }

    private Mark mark(boolean values) {
        Mark mark;
        if (markDepth < marks.size()) {
            mark = marks.get(markDepth);
        } else {
            mark = new Mark(markDepth);
            marks.add(mark);
        }
        markDepth++;
        mark.logSize = log.size();
        var global = state.getGlobalCount();
        int size = global.size();
        if (mark.globalKeys.length < size) {
            mark.globalKeys = new SimplePredicate[size + 8];
            mark.globalValues = new int[size + 8];
        }
        int i = 0;
        for (var it = global.reference2IntEntrySet().fastIterator(); it.hasNext();) {
            var entry = it.next();
            mark.globalKeys[i] = entry.getKey();
            mark.globalValues[i++] = entry.getIntValue();
        }
        mark.globalCount = size;
        mark.params.clear();
        if (!params.isEmpty()) mark.params.putAll(params);
        if (mark.values.length < optionCount) mark.values = new int[optionCount];
        System.arraycopy(this.values, 0, mark.values, 0, optionCount);
        state.getMatchContext().save(mark.context, values, UNDONE_BY_POSITION);
        mark.optionalFormed = optionalFormed;
        mark.optionalMissing = optionalMissing;
        mark.machineCount = machines.size();
        mark.portCount = ports.size();
        return mark;
    }

    private void release(Mark mark) {
        markDepth = mark.index;
    }

    private void rollback(Mark mark, @Nullable Placement partial) {
        if (partial != null) undo(partial);
        for (int i = log.size() - 1; i >= mark.logSize; i--) {
            undo(log.remove(i));
        }
        var global = state.getGlobalCount();
        global.clear();
        for (int i = 0; i < mark.globalCount; i++) {
            global.put(mark.globalKeys[i], mark.globalValues[i]);
        }
        params.clear();
        params.putAll(mark.params);
        System.arraycopy(mark.values, 0, values, 0, optionCount);
        state.getMatchContext().restore(mark.context);
        optionalFormed = mark.optionalFormed;
        optionalMissing = mark.optionalMissing;
        for (int i = machines.size() - 1; i >= mark.machineCount; i--) {
            machines.remove(i);
            machineProtocols.remove(i);
        }
        for (int i = ports.size() - 1; i >= mark.portCount; i--) {
            ports.remove(i);
            portProtocols.remove(i);
        }
        release(mark);
    }

    private void undo(Placement placement) {
        int tested = placement.getTested();
        if (tested == 0) return;
        var context = state.getMatchContext();
        LongSet active = context.containsKey(Predicates.DataKey.ACTIVE_BLOCKS) ? context.get(Predicates.DataKey.ACTIVE_BLOCKS) : null;
        LongSet mask = context.containsKey(Predicates.DataKey.RENDER_MASK) ? context.get(Predicates.DataKey.RENDER_MASK) : null;
        var parts = context.getParts();
        boolean hasParts = !parts.isEmpty();
        if (hasParts) scratch.clear();
        for (int i = 0; i < tested; i++) {
            long pos = BlockPos.asLong(placement.worldX(i), placement.worldY(i), placement.worldZ(i));
            if (save) savedPredicates.remove(pos);
            else state.cache.remove(pos);
            state.sharedCache.remove(pos);
            state.blockEntityCache.remove(pos);
            if (active != null) active.remove(pos);
            if (mask != null) mask.remove(pos);
            if (hasParts) scratch.add(pos);
        }
        if (hasParts) parts.removeIf(part -> scratch.contains(part.self().getPos().asLong()));
    }

    private static final class Mark {

        final int index;
        final Reference2IntOpenHashMap<StructureParameterKey> params = new Reference2IntOpenHashMap<>();
        final PatternMatchContext.Checkpoint context = new PatternMatchContext.Checkpoint();
        int[] values = new int[0];
        SimplePredicate[] globalKeys = new SimplePredicate[8];
        int[] globalValues = new int[8];
        int globalCount;
        int optionalFormed;
        int optionalMissing;
        int machineCount;
        int portCount;
        int logSize;

        Mark(int index) {
            this.index = index;
        }

        void clear() {
            context.clear();
            params.clear();
            Arrays.fill(globalKeys, null);
            globalCount = 0;
        }
    }
}
