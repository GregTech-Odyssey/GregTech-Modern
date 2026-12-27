package com.gregtechceu.gtceu.uiwidgets.structure;

import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblockpro.StructureDefinition;
import com.gregtechceu.gtceu.uipro.ILocalUI;
import com.gregtechceu.gtceu.uipro.LayoutStyle;
import com.gregtechceu.gtceu.uipro.Level;
import com.gregtechceu.gtceu.uipro.UIElement;
import com.gregtechceu.gtceu.uipro.elements.Button;
import com.gregtechceu.gtceu.uipro.elements.InfoIcon;
import com.gregtechceu.gtceu.uipro.styletemplate.UISizes;
import com.gregtechceu.gtceu.uipro.view.scene.SceneView;

import com.lowdragmc.lowdraglib.gui.texture.TextTexture;
import com.lowdragmc.lowdraglib.gui.widget.ImageWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.utils.Size;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import dev.vfyjxf.taffy.style.TaffyPosition;

import java.util.Collections;
import java.util.List;

@OnlyIn(Dist.CLIENT)
public final class StructurePreviewWidget extends UIElement implements ILocalUI {

    public static final int WIDTH = 160;
    public static final int HEIGHT = 160;
    private static final int SCENE_DELAY_FRAMES = 3;
    private static final int TITLE_INSET = 3;

    private final MultiblockMachineDefinition definition;
    private final StructureDefinition structure;
    private final StructureScene scene;
    private int drawnFrames;
    private boolean sceneShown;

    public StructurePreviewWidget(MultiblockMachineDefinition definition, StructureDefinition structure, Runnable openFull) {
        this(definition, structure, WIDTH, HEIGHT, openFull);
    }

    public StructurePreviewWidget(MultiblockMachineDefinition definition, StructureDefinition structure, int width, int height, Runnable openFull) {
        this(definition, structure, width, height, openFull, Collections.emptyList());
    }

    public StructurePreviewWidget(MultiblockMachineDefinition definition, StructureDefinition structure, int width, int height, Runnable openFull,
                                  List<? extends Widget> actions) {
        this.definition = definition;
        this.structure = structure;
        setClientSideWidget();
        int sceneHeight = height - Button.HEIGHT - UISizes.GAP;
        layout(l -> l.column().size(width, height).gapAll(UISizes.GAP));
        setSize(new Size(width, height));
        scene = new StructureScene("structure_preview.card", width, sceneHeight, true);
        scene.setReloader(() -> sceneShown = false);
        int titleWidth = width - 2 * TITLE_INSET - InfoIcon.SIZE - UISizes.GAP;
        var title = new ImageWidget(0, 0, titleWidth, 10, new TextTexture(definition.getDescriptionId(), -1)
                .setType(TextTexture.TextType.ROLL).setWidth(titleWidth).setDropShadow(true));
        var stage = new UIElement().layout(l -> l.size(width, sceneHeight));
        stage.addChild(scene);
        stage.addChild(new UIElement() {

            @Override
            public boolean isMouseOverElement(double mouseX, double mouseY) {
                return false;
            }
        }.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(TITLE_INSET).top(TITLE_INSET)).addChild(title));
        stage.addChild(InfoIcon.of(Level.NORMAL, SceneView.controlTips().toArray(Component[]::new))
                .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).right(TITLE_INSET).top(TITLE_INSET)));
        if (actions.isEmpty()) {
            addChildren(stage, Button.text(width, StructurePreviewScreen.OPEN).setOnClientClick(openFull));
        } else {
            var row = UIElement.centeredRow(Button.HEIGHT).layout(l -> l.width(width));
            for (var action : actions) row.addChild(action);
            row.addChild(Button.text(LayoutStyle.AUTO, StructurePreviewScreen.OPEN).layout(l -> l.flex(1)).setOnClientClick(openFull));
            addChildren(stage, row);
        }
    }

    @Override
    public void drawInBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        if (drawnFrames < SCENE_DELAY_FRAMES) drawnFrames++;
        else if (!sceneShown) showScene();
        super.drawInBackground(graphics, mouseX, mouseY, partialTicks);
    }

    private void showScene() {
        sceneShown = true;
        var layout = structure.layout(StructureBuildFlow.remembered(definition, structure));
        if (layout == null) return;
        var preview = StructurePlans.preview(definition, layout);
        scene.show(preview.blocks(), StructureScene.ALL_LAYERS, StructureScene.fitZoom(layout.width(), layout.height(), layout.depth()));
    }
}
