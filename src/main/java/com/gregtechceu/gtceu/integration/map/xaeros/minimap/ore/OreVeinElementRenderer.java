package com.gregtechceu.gtceu.integration.map.xaeros.minimap.ore;

import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.integration.map.GroupingMapRenderer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Blocks;

import com.mojang.blaze3d.systems.RenderSystem;
import xaero.common.graphics.renderer.multitexture.MultiTextureRenderTypeRendererProvider;
import xaero.hud.minimap.element.render.MinimapElementRenderInfo;
import xaero.hud.minimap.element.render.MinimapElementRenderLocation;
import xaero.hud.minimap.element.render.MinimapElementRenderer;

public class OreVeinElementRenderer extends MinimapElementRenderer<OreVeinElement, OreVeinElementContext> {

    private OreVeinElementRenderer(OreVeinElementReader elementReader,
                                   OreVeinElementRenderProvider provider,
                                   OreVeinElementContext context) {
        super(elementReader, provider, context);
    }

    @Override
    public void preRender(MinimapElementRenderInfo renderInfo, MultiBufferSource.BufferSource renderTypeBuffers,
                          MultiTextureRenderTypeRendererProvider multiTextureRenderTypeRenderers) {}

    @Override
    public boolean renderElement(OreVeinElement element,
                                 boolean highlit,
                                 boolean outOfBounds,
                                 double optionalDepth, float optionalScale, double partialX, double partialY,
                                 MinimapElementRenderInfo renderInfo,
                                 GuiGraphics graphics, MultiBufferSource.BufferSource renderTypeBuffers) {
        int iconSize = ConfigHolder.INSTANCE.compat.minimap.oreIconSize;
        int start = -iconSize / 2;
        int end = start + iconSize;
        var mc = Minecraft.getInstance();
        var icon = element.getIcon();
        var material = icon.material();
        int materialARGB = icon.color();
        RenderSystem.setShaderColor(1, 1, 1, 1);

        if (material == null) {
            var oreSprite = mc.getBlockRenderer().getBlockModel(icon.block()).getParticleIcon();
            graphics.blit(start, start, 0, iconSize, iconSize,
                    oreSprite, 1, 1, 1, 1);
        } else {
            var atlas = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
            var stoneSprite = mc.getBlockRenderer().getBlockModel(Blocks.STONE.defaultBlockState()).getParticleIcon();
            graphics.blit(start, start, 0, iconSize, iconSize, stoneSprite, 1, 1, 1, 1);

            var oreIconType = TagPrefix.ore.materialIconType();
            var layer0 = atlas.apply(oreIconType.getBlockTexturePath(material.getMaterialIconSet(), true));
            var layer1 = atlas.apply(oreIconType.getBlockTexturePath(material.getMaterialIconSet(), "layer2", true));
            // Preserve the opaque base in Xaero's minimap framebuffer when drawing transparent ore layers.
            RenderSystem.colorMask(true, true, true, false);
            this.blitLayer(graphics, layer0, material.getLayerARGB(0), start, iconSize);
            this.blitLayer(graphics, layer1, material.getLayerARGB(1), start, iconSize);
            RenderSystem.colorMask(true, true, true, true);
        }

        RenderSystem.setShaderColor(1, 1, 1, 1);
        int borderColor = ConfigHolder.INSTANCE.compat.minimap.getBorderColor(materialARGB | 0xFF000000);
        if ((borderColor & 0xFF000000) != 0) {
            int thickness = Math.max(1, iconSize / 16);
            graphics.fill(start, start, end, start + thickness, borderColor);
            graphics.fill(start, end - thickness, end, end, borderColor);
            graphics.fill(start, start, start + thickness, end, borderColor);
            graphics.fill(end - thickness, start, end, end, borderColor);
        }
        return true;
    }

    private void blitLayer(GuiGraphics graphics, TextureAtlasSprite sprite, int color, int start, int iconSize) {
        graphics.blit(start, start, 0, iconSize, iconSize, sprite,
                (color >> 16 & 0xFF) / 255.0F,
                (color >> 8 & 0xFF) / 255.0F,
                (color & 0xFF) / 255.0F,
                (color >>> 24) / 255.0F);
    }

    @Override
    public void postRender(MinimapElementRenderInfo renderInfo, MultiBufferSource.BufferSource renderTypeBuffers,
                           MultiTextureRenderTypeRendererProvider multiTextureRenderTypeRenderers) {}

    @Override
    public boolean shouldRender(MinimapElementRenderLocation location) {
        return GroupingMapRenderer.getInstance().doShowLayer("ore_veins") &&
                location == MinimapElementRenderLocation.IN_MINIMAP;
    }

    public static final class Builder {

        private Builder() {}

        public OreVeinElementRenderer build() {
            return new OreVeinElementRenderer(new OreVeinElementReader(), new OreVeinElementRenderProvider(),
                    new OreVeinElementContext());
        }

        public static OreVeinElementRenderer.Builder begin() {
            return new OreVeinElementRenderer.Builder();
        }
    }
}
