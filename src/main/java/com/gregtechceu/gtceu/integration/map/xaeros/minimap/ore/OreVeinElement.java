package com.gregtechceu.gtceu.integration.map.xaeros.minimap.ore;

import com.gregtechceu.gtceu.api.data.worldgen.ores.GeneratedVeinMetadata;
import com.gregtechceu.gtceu.integration.map.layer.builtin.OreRenderLayer;

import net.minecraft.client.Minecraft;

import lombok.Getter;

import java.util.function.Function;

@Getter
public class OreVeinElement {

    private GeneratedVeinMetadata vein;
    private final String name;
    private final int cachedNameLength;
    private final OreRenderLayer.Icon icon;
    private Object worldMapElement;

    public OreVeinElement(GeneratedVeinMetadata vein, String name) {
        this.vein = vein;
        this.name = name;
        this.cachedNameLength = Minecraft.getInstance().font.width(this.getName());
        this.icon = OreRenderLayer.getIcon(vein);
    }

    @SuppressWarnings("unchecked")
    public <T> T getOrCreateWorldMapElement(Function<OreVeinElement, T> factory) {
        if (this.worldMapElement == null) {
            this.worldMapElement = factory.apply(this);
        }
        return (T) this.worldMapElement;
    }
}
