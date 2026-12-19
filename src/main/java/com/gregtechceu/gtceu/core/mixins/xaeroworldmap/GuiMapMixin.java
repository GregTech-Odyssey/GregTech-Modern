package com.gregtechceu.gtceu.core.mixins.xaeroworldmap;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.integration.map.ButtonState;
import com.gregtechceu.gtceu.integration.map.GroupingMapRenderer;
import com.gregtechceu.gtceu.integration.map.xaeros.OreVeinSearch;
import com.gregtechceu.gtceu.integration.map.xaeros.worldmap.gui.GuiTexturedButtonWithSize;
import com.gregtechceu.gtceu.integration.map.xaeros.worldmap.ore.OreVeinElement;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.lib.client.gui.widget.Tooltip;
import xaero.map.MapProcessor;
import xaero.map.element.HoveredMapElementHolder;
import xaero.map.gui.GuiMap;
import xaero.map.gui.IRightClickableElement;
import xaero.map.gui.ScreenBase;

@Mixin(value = GuiMap.class, remap = false)
public abstract class GuiMapMixin extends ScreenBase implements IRightClickableElement {

    @Unique
    private static final int gtceu$ORE_SEARCH_WIDTH = 152;
    @Unique
    private static final int gtceu$ORE_SEARCH_HEIGHT = 20;
    @Unique
    private static final int gtceu$ORE_SEARCH_LEFT = 54;
    @Unique
    private static final int gtceu$ORE_SEARCH_BOTTOM = 28;
    @Unique
    private EditBox gtceu$oreSearch;

    @Shadow
    private boolean isUsingTextField() {
        throw new AssertionError();
    }

    @Shadow
    private IRightClickableElement getHoverTarget() {
        throw new AssertionError();
    }

    @Shadow
    public abstract void closeRightClick();

    @Shadow
    public abstract <T extends GuiEventListener & Renderable & NarratableEntry> T addButton(T guiEventListener);

    protected GuiMapMixin(Screen parent, Screen escape, MapProcessor mapProcessor, Entity player) {
        super(parent, escape, Component.translatable("gui.xaero_world_map_screen"));
    }

