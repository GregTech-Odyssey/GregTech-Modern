package com.gregtechceu.gtceu.integration.map.cache;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.worldgen.ores.GeneratedVeinMetadata;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.ChunkPos;

import lombok.Getter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicInteger;

public class DimensionCache {

    @Getter
    private final ConcurrentMap<GridPos, GridCache> cache = new ConcurrentHashMap<>();
    // 服务端按来源分桶，查询按中心过滤。记录实际最大跨格距离，兼容生成后修改偏移配置的存档。
    private final AtomicInteger maxGridOffset = new AtomicInteger();
    public volatile boolean dirty;

    private void trackOffset(GridPos grid, BlockPos center) {
        int offset = Math.max(Math.abs(GridPos.blockToGridCoords(center.getX()) - grid.x),
                Math.abs(GridPos.blockToGridCoords(center.getZ()) - grid.z));
        if (offset > maxGridOffset.get()) maxGridOffset.accumulateAndGet(offset, Math::max);
    }

    public boolean addVein(int gridX, int gridZ, GeneratedVeinMetadata vein) {
        var grid = new GridPos(gridX, gridZ);
        trackOffset(grid, vein.center());
        boolean added = cache.computeIfAbsent(grid, k -> new GridCache()).addVein(vein);
        if (added) dirty = true;
        return added;
    }

    public CompoundTag toNBT(boolean isClient) {
        return toNBT(new CompoundTag(), isClient);
    }

    public CompoundTag toNBT(CompoundTag nbt, boolean isClient) {
        for (Map.Entry<GridPos, GridCache> entry : cache.entrySet()) {
            GridPos key = entry.getKey();
            nbt.put(key.x + "," + key.z, entry.getValue().toNBT(isClient));
        }
        return nbt;
    }

    public void fromNBT(CompoundTag tag, boolean isClient) {
        int skipped = 0;
        var codec = isClient ? GeneratedVeinMetadata.CLIENT_CODEC : GeneratedVeinMetadata.CODEC;
        for (String gridPos : tag.getAllKeys()) {
            for (Tag entry : tag.getList(gridPos, Tag.TAG_COMPOUND)) {
                var result = codec.parse(NbtOps.INSTANCE, entry);
                var vein = isClient ? result.result().orElse(null) : result.getOrThrow(false, GTCEu.LOGGER::error);
                if (vein == null) {
                    skipped++;
                    continue;
                }
                // 旧存档的桶名可能来自不同的网格尺寸，按当前配置从矿脉记录还原。
                var key = isClient ? new GridPos(vein.center()) : new GridPos(vein.originChunk());
                if (!isClient) trackOffset(key, vein.center());
                var grid = cache.computeIfAbsent(key, k -> new GridCache());
                if (isClient && vein.depleted()) grid.getVeins().remove(vein);
                grid.addVein(vein);
            }
        }
        if (skipped > 0) GTCEu.LOGGER.warn("Skipped {} invalid ore veins in client map cache", skipped);
    }

    public List<GeneratedVeinMetadata> getNearbyVeins(BlockPos pos, int blockRadius) {
        return getVeinsInBounds(pos.offset(-blockRadius, 0, -blockRadius), pos.offset(blockRadius, 0, blockRadius));
    }

    public List<GeneratedVeinMetadata> getVeinsInBounds(BlockPos topLeftBlock, BlockPos bottomRightBlock) {
        GridPos topLeft = new GridPos(topLeftBlock);
        GridPos bottomRight = new GridPos(bottomRightBlock);
        int offset = maxGridOffset.get();
        var found = new ArrayList<GeneratedVeinMetadata>();
        var grid = new GridPos(0, 0);
        for (grid.x = topLeft.x - offset; grid.x <= bottomRight.x + offset; grid.x++) {
            for (grid.z = topLeft.z - offset; grid.z <= bottomRight.z + offset; grid.z++) {
                var c = cache.get(grid);
                if (c == null) continue;
                for (var vein : c.getVeins()) {
                    var center = vein.center();
                    if (center.getX() >= topLeftBlock.getX() && center.getX() <= bottomRightBlock.getX() &&
                            center.getZ() >= topLeftBlock.getZ() && center.getZ() <= bottomRightBlock.getZ()) {
                        found.add(vein);
                    }
                }
            }
        }
        return found;
    }

    public List<GeneratedVeinMetadata> getVeinsInChunk(ChunkPos pos) {
        GridPos gPos = new GridPos(pos);
        var c = cache.get(gPos);
        if (c == null) return Collections.emptyList();
        return c.getVeinsMatching(vein -> pos.equals(vein.originChunk()));
    }

    public void removeAllInChunk(ChunkPos pos) {
        GridPos gPos = new GridPos(pos);
        var c = cache.get(gPos);
        if (c == null) return;
        c.removeVeinsMatching(vein -> pos.equals(vein.originChunk()));
    }
}
