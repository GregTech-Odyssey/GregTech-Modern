package com.gregtechceu.gtceu.integration.map.cache.fluid;

import com.gregtechceu.gtceu.api.gui.misc.ProspectorMode;
import com.gregtechceu.gtceu.integration.map.GroupingMapRenderer;
import com.gregtechceu.gtceu.integration.map.layer.builtin.FluidRenderLayer;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import com.gto.fastcollection.fastutil.O2OOpenCacheHashMap;
import com.gto.fastcollection.map.NestedMap;

public class FluidCache {

    private final NestedMap<ResourceKey<Level>, ChunkPos, ProspectorMode.FluidInfo> fluidCache = NestedMap.createIdentity(O2OOpenCacheHashMap::new);

    /**
     * Records the fluid vein found in a chunk. A later prospection of the same chunk replaces the cached entry: only
     * the first result used to be kept, which left the map showing a fluid that an update had since changed.
     */
    public void addFluid(ResourceKey<Level> dim, int chunkX, int chunkZ, ProspectorMode.FluidInfo fluid) {
        ChunkPos pos = new ChunkPos(chunkX, chunkZ);
        var previous = fluidCache.get(dim, pos);
        if (previous != null && previous.observedAt() > fluid.observedAt()) return;
        fluidCache.put(dim, pos, fluid);
        addMarker(pos, fluid, dim);
        // 首次写入或流体/数值变化时标记待刷新，由客户端 tick 末尾合并刷新地图高亮
        if (previous == null || previous.fluid() != fluid.fluid() || previous.yield() != fluid.yield() ||
                previous.left() != fluid.left()) {
            GroupingMapRenderer.markRefreshPending();
        }
    }

    private static void addMarker(ChunkPos pos, ProspectorMode.FluidInfo fluid, ResourceKey<Level> dim) {
        GroupingMapRenderer.getInstance().addMarker(FluidRenderLayer.getName(fluid).getString(),
                FluidRenderLayer.getId(fluid, pos), dim, pos, fluid);
    }

    public void fromNbt(CompoundTag nbt) {
        var fluidList = nbt.getList("fluids", Tag.TAG_COMPOUND);
        for (int i = 0; i < fluidList.size(); i++) {
            var tag = fluidList.getCompound(i);
            if (!tag.contains("pos", Tag.TAG_LONG)) continue;
            var dimId = ResourceLocation.tryParse(tag.getString("dim"));
            if (dimId == null || dimId.getPath().isEmpty()) continue;
            var fluid = ProspectorMode.FluidInfo.fromNbt(tag);
            if (fluid == null) continue;
            ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, dimId);
            ChunkPos pos = new ChunkPos(tag.getLong("pos"));
            fluidCache.put(dim, pos, fluid);
            addMarker(pos, fluid, dim);
        }
    }

    public CompoundTag toNbt() {
        var result = new CompoundTag();
        var fluidList = new ListTag();
        for (var dimensions : fluidCache.getMap().entrySet()) {
            for (var entry : dimensions.getValue().entrySet()) {
                CompoundTag tag = entry.getValue().toNbt();
                tag.putLong("pos", entry.getKey().toLong());
                tag.putString("dim", dimensions.getKey().location().toString());
                fluidList.add(tag);
            }
        }
        result.put("fluids", fluidList);
        return result;
    }

    public void clear() {
        fluidCache.clear();
    }
}
