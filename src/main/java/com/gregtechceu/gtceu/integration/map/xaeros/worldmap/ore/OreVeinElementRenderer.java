package com.gregtechceu.gtceu.integration.map.xaeros.worldmap.ore;

import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.integration.map.GroupingMapRenderer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Blocks;

import com.mojang.blaze3d.systems.RenderSystem;
import xaero.map.element.MapElementReader;
import xaero.map.element.MapElementRenderProvider;
import xaero.map.element.MapElementRenderer;
import xaero.map.graphics.renderer.multitexture.MultiTextureRenderTypeRendererProvider;

public class OreVeinElementRenderer extends
                                    MapElementRenderer<OreVeinElement, OreVeinElementContext, OreVeinElementRenderer> {

    public static final int CHUNK_ICON_SIZE = 16;

    /** Returns the screen-space edge length of one map chunk at the current map scale. */
    public static int getChunkIconSize(double scale) {
        return Math.max(1, (int) Math.round(CHUNK_ICON_SIZE * scale));
    }

    protected OreVeinElementRenderer(OreVeinElementContext context,
                                     MapElementRenderProvider<OreVeinElement, OreVeinElementContext> provider,
                                     MapElementReader<OreVeinElement, OreVeinElementContext, OreVeinElementRenderer> reader) {
        super(context, provider, reader);
    }

    @Override
    public boolean shouldBeDimScaled() {
        return false;
    }

    @Override
    public void beforeRender(int location, Minecraft mc, GuiGraphics guiGraphics,
                             double cameraX, double cameraZ, double mouseX, double mouseZ,
                             float brightness, double scale, double screenSizeBasedScale, TextureManager textureManager,
                             Font fontRenderer,
                             MultiBufferSource.BufferSource renderTypeBuffers,
                             MultiTextureRenderTypeRendererProvider rendererProvider,
                             boolean pre) {
        this.getContext().scale = (float) scale;
    }

    @Override
    public void afterRender(int location, Minecraft mc, GuiGraphics guiGraphics,
                            double cameraX, double cameraZ, double mouseX, double mouseZ,
                            float brightness, double scale, double screenSizeBasedScale,
                            TextureManager textureManager, Font fontRenderer,
                            MultiBufferSource.BufferSource renderTypeBuffers,
                            MultiTextureRenderTypeRendererProvider rendererProvider,
                            boolean pre) {}

    @Override
    public void renderElementPre(int location, OreVeinElement w, boolean hovered,
                                 Minecraft mc, GuiGraphics guiGraphics,
                                 double cameraX, double cameraZ, double mouseX, double mouseZ,
                                 float brightness, double scale, double screenSizeBasedScale,
                                 TextureManager textureManager, Font fontRenderer,
                                 MultiBufferSource.BufferSource renderTypeBuffers,
                                 MultiTextureRenderTypeRendererProvider rendererProvider,
                                 float optionalScale, double partialX, double partialY,
                                 boolean cave,
                                 float partialTicks) {}

    @Override
    public boolean renderElement(int location, OreVeinElement element,
                                 boolean hovered,
                                 Minecraft mc, GuiGraphics graphics,
                                 double cameraX, double cameraZ, double mouseX, double mouseZ,
                                 float brightness, double scale, double screenSizeBasedScale,
                                 TextureManager textureManager, Font fontRenderer,
                                 MultiBufferSource.BufferSource renderTypeBuffers,
                                 MultiTextureRenderTypeRendererProvider rendererProvider,
                                 int elementIndex, double optionalDepth, float optionalScale,
                                 double partialX, double partialY,
                                 boolean cave, float partialTicks) {
        int iconSize = getChunkIconSize(scale);
        int start = -iconSize / 2;
        int end = start + iconSize;
        var icon = element.getIcon();
        int iconColor = icon.color() | 0xFF000000;
        var material = icon.material();

        if (material == null) {
            var sprite = mc.getBlockRenderer().getBlockModel(icon.block()).getParticleIcon();
            graphics.blit(start, start, 0, iconSize, iconSize, sprite, 1, 1, 1, 1);
        } else {
            var atlas = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
            var stoneSprite = mc.getBlockRenderer().getBlockModel(Blocks.STONE.defaultBlockState()).getParticleIcon();
            graphics.blit(start, start, 0, iconSize, iconSize, stoneSprite, 1, 1, 1, 1);

            var oreIconType = TagPrefix.ore.materialIconType();
            var layer0 = atlas.apply(oreIconType.getBlockTexturePath(material.getMaterialIconSet(), true));
            var layer1 = atlas.apply(oreIconType.getBlockTexturePath(material.getMaterialIconSet(), "layer2", true));
            this.blitLayer(graphics, layer0, material.getLayerARGB(0), start, iconSize);
            this.blitLayer(graphics, layer1, material.getLayerARGB(1), start, iconSize);
        }

        RenderSystem.setShaderColor(1, 1, 1, 1);
        int borderColor = ConfigHolder.INSTANCE.compat.minimap.getBorderColor(iconColor);
        if ((borderColor & 0xFF000000) != 0) {
            int thickness = Math.max(1, iconSize / CHUNK_ICON_SIZE);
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
    public boolean shouldRender(int location, boolean pre) {
        return GroupingMapRenderer.getInstance().doShowLayer("ore_veins");
    }

    public static final class Builder {

        private Builder() {}

        public OreVeinElementRenderer build() {
            return new OreVeinElementRenderer(new OreVeinElementContext(), new OreVeinElementRenderProvider(),
                    new OreVeinElementReader());
        }

        public static OreVeinElementRenderer.Builder begin() {
            return new OreVeinElementRenderer.Builder();
        }
    }
}
