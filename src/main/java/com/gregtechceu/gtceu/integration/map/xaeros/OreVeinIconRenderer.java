package com.gregtechceu.gtceu.integration.map.xaeros;

import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.integration.map.layer.builtin.OreRenderLayer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.function.Function;

public final class OreVeinIconRenderer {

    private static final int CHUNK_SIZE = 16;
    private static final int CHUNK_HALF_SIZE = CHUNK_SIZE / 2;
    private static final int MIN_BORDER_ICON_SIZE = 4;
    private static final int BORDER_THICKNESS_DIVISOR = 16;

    private OreVeinIconRenderer() {}

    public static int chunkCenter(int coord) {
        return Math.floorDiv(coord, CHUNK_SIZE) * CHUNK_SIZE + CHUNK_HALF_SIZE;
    }

    public static void render(GuiGraphics graphics, Minecraft mc,
                              Function<ResourceLocation, TextureAtlasSprite> blockAtlas,
                              TextureAtlasSprite stoneSprite,
                              OreRenderLayer.Icon icon, int iconSize, boolean preserveAlpha) {
        int start = -iconSize / 2;
        int end = start + iconSize;
        var material = icon.material();
        RenderSystem.setShaderColor(1, 1, 1, 1);

        if (material == null) {
            var sprite = mc.getBlockRenderer().getBlockModel(icon.block()).getParticleIcon();
            graphics.blit(start, start, 0, iconSize, iconSize, sprite, 1, 1, 1, 1);
        } else {
            graphics.blit(start, start, 0, iconSize, iconSize, stoneSprite, 1, 1, 1, 1);

            var oreIconType = TagPrefix.ore.materialIconType();
            var layer0 = blockAtlas.apply(oreIconType.getBlockTexturePath(material.getMaterialIconSet(), true));
            var layer1 = blockAtlas
                    .apply(oreIconType.getBlockTexturePath(material.getMaterialIconSet(), "layer2", true));
            if (preserveAlpha) {
                // 保持小地图帧缓冲底图的不透明度，避免透明矿石图层挖空底图。
                RenderSystem.colorMask(true, true, true, false);
                blitLayer(graphics, layer0, material.getLayerARGB(0), start, iconSize);
                blitLayer(graphics, layer1, material.getLayerARGB(1), start, iconSize);
                RenderSystem.colorMask(true, true, true, true);
            } else {
                blitLayer(graphics, layer0, material.getLayerARGB(0), start, iconSize);
                blitLayer(graphics, layer1, material.getLayerARGB(1), start, iconSize);
            }
        }

        RenderSystem.setShaderColor(1, 1, 1, 1);
        int borderColor = ConfigHolder.INSTANCE.compat.minimap.getBorderColor(icon.color() | 0xFF000000);
        if (iconSize >= MIN_BORDER_ICON_SIZE && (borderColor & 0xFF000000) != 0) {
            int thickness = Math.max(1, iconSize / BORDER_THICKNESS_DIVISOR);
            graphics.fill(start, start, end, start + thickness, borderColor);
            graphics.fill(start, end - thickness, end, end, borderColor);
            graphics.fill(start, start, start + thickness, end, borderColor);
            graphics.fill(end - thickness, start, end, end, borderColor);
        }
    }

    private static void blitLayer(GuiGraphics graphics, TextureAtlasSprite sprite, int color, int start, int iconSize) {
        graphics.blit(start, start, 0, iconSize, iconSize, sprite,
                (color >> 16 & 0xFF) / 255.0F,
                (color >> 8 & 0xFF) / 255.0F,
                (color & 0xFF) / 255.0F,
                (color >>> 24) / 255.0F);
    }
}
