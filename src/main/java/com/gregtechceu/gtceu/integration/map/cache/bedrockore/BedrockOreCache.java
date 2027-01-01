package com.gregtechceu.gtceu.integration.map.cache.bedrockore;

import com.gregtechceu.gtceu.api.gui.misc.ProspectorMode;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.integration.map.GroupingMapRenderer;
import com.gregtechceu.gtceu.integration.map.layer.builtin.BedrockOreRenderLayer;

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

public class BedrockOreCache {

    private final NestedMap<ResourceKey<Level>, ChunkPos, ProspectorMode.OreInfo[]> bedrockOreCache = NestedMap.createIdentity(O2OOpenCacheHashMap::new);

    /**
     * Records the bedrock ore vein found in a chunk. A later prospection of the same chunk replaces the cached
     * entry: only the first result used to be kept, which left the map showing the materials an update had since
     * changed.
     */
    public void addBedrockOre(ResourceKey<Level> dim, int chunkX, int chunkZ, ProspectorMode.OreInfo[] ores) {
        if (ores.length == 0) return;
        ChunkPos pos = new ChunkPos(chunkX, chunkZ);
        var previous = bedrockOreCache.get(dim, pos);
        if (previous != null && previous[0].observedAt() > ores[0].observedAt()) return;
        bedrockOreCache.put(dim, pos, ores);
        addMarker(pos, ores, dim);
        // 首次写入或矿物/数值变化时标记待刷新，由客户端 tick 末尾合并刷新地图高亮
        if (previous == null || !sameEntry(previous, ores)) {
            GroupingMapRenderer.markRefreshPending();
        }
    }

    private static boolean sameEntry(ProspectorMode.OreInfo[] a, ProspectorMode.OreInfo[] b) {
        if (a.length != b.length) return false;
        for (int i = 0; i < a.length; i++) {
            if (a[i].material() != b[i].material() || a[i].weight() != b[i].weight() ||
                    a[i].yield() != b[i].yield() || a[i].left() != b[i].left()) {
                return false;
            }
        }
        return true;
    }

    private static void addMarker(ChunkPos pos, ProspectorMode.OreInfo[] ores, ResourceKey<Level> dim) {
        GroupingMapRenderer.getInstance().addMarker(BedrockOreRenderLayer.getName(ores).getString(),
                BedrockOreRenderLayer.getId(ores, pos), dim, pos, ores);
    }

    /**
     * Restores the cached veins, resolving each one's materials from its current definition. Entries that cannot be
     * tied to a currently registered vein are dropped: their materials were derived by an older version and may no
     * longer describe the chunk.
     */
    public void fromNbt(CompoundTag nbt) {
        var bedrockOreList = nbt.getList("bedrock_ore_veins", Tag.TAG_COMPOUND);
        for (int i = 0; i < bedrockOreList.size(); i++) {
            var tag = bedrockOreList.getCompound(i);
            if (!tag.contains("pos", Tag.TAG_LONG) || !tag.contains("yield", Tag.TAG_INT) || !tag.contains("left", Tag.TAG_INT)) continue;
            var dimId = ResourceLocation.tryParse(tag.getString("dim"));
            if (dimId == null || dimId.getPath().isEmpty()) continue;
            var vein = ResourceLocation.tryParse(tag.getString("vein"));
            if (vein == null || vein.getPath().isEmpty()) continue;
            var definition = GTRegistries.BEDROCK_ORE_DEFINITIONS.get(vein);
            if (definition == null) continue;
            ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, dimId);
            ChunkPos pos = new ChunkPos(tag.getLong("pos"));
            var ores = ProspectorMode.OreInfo.entriesOf(definition, vein, tag.getInt("yield"), tag.getInt("left"), tag.getLong("observedAt"));
            if (ores.length == 0) continue;
            bedrockOreCache.put(dim, pos, ores);
            addMarker(pos, ores, dim);
        }
    }

    public CompoundTag toNbt() {
        var result = new CompoundTag();
        var bedrockOreList = new ListTag();
        for (var dimensions : bedrockOreCache.getMap().entrySet()) {
            for (var entry : dimensions.getValue().entrySet()) {
                var ores = entry.getValue();
                if (ores.length == 0) continue;
                CompoundTag tag = new CompoundTag();
                tag.putLong("pos", entry.getKey().toLong());
                tag.putString("dim", dimensions.getKey().location().toString());
                tag.putString("vein", ores[0].vein().toString());
                tag.putInt("yield", ores[0].yield());
                tag.putInt("left", ores[0].left());
                tag.putLong("observedAt", ores[0].observedAt());
                bedrockOreList.add(tag);
            }
        }
        result.put("bedrock_ore_veins", bedrockOreList);
        return result;
    }

    public void clear() {
        bedrockOreCache.clear();
    }
}
