package com.gregtechceu.gtceu.api.pattern;

import com.gregtechceu.gtceu.api.block.ActiveBlock;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.multiblockpro.assembly.StructureAssembly;
import com.gregtechceu.gtceu.api.machine.multiblockpro.assembly.StructureIssue;
import com.gregtechceu.gtceu.api.machine.multiblockpro.constraint.StructureCellPredicate;
import com.gregtechceu.gtceu.api.pattern.predicates.SimplePredicate;
import com.gregtechceu.gtceu.api.pattern.util.PatternMatchContext;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import com.suried.gtoutils.level.LoadedChunks;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongConsumer;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;

public class MultiblockState {

    @Getter
    public BlockPos pos;
    public BlockState blockState;
    public BlockEntity tileEntity;
    public boolean tileEntityInitialized;
    @Getter
    public Reference2IntOpenHashMap<SimplePredicate> globalCount = new Reference2IntOpenHashMap<>();
    @Getter
    public Reference2IntOpenHashMap<SimplePredicate> layerCount = new Reference2IntOpenHashMap<>();
    public StructureCellPredicate predicate;
    @Nullable
    private StructureIssue issue;
    @Nullable
    private volatile StructureIssue reported;
    @Nullable
    private volatile StructureAssembly assembly;
    @Getter
    @Setter
    public boolean neededFlip = false;

    @Getter
    public final Level world;
    @Nullable
    public final MultiblockWorldData data;
    public final BlockPos controllerPos;
    public final IMultiController controller;
    // persist
    @Getter
    public final PatternMatchContext matchContext;
    public final LongOpenHashSet cache = new LongOpenHashSet();
    public final LongOpenHashSet sharedCache = new LongOpenHashSet();
    // 匹配途中也会写入候选坐标，只有成功登记后才可在卸载或重查时释放。
    private boolean sharedRegistered;

    private Long2ObjectOpenHashMap<LevelChunk> chunkCache;
    public final LongOpenHashSet blockEntityCache;
    @Nullable
    private volatile FormedCells formed;

    public MultiblockState(IMultiController controller, Level world, BlockPos controllerPos) {
        this.controller = controller;
        this.world = world;
        this.controllerPos = controllerPos;
        this.matchContext = new PatternMatchContext();
        this.chunkCache = new Long2ObjectOpenHashMap<>();
        this.blockEntityCache = new LongOpenHashSet();
        this.data = world instanceof ServerLevel serverLevel ? MultiblockWorldData.getOrCreate(serverLevel) : null;
    }

    private MultiblockState(MultiblockState source) {
        this.world = source.world;
        this.controller = source.controller;
        this.controllerPos = source.controllerPos;
        this.matchContext = new PatternMatchContext();
        this.chunkCache = source.chunkCache;
        this.blockEntityCache = new LongOpenHashSet();
        this.data = source.data;
    }

    public static MultiblockState probe(MultiblockState source) {
        return new MultiblockState(source);
    }

    public void clear() {
        this.formed = null;
        this.assembly = null;
        this.removeShared();
        this.matchContext.reset();
        this.globalCount.clear();
        this.layerCount.clear();
        this.cache.clear();
        this.sharedCache.clear();
        this.blockEntityCache.clear();
    }

    public void clearCache() {
        this.globalCount = new Reference2IntOpenHashMap<>();
        this.layerCount = new Reference2IntOpenHashMap<>();
        this.chunkCache = new Long2ObjectOpenHashMap<>();
        this.predicate = null;
        this.blockState = null;
        this.tileEntity = null;
        this.tileEntityInitialized = false;
    }

    public synchronized void removeShared() {
        if (!sharedRegistered) return;
        sharedCache.forEach(data::removeShared);
        sharedRegistered = false;
    }

    public synchronized void addShared() {
        if (data == null || sharedCache.isEmpty() || controller.self().isRemoved() || controller.getMultiblockState() != this) return;
        sharedCache.forEach(data::addShared);
        sharedRegistered = true;
    }

