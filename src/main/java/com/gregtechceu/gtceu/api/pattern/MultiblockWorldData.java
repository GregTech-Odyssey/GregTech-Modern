package com.gregtechceu.gtceu.api.pattern;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.utils.PosUtils;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import com.suried.gtoutils.level.LevelStore;
import com.suried.gtoutils.schedule.AsyncScheduler;
import com.suried.gtoutils.schedule.Cadence;
import com.suried.gtoutils.schedule.SchedulerRegistry;
import com.suried.gtoutils.schedule.Task;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2LongOpenHashMap;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MultiblockWorldData {

    private static final Comparator<IMultiController> COMPARATOR = Comparator.comparingInt(c -> -c.checkPriority());

    private static final ExecutorService SERVICE = Executors.newSingleThreadExecutor(AsyncScheduler.threadFactory("Multiblock World Data"));
    private static final AsyncScheduler STRUCTURE_LANE = AsyncScheduler.create("gtceu:structure", SERVICE);
    private static final int SEARCH_PERIOD = 40;
    private static final int FIRST_SEARCH_DELAY = 200;
    private static final LevelStore<MultiblockWorldData> DATA = LevelStore.createWithLevel(MultiblockWorldData::new, MultiblockWorldData::clear);

    public static MultiblockWorldData getOrCreate(ServerLevel serverLevel) {
        return DATA.get(serverLevel);
    }

    @Nullable
    public static MultiblockWorldData get(Level level) {
        return DATA.getIfPresent(level);
    }

    private final Level level;

    public static void execute(Runnable task) {
        SERVICE.execute(task);
    }

    private Task subscription;

    private boolean firstLoad = true;

    private long searchFrom;

    private MultiblockWorldData(Level level) {
        this.level = level;
        firstChunks.defaultReturnValue(FormedCells.NO_CHUNK);
    }

    // 每台机器的区块串成一条链，复检和卸载时坐标可能已经清空，只按实际登记的区块移除。
    // 两张表共用 chunkPosMapping 的锁。只有一个区块时无需维护反向索引。
    private final Long2ObjectOpenHashMap<ChunkMapping> chunkPosMapping = new Long2ObjectOpenHashMap<>();
    private final Reference2LongOpenHashMap<MultiblockState> firstChunks = new Reference2LongOpenHashMap<>();
    private long onlyChunk = FormedCells.NO_CHUNK;
    private final LongOpenHashSet shareds = new LongOpenHashSet();
    private final Set<IMultiController> controllers = ConcurrentHashMap.newKeySet();

    public MultiblockState[] getControllersInChunk(long chunkPos) {
        synchronized (chunkPosMapping) {
            var mapping = chunkPosMapping.get(chunkPos);
            if (mapping == null) return null;
            if (mapping.states == null) {
                if (mapping.second == null) return new MultiblockState[] { mapping.first };
                mapping.expand();
            }
            return mapping.states.keySet().toArray(new MultiblockState[mapping.states.size()]);
        }
    }

    public void addShared(long pos) {
        synchronized (shareds) {
            shareds.add(pos);
        }
    }

    public void removeShared(long pos) {
        synchronized (shareds) {
            shareds.remove(pos);
        }
    }

    public boolean hasShared(long pos) {
        synchronized (shareds) {
            return shareds.contains(pos);
        }
    }

    public void addMapping(MultiblockState state) {
        synchronized (chunkPosMapping) {
            // 子类可以覆写遍历，抛错前登记的区块也必须能完整撤销。
            if (state.getClass() != MultiblockState.class) {
                state.forEachStructurePos(pos -> addToChunk(state, PosUtils.getChunkLong(pos)));
                return;
            }
            var cells = state.mappingCells();
            if (cells == null) {
                state.cache.forEach(pos -> addToChunk(state, PosUtils.getChunkLong(pos)));
                return;
            }
            long single = cells.singleChunk();
            if (single != FormedCells.NO_CHUNK) addToChunk(state, single);
            else cells.forEachChunk(chunk -> addToChunk(state, chunk));
        }
    }

    private void addToChunk(MultiblockState state, long chunk) {
        if (onlyChunk != FormedCells.NO_CHUNK && onlyChunk != chunk) indexFirstChunk();
        var mapping = chunkPosMapping.computeIfAbsent(chunk, key -> new ChunkMapping());
        if (mapping.states != null) {
            if (onlyChunk == chunk) mapping.states.put(state, FormedCells.NO_CHUNK);
            else if (!mapping.states.containsKey(state)) mapping.states.put(state, firstChunks.put(state, chunk));
            return;
        }
        if (mapping.first == state || mapping.second == state) return;
        if (mapping.first == null) {
            if (chunkPosMapping.size() == 1) onlyChunk = chunk;
            mapping.first = state;
            mapping.firstNext = link(state, chunk);
        } else if (mapping.second == null) {
            mapping.second = state;
            mapping.secondNext = link(state, chunk);
        } else {
            mapping.expand();
            mapping.states.put(state, link(state, chunk));
        }
    }

    private void indexFirstChunk() {
        var previous = chunkPosMapping.get(onlyChunk);
        if (previous.states == null) {
            firstChunks.put(previous.first, onlyChunk);
            if (previous.second != null) firstChunks.put(previous.second, onlyChunk);
        } else {
            for (var registered : previous.states.keySet()) firstChunks.put(registered, onlyChunk);
        }
        onlyChunk = FormedCells.NO_CHUNK;
    }

    private long link(MultiblockState state, long chunk) {
        return onlyChunk == chunk ? FormedCells.NO_CHUNK : firstChunks.put(state, chunk);
    }

    public void removeMapping(MultiblockState state) {
        synchronized (chunkPosMapping) {
            if (onlyChunk != FormedCells.NO_CHUNK) {
                var mapping = chunkPosMapping.get(onlyChunk);
                mapping.remove(state);
                if (mapping.isEmpty()) {
                    chunkPosMapping.remove(onlyChunk);
                    onlyChunk = FormedCells.NO_CHUNK;
                }
                return;
            }
            long chunk = firstChunks.removeLong(state);
            while (chunk != FormedCells.NO_CHUNK) {
                var mapping = chunkPosMapping.get(chunk);
                long next = mapping.remove(state);
                if (mapping.isEmpty()) chunkPosMapping.remove(chunk);
                chunk = next;
            }
        }
    }

    // 独占和两个状态共用的区块可以直接存储。查询多个状态时按登记顺序建引用表，保留原有遍历顺序。
    private static final class ChunkMapping {

        private MultiblockState first, second;
        private long firstNext, secondNext;
        private Reference2LongOpenHashMap<MultiblockState> states;

        private void expand() {
            states = new Reference2LongOpenHashMap<>();
            states.put(first, firstNext);
            states.put(second, secondNext);
            first = second = null;
        }

        private long remove(MultiblockState state) {
            if (states != null) return states.removeLong(state);
            if (first == state) {
                long next = firstNext;
                first = second;
                firstNext = secondNext;
                second = null;
                return next;
            }
            if (second != state) return FormedCells.NO_CHUNK;
            second = null;
            return secondNext;
        }

        private boolean isEmpty() {
            return states == null ? first == null : states.isEmpty();
        }
    }

    /**
     * add a async logic runnable
     * 
     * @param controller controller
     */
    public void addAsyncLogic(IMultiController controller) {
        controllers.add(controller);
        if (Task.isActive(subscription)) return;
        var scheduler = SchedulerRegistry.async(level, STRUCTURE_LANE);
        if (firstLoad) searchFrom = scheduler.round() + FIRST_SEARCH_DELAY;
        subscription = scheduler.repeat(Cadence.every(SEARCH_PERIOD), this::searchingTask);
    }

    /**
     * remove async controller
     * 
     * @param controller controller
     */
    public void removeAsyncLogic(IMultiController controller) {
        if (controllers.remove(controller) && controllers.isEmpty()) {
            subscription = Task.cancel(subscription);
        }
    }

    private void searchingTask() {
        if (firstLoad && SchedulerRegistry.async(level, STRUCTURE_LANE).round() < searchFrom) return;
        firstLoad = false;
        var arr = controllers.toArray(new IMultiController[0]);
        Arrays.parallelSort(arr, COMPARATOR);
        for (var controller : arr) {
            if (!GTCEu.canGetServerLevel()) break;
            controller.asyncCheckPattern(this);
        }
    }

    public void clear() {
        firstLoad = true;
        subscription = Task.cancel(subscription);
        controllers.clear();
        synchronized (shareds) {
            shareds.clear();
        }
        synchronized (chunkPosMapping) {
            chunkPosMapping.clear();
            firstChunks.clear();
            onlyChunk = FormedCells.NO_CHUNK;
        }
    }
}
