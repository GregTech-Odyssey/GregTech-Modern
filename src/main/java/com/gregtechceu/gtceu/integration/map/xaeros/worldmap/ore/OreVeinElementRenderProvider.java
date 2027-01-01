package com.gregtechceu.gtceu.integration.map.xaeros.worldmap.ore;

import com.gregtechceu.gtceu.integration.map.xaeros.OreVeinSearch;
import com.gregtechceu.gtceu.integration.map.xaeros.XaerosRenderer;

import net.minecraft.client.Minecraft;

import xaero.map.WorldMap;
import xaero.map.common.config.option.WorldMapProfiledConfigOptions;
import xaero.map.element.MapElementRenderProvider;

import java.util.Iterator;

public class OreVeinElementRenderProvider extends MapElementRenderProvider<OreVeinElement, OreVeinElementContext> {

    private Iterator<com.gregtechceu.gtceu.integration.map.xaeros.minimap.ore.OreVeinElement> sourceIterator;
    private String activeSearchTerm = "";
    private com.gregtechceu.gtceu.integration.map.xaeros.minimap.ore.OreVeinElement nextElement;

    public OreVeinElementRenderProvider() {}

    public void begin(int location, OreVeinElementContext context) {
        this.nextElement = null;
        var level = Minecraft.getInstance().level;
        if (level != null && WorldMap.INSTANCE.getConfigs().getClientConfigManager()
                .getEffective(WorldMapProfiledConfigOptions.WAYPOINTS)) {
            this.activeSearchTerm = OreVeinSearch.getNormalizedSearchTerm();
            if (!this.activeSearchTerm.isEmpty()) OreVeinSearch.syncLanguage();
            this.sourceIterator = XaerosRenderer.ores(level.dimension()).values().iterator();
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
            if (OreVeinSearch.matches(candidate.getVein(), this.activeSearchTerm)) {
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
        return current.getOrCreateWorldMapElement(OreVeinElementRenderProvider::toWorldMapElement);
    }

    private static OreVeinElement toWorldMapElement(
                                                    com.gregtechceu.gtceu.integration.map.xaeros.minimap.ore.OreVeinElement source) {
        return new OreVeinElement(source.getVein(), source.getName(), source.getIcon());
    }

    public void end(int location, OreVeinElementContext context) {
        this.sourceIterator = null;
        this.nextElement = null;
    }
}
