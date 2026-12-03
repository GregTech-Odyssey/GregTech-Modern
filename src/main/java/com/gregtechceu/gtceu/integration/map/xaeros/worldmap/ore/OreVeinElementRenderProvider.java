package com.gregtechceu.gtceu.integration.map.xaeros.worldmap.ore;

import com.gregtechceu.gtceu.integration.map.xaeros.OreVeinSearch;
import com.gregtechceu.gtceu.integration.map.xaeros.XaerosRenderer;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import xaero.map.WorldMap;
import xaero.map.common.config.option.WorldMapProfiledConfigOptions;
import xaero.map.element.MapElementRenderProvider;

import java.util.Iterator;

public class OreVeinElementRenderProvider extends MapElementRenderProvider<OreVeinElement, OreVeinElementContext> {

    private static String rawSearchTerm = "";
    private static String searchTerm = "";
    private Iterator<com.gregtechceu.gtceu.integration.map.xaeros.minimap.ore.OreVeinElement> sourceIterator;
    private String activeSearchTerm = "";
    private com.gregtechceu.gtceu.integration.map.xaeros.minimap.ore.OreVeinElement nextElement;

    public OreVeinElementRenderProvider() {}

    public static String getSearchTerm() {
        return rawSearchTerm;
    }

    public static void setSearchTerm(String searchTerm) {
        OreVeinElementRenderProvider.rawSearchTerm = searchTerm;
        OreVeinElementRenderProvider.searchTerm = OreVeinSearch.normalize(searchTerm);
    }

    public void begin(int location, OreVeinElementContext context) {
        this.nextElement = null;
        if (WorldMap.INSTANCE.getConfigs().getClientConfigManager()
                .getEffective(WorldMapProfiledConfigOptions.WAYPOINTS)) {
            ResourceKey<Level> currentDim = Minecraft.getInstance().level.dimension();
            this.activeSearchTerm = OreVeinElementRenderProvider.searchTerm;
            this.sourceIterator = XaerosRenderer.oreElements.get(currentDim).values().iterator();
            this.advance();
        } else {
            this.sourceIterator = null;
        }
    }

    private void advance() {
        this.nextElement = null;
        if (this.sourceIterator == null) return;
        while (this.sourceIterator.hasNext()) {
            var candidate = this.sourceIterator.next();
            if (OreVeinSearch.matches(candidate.getSearchText(), this.activeSearchTerm)) {
                this.nextElement = candidate;
                return;
            }
        }
    }

    public boolean hasNext(int location, OreVeinElementContext context) {
        return this.nextElement != null;
    }

    public OreVeinElement getNext(int location, OreVeinElementContext context) {
        var current = this.nextElement;
        this.advance();
        return new OreVeinElement(current.getVein(), current.getName(), current.getIcon());
    }

    public void end(int location, OreVeinElementContext context) {
        this.sourceIterator = null;
        this.nextElement = null;
    }
}
