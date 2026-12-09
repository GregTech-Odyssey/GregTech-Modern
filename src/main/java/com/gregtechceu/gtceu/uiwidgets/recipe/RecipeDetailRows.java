package com.gregtechceu.gtceu.uiwidgets.recipe;

import com.gregtechceu.gtceu.uipro.UIElement;
import com.gregtechceu.gtceu.uipro.elements.SlotGrid;
import com.gregtechceu.gtceu.uipro.render.UIText;
import com.gregtechceu.gtceu.uipro.styletemplate.UISizes;
import com.gregtechceu.gtceu.uipro.styletemplate.UITheme;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import it.unimi.dsi.fastutil.ints.IntArrayList;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 参数表下的配方详情，按说明分组，展示槽靠右对齐。 */
public final class RecipeDetailRows extends UIElement {

    private static final int PANEL_INSET = UISizes.PANEL_PADDING;
    private static final int ROW_INSET = UISizes.GAP;
    private static final int ICON_SIZE = 12;
    private static final int TEXT_LEFT = ICON_SIZE + UISizes.TEXT_PADDING;
    private static final int MIN_LABEL_WIDTH = TEXT_LEFT + 48;
    private static final int VERTICAL_PADDING = UISizes.GAP;
    private static final Component LINK_HINT = Component.translatable("gtceu.recipe.info.link").withStyle(ChatFormatting.DARK_GRAY);

    public RecipeDetailRows(ArrayList<RecipeInfoLines.Detail> details, int width) {
        layout(l -> l.column().width(width).paddingAll(PANEL_INSET));
        setBackground(UITheme.STATUS_PANEL);
        int perRow = slotsPerRow(width);
        int innerWidth = width - 2 * PANEL_INSET;
        for (int i = 0; i < details.size(); i++) {
            var detail = details.get(i);
            var row = new DetailRow(detail, innerWidth, perRow, i % 2 == 0);
            addChild(row);
        }
    }

    public static int height(IntArrayList slotCounts, int width) {
        if (slotCounts.isEmpty()) return 0;
        int height = 2 * PANEL_INSET;
        int perRow = slotsPerRow(width);
        for (int i = 0; i < slotCounts.size(); i++) height += rowHeight(slotCounts.getInt(i), perRow);
        return height;
    }

    private static int slotsPerRow(int width) {
        return Math.max(1, (width - 2 * (PANEL_INSET + ROW_INSET) - MIN_LABEL_WIDTH - UISizes.GAP) / UISizes.SLOT_SIZE);
    }

    private static int rowHeight(int slots, int perRow) {
        return Math.max(1, (slots + perRow - 1) / perRow) * UISizes.SLOT_SIZE + 2 * VERTICAL_PADDING;
    }

    private static final class DetailRow extends UIElement {

        private final RecipeInfoLines.Detail detail;
        private final boolean light;
        private final int labelWidth;
        private final String text;
        private final int textWidth;
        private final List<FormattedCharSequence> wrappedText;
        private final List<Component> tooltip;

        private DetailRow(RecipeInfoLines.Detail detail, int width, int perRow, boolean light) {
            this.detail = detail;
            this.light = light;
            int slotsWidth = Math.min(detail.slotCount(), perRow) * UISizes.SLOT_SIZE;
            labelWidth = width - 2 * ROW_INSET - (slotsWidth == 0 ? 0 : slotsWidth + UISizes.GAP);
            var title = RecipeInfoLines.nonNull(detail.text().get());
            int available = labelWidth - TEXT_LEFT;
            String plain = title.getString();
            var lines = detail.onClick() == null && UIText.width(plain) > available ?
                    UIText.font().split(title, available) : Collections.<FormattedCharSequence>emptyList();
            wrappedText = lines.size() == 2 ? lines : Collections.emptyList();
            text = wrappedText.isEmpty() ? UIText.fit(plain, available) : "";
            textWidth = UIText.width(text);
            tooltip = detail.onClick() == null ? List.of(title) : List.of(title, LINK_HINT);
            layout(l -> l.row().size(width, rowHeight(detail.slotCount(), perRow)).alignCenter()
                    .justifyContent(AlignContent.FLEX_END).paddingHorizontal(ROW_INSET));
            if (detail.slotCount() > 0) {
                var grid = SlotGrid.of(perRow, detail.slotCount(), detail.slots());
                grid.layout(l -> l.alignItems(AlignItems.FLEX_END));
                addChild(grid);
            }
        }

        private boolean overLabel(double mouseX, double mouseY) {
            int left = getPositionX() + ROW_INSET;
            return mouseX >= left && mouseX < left + labelWidth && isMouseOverElement(mouseX, mouseY);
        }

        @Override
        @OnlyIn(Dist.CLIENT)
        public void drawInBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
            int left = getPositionX(), top = getPositionY(), height = getSizeHeight();
            graphics.fill(left, top, left + getSizeWidth(), top + height, light ? UITheme.SPEC_CELL_LIGHT : UITheme.SPEC_CELL_DARK);
            int x = left + ROW_INSET;
            detail.icon().draw(graphics, mouseX, mouseY, x, top + (height - ICON_SIZE) / 2, ICON_SIZE, ICON_SIZE);
            int textX = x + TEXT_LEFT, textY = UIText.centerY(top, height);
            boolean link = detail.onClick() != null;
            int color = link ? UITheme.LINK_TEXT : UITheme.TEXT;
            if (wrappedText.isEmpty()) {
                UIText.drawLeft(graphics, text, textX, textY, color);
            } else {
                var font = UIText.font();
                int firstY = UIText.centerY(top, height - font.lineHeight);
                graphics.drawString(font, wrappedText.getFirst(), textX, firstY, color, false);
                graphics.drawString(font, wrappedText.getLast(), textX, firstY + font.lineHeight, color, false);
            }
            if (link && overLabel(mouseX, mouseY)) {
                int underline = textY + UIText.GLYPH_HEIGHT;
                graphics.fill(textX, underline, textX + textWidth, underline + 1, color);
            }
            super.drawInBackground(graphics, mouseX, mouseY, partialTicks);
        }

        @Override
        @OnlyIn(Dist.CLIENT)
        public void drawInForeground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
            super.drawInForeground(graphics, mouseX, mouseY, partialTicks);
            if (overLabel(mouseX, mouseY) && gui != null && gui.getModularUIGui() != null) {
                gui.getModularUIGui().setHoverTooltip(tooltip, ItemStack.EMPTY, null, null);
            }
        }

        @Override
        @OnlyIn(Dist.CLIENT)
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            var onClick = detail.onClick();
            if (onClick != null && button == 0 && overLabel(mouseX, mouseY)) {
                playButtonClickSound();
                onClick.run();
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }
    }
}
