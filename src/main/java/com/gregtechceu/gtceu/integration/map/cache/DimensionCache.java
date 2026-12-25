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

public class DimensionCache {

    @Getter
    private final ConcurrentMap<GridPos, GridCache> cache = new ConcurrentHashMap<>();
    public boolean dirty;

    public boolean addVein(int gridX, int gridZ, GeneratedVeinMetadata vein) {
        boolean added = cache.computeIfAbsent(new GridPos(gridX, gridZ), k -> new GridCache()).addVein(vein);
        dirty = added || dirty;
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
        for (String gridPos : tag.getAllKeys()) {
            if (isClient) {
                for (Tag entry : tag.getList(gridPos, Tag.TAG_COMPOUND)) {
                    var vein = GeneratedVeinMetadata.CLIENT_CODEC.parse(NbtOps.INSTANCE, entry).result().orElse(null);
                    if (vein == null) {
                        skipped++;
                        continue;
                    }
                    var grid = cache.computeIfAbsent(new GridPos(vein.center()), k -> new GridCache());
                    if (vein.depleted()) grid.getVeins().remove(vein);
                    grid.addVein(vein);
                }
                continue;
            }
            String[] split = gridPos.split(",");
            GridPos key = new GridPos(Integer.parseInt(split[0]), Integer.parseInt(split[1]));
            cache.computeIfAbsent(key, k -> new GridCache()).fromNBT(tag.getList(gridPos, Tag.TAG_COMPOUND), isClient);
        }
        if (skipped > 0) GTCEu.LOGGER.warn("Skipped {} invalid ore veins in client map cache", skipped);
    }

    public List<GeneratedVeinMetadata> getNearbyVeins(BlockPos pos, int blockRadius) {
        return getVeinsInBounds(pos.offset(-blockRadius, 0, -blockRadius), pos.offset(blockRadius, 0, blockRadius));
    }

    public List<GeneratedVeinMetadata> getVeinsInBounds(BlockPos topLeftBlock, BlockPos bottomRightBlock) {
        GridPos topLeft = new GridPos(topLeftBlock);
        GridPos bottomRight = new GridPos(bottomRightBlock);
        List<GeneratedVeinMetadata> found = new ArrayList<>();
        for (int i = topLeft.x; i <= bottomRight.x; i++) {
            for (int j = topLeft.z; j <= bottomRight.z; j++) {
                GridPos curPos = new GridPos(i, j);
                var c = cache.get(curPos);
                if (c != null) {
                    found.addAll(c.getVeinsMatching(vein -> vein.center().getX() >= topLeftBlock.getX() && vein.center().getX() <= bottomRightBlock.getX() && vein.center().getZ() >= topLeftBlock.getZ() && vein.center().getZ() <= bottomRightBlock.getZ()));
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
