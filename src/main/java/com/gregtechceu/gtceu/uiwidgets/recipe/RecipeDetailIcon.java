package com.gregtechceu.gtceu.uiwidgets.recipe;

import com.gregtechceu.gtceu.uiwidgets.icon.WidgetIcons;

import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;

import lombok.Getter;
import lombok.Setter;

/** GT 配方详情行的通用图标，可在客户端初始化时替换。 */
public enum RecipeDetailIcon {

    HEATING_COILS(WidgetIcons.IDLE_OVERHEAT),
    DIMENSION(WidgetIcons.MAP_LIGHT),
    ADJACENT_FLUID(WidgetIcons.FLUIDS);

    @SuppressWarnings("NonFinalFieldInEnum")
    @Setter
    @Getter
    private IGuiTexture texture;

    RecipeDetailIcon(IGuiTexture texture) {
        this.texture = texture;
    }
}
