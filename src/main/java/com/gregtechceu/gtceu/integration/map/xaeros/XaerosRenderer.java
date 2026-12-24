package com.gregtechceu.gtceu.integration.map.xaeros;

import com.gregtechceu.gtceu.api.data.worldgen.ores.GeneratedVeinMetadata;
import com.gregtechceu.gtceu.api.gui.misc.ProspectorMode;
import com.gregtechceu.gtceu.integration.map.GenericMapRenderer;
import com.gregtechceu.gtceu.integration.map.xaeros.minimap.ore.OreVeinElement;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class XaerosRenderer extends GenericMapRenderer {

    private static final ConcurrentHashMap<ResourceKey<Level>, Map<String, OreVeinElement>> oreElements = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<ResourceKey<Level>, Map<ChunkPos, ProspectorMode.FluidInfo>> fluidElements = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<ResourceKey<Level>, Map<ChunkPos, ProspectorMode.OreInfo[]>> bedrockOreElements = new ConcurrentHashMap<>();

    public static Map<String, OreVeinElement> ores(ResourceKey<Level> dim) {
        return oreElements.getOrDefault(dim, Collections.emptyMap());
    }

    public static Map<ChunkPos, ProspectorMode.FluidInfo> fluids(ResourceKey<Level> dim) {
        return fluidElements.getOrDefault(dim, Collections.emptyMap());
    }

    public static Map<ChunkPos, ProspectorMode.OreInfo[]> bedrockOres(ResourceKey<Level> dim) {
        return bedrockOreElements.getOrDefault(dim, Collections.emptyMap());
    }

    public XaerosRenderer() {
        super();
    }

    @Override
    public boolean addMarker(String name, String id, ResourceKey<Level> dim, ChunkPos pos,
                             ProspectorMode.FluidInfo fluid) {
        fluidElements.computeIfAbsent(dim, k -> new ConcurrentHashMap<>()).put(pos, fluid);
        return true;
    }

    @Override
    public boolean addMarker(String name, ResourceKey<Level> dim, GeneratedVeinMetadata vein, String id) {
        oreElements.computeIfAbsent(dim, k -> new ConcurrentHashMap<>()).computeIfAbsent(id, k -> new OreVeinElement(vein, name));
        return true;
    }

    @Override
    public boolean addMarker(String name, String id, ResourceKey<Level> dim, ChunkPos pos,
                             ProspectorMode.OreInfo[] ores) {
        bedrockOreElements.computeIfAbsent(dim, k -> new ConcurrentHashMap<>()).put(pos, ores);
        return true;
    }

    @Override
    public boolean removeMarker(ResourceKey<Level> dim, String id) {
        var markers = oreElements.get(dim);
        return markers != null && markers.remove(id) != null;
    }

    @Override
    public boolean doShowLayer(String name) {
        return XaerosMapPlugin.getOptionValue(name);
    }

    @Override
    public void setLayerActive(String name, boolean active) {
        XaerosMapPlugin.toggleOption(name, active);
    }

    @Override
    public void refreshMarkers() {
        XaerosMapPlugin.requestHighlightRefresh();
    }

    @Override
    public void clear() {
        oreElements.clear();
        fluidElements.clear();
        bedrockOreElements.clear();
        OreVeinSearch.clear();
    }
}
