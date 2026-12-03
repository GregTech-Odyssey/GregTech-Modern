package com.gregtechceu.gtceu.integration.map.xaeros.minimap.ore;

import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.data.worldgen.ores.GeneratedVeinMetadata;
import com.gregtechceu.gtceu.integration.map.layer.builtin.OreRenderLayer;
import com.gregtechceu.gtceu.integration.map.xaeros.OreVeinSearch;

import net.minecraft.client.Minecraft;

import lombok.Getter;

@Getter
public class OreVeinElement {

    private GeneratedVeinMetadata vein;
    private final String name;
    private final int cachedNameLength;
    private final OreRenderLayer.Icon icon;
    private final String searchText;

    public OreVeinElement(GeneratedVeinMetadata vein, String name) {
        this.vein = vein;
        this.name = name;
        this.cachedNameLength = Minecraft.getInstance().font.width(this.getName());
        this.icon = OreRenderLayer.getIcon(vein);
        var searchText = new StringBuilder(name);
        for (var entry : vein.definition().veinGenerator().getAllEntries()) {
            String entryName = entry.map(
                    state -> state.getBlock().getName().getString(),
                    material -> TagPrefix.ore.getLocalizedName(material).getString());
            searchText.append(' ').append(entryName);
        }
        this.searchText = OreVeinSearch.normalize(searchText.toString());
    }
}
