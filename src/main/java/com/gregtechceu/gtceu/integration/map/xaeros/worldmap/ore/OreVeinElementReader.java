package com.gregtechceu.gtceu.integration.map.xaeros.worldmap.ore;

import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.integration.map.GroupingMapRenderer;
import com.gregtechceu.gtceu.integration.map.layer.builtin.OreRenderLayer;
import com.gregtechceu.gtceu.integration.map.xaeros.OreVeinIconRenderer;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import xaero.lib.client.gui.widget.Tooltip;
import xaero.map.element.MapElementReader;
import xaero.map.gui.IRightClickableElement;
import xaero.map.gui.dropdown.rightclick.RightClickOption;

import java.util.ArrayList;
import java.util.List;

public class OreVeinElementReader extends
                                  MapElementReader<OreVeinElement, OreVeinElementContext, OreVeinElementRenderer> {

    private static final int NAME_LABEL_TOP_PADDING = 48;
    private static final int NAME_LABEL_HALF_WIDTH_PADDING = 8;

    @Override
    public boolean isHidden(OreVeinElement element, OreVeinElementContext context) {
        return !GroupingMapRenderer.getInstance().doShowLayer("ore_veins");
    }

    @Override
    public boolean isInteractable(int location, OreVeinElement element) {
        return true;
    }

    @Override
    public double getRenderX(OreVeinElement element, OreVeinElementContext context, float partialTicks) {
        return OreVeinIconRenderer.chunkCenter(element.getVein().center().getX());
    }

    @Override
    public double getRenderZ(OreVeinElement element, OreVeinElementContext context, float partialTicks) {
        return OreVeinIconRenderer.chunkCenter(element.getVein().center().getZ());
    }

    @Override
    public int getInteractionBoxLeft(OreVeinElement element, OreVeinElementContext context, float partialTicks) {
        return -this.getInteractionBoxHalfSize();
    }

    @Override
    public int getInteractionBoxRight(OreVeinElement element, OreVeinElementContext context, float partialTicks) {
        return this.getInteractionBoxHalfSize();
    }

    @Override
    public int getInteractionBoxTop(OreVeinElement element, OreVeinElementContext context, float partialTicks) {
        return -this.getInteractionBoxHalfSize();
    }

    @Override
    public int getInteractionBoxBottom(OreVeinElement element, OreVeinElementContext context, float partialTicks) {
        return this.getInteractionBoxHalfSize();
    }

    private int getInteractionBoxHalfSize() {
        return ConfigHolder.INSTANCE.compat.minimap.oreIconSize / 2;
    }

    @Override
    public int getLeftSideLength(OreVeinElement element, Minecraft mc) {
        return 9 + element.getCachedNameLength();
    }

    @Override
    public String getMenuName(OreVeinElement element) {
        return element.getName();
    }

    @Override
    public int getMenuTextFillLeftPadding(OreVeinElement element) {
        return 0;
    }

    @Override
    public String getFilterName(OreVeinElement element) {
        return this.getMenuName(element);
    }

    @Override
    public ArrayList<RightClickOption> getRightClickOptions(final OreVeinElement element,
                                                            IRightClickableElement target) {
        ArrayList<RightClickOption> rightClickOptions = new ArrayList<>();
        rightClickOptions.add(new RightClickOption("button.gtceu.toggle_waypoint.name", 0, target) {

            @Override
            public void onAction(Screen screen) {
                element.onMouseSelect();
            }
        });
        rightClickOptions
                .add((new RightClickOption("button.gtceu.mark_as_depleted.name", rightClickOptions.size(), target) {

                    @Override
                    public void onAction(Screen screen) {
                        element.toggleDepleted();
                    }
                }));
        return rightClickOptions;
    }

    @Override
    public boolean isRightClickValid(OreVeinElement element) {
        return true;
    }

    @Override
    public int getRightClickTitleBackgroundColor(OreVeinElement element) {
        return element.getIcon().color() & 0xFFFFFF;
    }

    @Override
    public boolean shouldScaleBoxWithOptionalScale() {
        return false;
    }

    @Override
    public int getRenderBoxLeft(OreVeinElement element, OreVeinElementContext context, float partialTicks) {
        int left = this.getInteractionBoxLeft(element, context, partialTicks);
        return Math.min(left, -element.getCachedNameLength() * 2 - NAME_LABEL_HALF_WIDTH_PADDING);
    }

    @Override
    public int getRenderBoxRight(OreVeinElement element, OreVeinElementContext context, float partialTicks) {
        int right = this.getInteractionBoxRight(element, context, partialTicks) + 12;
        return Math.max(right, element.getCachedNameLength() * 2 + NAME_LABEL_HALF_WIDTH_PADDING);
    }

    @Override
    public int getRenderBoxTop(OreVeinElement element, OreVeinElementContext context, float partialTicks) {
        return this.getInteractionBoxTop(element, context, partialTicks) - NAME_LABEL_TOP_PADDING;
    }

    @Override
    public int getRenderBoxBottom(OreVeinElement element, OreVeinElementContext context, float partialTicks) {
        return this.getInteractionBoxBottom(element, context, partialTicks);
    }

    @Override
    public Tooltip getTooltip(OreVeinElement element, OreVeinElementContext context, boolean overMenu) {
        List<Component> components = OreRenderLayer.getTooltip(element.getName(), element.getVein());
        // Xaeros requires spaces before/after newlines (see xaero.map.misc.TextSplitter)
        MutableComponent tooltip = Component.empty();
        for (int i = 0; i < components.size(); i++) {
            if (i > 0) tooltip.append(" \n ");
            tooltip.append(components.get(i));
        }
        if (!overMenu) {
            tooltip.append(" \n ")
                    .append(Component.translatable("gtceu.gui.xaeros.mark_depleted_hint")
                            .withStyle(ChatFormatting.GRAY));
        }
        return new Tooltip(tooltip);
    }
}