    public void update(BlockPos posIn, StructureCellPredicate predicate) {
        this.pos = posIn;
        this.blockState = null;
        this.tileEntity = null;
        this.tileEntityInitialized = false;
        this.predicate = predicate;
        this.issue = null;
    }

    public boolean hasIssue() {
        return issue != null;
    }

    @Nullable
    public StructureIssue getIssue() {
        return issue;
    }

    public void setIssue(@Nullable StructureIssue issue) {
        this.issue = issue == null ? null : issue.locate(this);
    }

    @Nullable
    public StructureIssue getReportedIssue() {
        return reported;
    }

    public void report(@Nullable StructureIssue issue) {
        this.reported = issue;
    }

    @Nullable
    public StructureAssembly getAssembly() {
        return assembly;
    }

    public void setAssembly(@Nullable StructureAssembly assembly) {
        this.assembly = assembly;
    }

    public BlockState getBlockState() {
        if (this.blockState == null) {
            this.blockState = blockStateAt(pos);
        }
        return this.blockState;
    }

    public BlockState blockStateAt(BlockPos pos) {
        if (!(world instanceof ServerLevel serverLevel)) return world.getBlockState(pos);
        int chunkX = pos.getX() >> 4, chunkZ = pos.getZ() >> 4;
        long key = ChunkPos.asLong(chunkX, chunkZ);
        var chunk = chunkCache.get(key);
        if (chunk == null) {
            chunk = LoadedChunks.chunk(serverLevel, chunkX, chunkZ);
            if (chunk == null) return LoadedChunks.UNLOADED;
            chunkCache.put(key, chunk);
        }
        return chunk.getBlockState(pos);
    }

    public boolean inStructure(long pos) {
        var cells = formed;
        return cells != null ? cells.contains(pos) : cache.contains(pos);
    }

    public void forEachStructurePos(LongConsumer consumer) {
        var cells = formed;
        if (cells != null) cells.forEach(consumer);
        else cache.forEach(consumer);
    }

    @Nullable
    FormedCells mappingCells() {
        return formed;
    }

    public int getWidth() {
        var cells = formed;
        return cells == null ? 0 : cells.getWidth();
    }

    public int getHeight() {
        var cells = formed;
        return cells == null ? 0 : cells.getHeight();
    }

    public int getDepth() {
        var cells = formed;
        return cells == null ? 0 : cells.getDepth();
    }

    public void freeze() {
        var cells = FormedCells.of(cache);
        if (cells == null) return;
        formed = cells;
        cache.clear();
        cache.trim();
    }

    @Nullable
    public BlockEntity getTileEntity() {
        if (this.tileEntityInitialized) return tileEntity;
        if (getBlockState().hasBlockEntity()) {
            this.tileEntity = LoadedChunks.blockEntity(world, pos);
        } else {
            this.tileEntity = null;
        }
        this.tileEntityInitialized = true;
        return this.tileEntity;
    }

    public void onBlockStateChanged(BlockPos pos, BlockState oldState, BlockState state) {
        if (world instanceof ServerLevel serverLevel) {
            if (pos.equals(controllerPos)) {
                if (!state.is(controller.self().getBlockState().getBlock())) {
                    controller.onStructureInvalid();
                    var mwsd = MultiblockWorldData.getOrCreate(serverLevel);
                    mwsd.removeMapping(this);
                }
            } else {
                if (controller.isFormed()) {
                    if (state.getBlock() instanceof ActiveBlock && oldState.getBlock() == state.getBlock()) {
                        var formedAssembly = assembly;
                        if (formedAssembly != null && formedAssembly.getOrDefault(Predicates.DataKey.ACTIVE_BLOCKS, LongSets.EMPTY_SET).contains(pos.asLong())) {
                            return;
                        }
                    }
                    controller.requestCheck();
                }
            }
        }
    }
}
