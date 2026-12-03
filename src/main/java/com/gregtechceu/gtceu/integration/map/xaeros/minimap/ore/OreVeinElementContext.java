package com.gregtechceu.gtceu.integration.map.xaeros.minimap.ore;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Function;

public class OreVeinElementContext {

    public float worldmapWaypointsScale;
    public Function<ResourceLocation, TextureAtlasSprite> blockAtlas;
    public TextureAtlasSprite stoneSprite;
}