    @Inject(method = "init", at = @At("TAIL"), remap = true)
    private void gtceu$injectInitGui(CallbackInfo ci) {
        gtceu$oreSearch = null;
        if (!ConfigHolder.INSTANCE.compat.minimap.toggle.xaerosMapIntegration) return;

        Component searchLabel = Component.translatable("gtceu.gui.xaeros.ore_search");
        String placeholder = searchLabel.getString();
        EditBox oreSearch = new EditBox(font, gtceu$ORE_SEARCH_LEFT,
                height - gtceu$ORE_SEARCH_BOTTOM - gtceu$ORE_SEARCH_HEIGHT,
                gtceu$ORE_SEARCH_WIDTH, gtceu$ORE_SEARCH_HEIGHT, searchLabel);
        String searchTerm = OreVeinSearch.getSearchTerm();
        oreSearch.setValue(searchTerm);
        oreSearch.setSuggestion(searchTerm.isEmpty() ? placeholder : null);
        oreSearch.setResponder(term -> {
            oreSearch.setSuggestion(term.isEmpty() ? placeholder : null);
            OreVeinSearch.setSearchTerm(term);
        });
        oreSearch.setVisible(GroupingMapRenderer.getInstance().doShowLayer("ore_veins"));
        gtceu$oreSearch = addButton(oreSearch);
        int startX, startY, xOffset, yOffset;

        switch (ConfigHolder.INSTANCE.compat.minimap.direction) {
            case VERTICAL -> {
                xOffset = 0;
                yOffset = 1;
            }
            case HORIZONTAL -> {
                xOffset = 1;
                yOffset = 0;
            }
            default -> throw new IllegalStateException(
                    "Unexpected value: " + ConfigHolder.INSTANCE.compat.minimap.direction);
        }

        switch (ConfigHolder.INSTANCE.compat.minimap.buttonAnchor) {
            case TOP_LEFT -> {
                startX = ConfigHolder.INSTANCE.compat.minimap.xOffset;
                startY = ConfigHolder.INSTANCE.compat.minimap.yOffset;
            }
            case TOP_CENTER -> {
                startX = width / 2 + ConfigHolder.INSTANCE.compat.minimap.xOffset;
                startY = ConfigHolder.INSTANCE.compat.minimap.yOffset;
            }
            case TOP_RIGHT -> {
                startX = width - 20 - ConfigHolder.INSTANCE.compat.minimap.xOffset;
                startY = ConfigHolder.INSTANCE.compat.minimap.yOffset;
                xOffset = -xOffset;
            }
            case RIGHT_CENTER -> {
                startX = width - 20 - ConfigHolder.INSTANCE.compat.minimap.xOffset;
                startY = height / 2 + ConfigHolder.INSTANCE.compat.minimap.yOffset;
                xOffset = -xOffset;
                yOffset = -yOffset;
            }
            case BOTTOM_RIGHT -> {
                startX = width - 20 - ConfigHolder.INSTANCE.compat.minimap.xOffset;
                startY = height - 20 - ConfigHolder.INSTANCE.compat.minimap.yOffset;
                xOffset = -xOffset;
                yOffset = -yOffset;
            }
            case BOTTOM_CENTER -> {
                startX = width / 2 + ConfigHolder.INSTANCE.compat.minimap.xOffset;
                startY = height - 20 - ConfigHolder.INSTANCE.compat.minimap.yOffset;
                yOffset = -yOffset;
            }
            case BOTTOM_LEFT -> {
                startX = ConfigHolder.INSTANCE.compat.minimap.xOffset;
                startY = height - 20 - ConfigHolder.INSTANCE.compat.minimap.yOffset;
                yOffset = -yOffset;
            }
            case LEFT_CENTER -> {
                startX = ConfigHolder.INSTANCE.compat.minimap.xOffset;
                startY = height / 2 + ConfigHolder.INSTANCE.compat.minimap.yOffset;
                yOffset = -yOffset;
            }
            default -> throw new IllegalStateException(
                    "Unexpected value: " + ConfigHolder.INSTANCE.compat.minimap.buttonAnchor);
        }

        if (ConfigHolder.INSTANCE.compat.minimap.buttonAnchor.isCentered()) {
            int totalButtonSize = ButtonState.buttonAmount() * 10;
            if (ConfigHolder.INSTANCE.compat.minimap.buttonAnchor.usualDirection()
                    .equals(ConfigHolder.INSTANCE.compat.minimap.direction)) {
                startX -= xOffset * totalButtonSize;
                startY -= yOffset * totalButtonSize;
                if (xOffset < 0) startX -= 20;
                if (yOffset < 0) startY -= 20;
            } else {
                startX -= Math.abs(yOffset) * 10;
                startY -= Math.abs(xOffset) * 10;
            }
        }

        int offset = 0;
        for (ButtonState.Button button : ButtonState.getAllButtons()) {
            Button mapButton = new GuiTexturedButtonWithSize(
                    startX + (20 * xOffset * offset), startY + (20 * yOffset * offset), 20, 20,
                    0, ButtonState.isEnabled(button) ? 16 : 0, 16, 16, 16, 32,
                    GTCEu.id("textures/gui/widget/button_" + button.name + ".png"),
                    guiButton -> {
                        ButtonState.toggleButton(button);
                        init(minecraft, width, height);
                    },
                    () -> new Tooltip("gtceu.button." + button.name));

            addButton(mapButton);
            offset++;
        }
    }

    @Inject(method = "tick", at = @At("TAIL"), remap = true)
    private void gtceu$injectTick(CallbackInfo ci) {
        if (gtceu$oreSearch == null) return;
        boolean showVeins = GroupingMapRenderer.getInstance().doShowLayer("ore_veins");
        if (gtceu$oreSearch.visible != showVeins) {
            gtceu$oreSearch.setVisible(showVeins);
            if (!showVeins && gtceu$oreSearch.isFocused()) {
                gtceu$oreSearch.setFocused(false);
                if (getFocused() == gtceu$oreSearch) setFocused(null);
            }
        }
        if (showVeins) gtceu$oreSearch.tick();
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true, remap = true)
    private void gtceu$injectKeyPressed(int keyCode, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && gtceu$oreSearch != null && gtceu$oreSearch.isFocused()) {
            gtceu$oreSearch.setFocused(false);
            if (getFocused() == gtceu$oreSearch) setFocused(null);
            cir.setReturnValue(true);
            return;
        }
        if (keyCode == GLFW.GLFW_KEY_DELETE && !isUsingTextField() &&
                getHoverTarget() instanceof HoveredMapElementHolder<?, ?> holder &&
                holder.getElement() instanceof OreVeinElement oreVein) {
            oreVein.toggleDepleted();
            closeRightClick();
            cir.setReturnValue(true);
        }
    }
}
