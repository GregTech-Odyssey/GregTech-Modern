package com.gregtechceu.gtceu.integration.map.cache;

import com.gregtechceu.gtceu.api.data.worldgen.GTOreDefinition;
import com.gregtechceu.gtceu.api.data.worldgen.ores.GeneratedVeinMetadata;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public abstract class WorldCache {

    protected final ConcurrentHashMap<ResourceKey<Level>, DimensionCache> cache = new ConcurrentHashMap<>();

    public boolean addVein(ResourceKey<Level> dim, int gridX, int gridZ, GeneratedVeinMetadata vein) {
        return cache.computeIfAbsent(dim, k -> new DimensionCache()).addVein(gridX, gridZ, vein);
    }

    public List<GeneratedVeinMetadata> getNearbyVeins(ResourceKey<Level> dim, BlockPos pos, int blockRadius) {
        var dimension = cache.get(dim);
        return dimension == null ? new ArrayList<>() : dimension.getNearbyVeins(pos, blockRadius);
    }

    public List<GeneratedVeinMetadata> getVeinsInArea(ResourceKey<Level> dim, int[] bounds) {
        var dimension = cache.get(dim);
        if (dimension != null) {
            return dimension.getVeinsInBounds(
                    new BlockPos(bounds[0], 0, bounds[1]),
                    new BlockPos(bounds[0] + bounds[2], 0, bounds[1] + bounds[3]));
        }
        return new ArrayList<>();
    }

    public void clear() {
        cache.clear();
    }

    public void oreVeinDefinitionsChanged(Map<ResourceLocation, GTOreDefinition> defs) {
        // Existing instances of vein definitions referenced by the cache are now invalid. Repopulate them here.
        for (DimensionCache levelCache : cache.values()) {
            for (GridCache gridCache : levelCache.getCache().values()) {
                gridCache.getVeins().removeIf(vein -> {
                    GTOreDefinition def = defs.get(vein.id());
                    if (def != null) vein.definition(def);
                    return def == null;
                });
            }
        }
    }
}
