package com.gregtechceu.gtceu.uiwidgets.patternbuilder;

import com.gregtechceu.gtceu.uipro.Horizontal;
import com.gregtechceu.gtceu.uipro.ILocalUI;
import com.gregtechceu.gtceu.uipro.LayoutStyle;
import com.gregtechceu.gtceu.uipro.Level;
import com.gregtechceu.gtceu.uipro.UIElement;
import com.gregtechceu.gtceu.uipro.elements.Button;
import com.gregtechceu.gtceu.uipro.elements.ItemCell;
import com.gregtechceu.gtceu.uipro.elements.ItemView;
import com.gregtechceu.gtceu.uipro.elements.NumberField;
import com.gregtechceu.gtceu.uipro.elements.ScrollerView;
import com.gregtechceu.gtceu.uipro.elements.Switch;
import com.gregtechceu.gtceu.uipro.elements.TextLine;
import com.gregtechceu.gtceu.uipro.elements.VirtualList;
import com.gregtechceu.gtceu.uipro.styletemplate.UISizes;
import com.gregtechceu.gtceu.uipro.styletemplate.UITheme;
import com.gregtechceu.gtceu.uipro.utils.UIPreferences;
import com.gregtechceu.gtceu.uipro.window.MachineWindow;
import com.gregtechceu.gtceu.uipro.window.Popup;
import com.gregtechceu.gtceu.uiwidgets.icon.WidgetIcons;
import com.gregtechceu.gtceu.utils.FormattingUtil;

import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import lombok.Getter;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import dev.vfyjxf.taffy.style.AlignContent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

@OnlyIn(Dist.CLIENT)
public class PatternBuilderPanel extends UIElement implements ILocalUI {

    public static final String TITLE = "gtceu.pattern_builder.title";
    public static final Component BLOCKS = Component.translatable("gtceu.pattern_builder.blocks");
    public static final Component INCLUDE = Component.translatable("gtceu.pattern_builder.include");
    public static final Component CHANGE_BLOCK = Component.translatable("gtceu.pattern_builder.change_block");
    public static final Component SELECT = Component.translatable("gtceu.pattern_builder.select");
    public static final Component SELECTED = Component.translatable("gtceu.pattern_builder.selected");
    public static final String STOCK = "gtceu.pattern_builder.stock";
    public static final String CARRIED = "gtceu.pattern_builder.carried";
    public static final Component CRAFTABLE = Component.translatable("gtceu.pattern_builder.craftable");
    public static final Component OPTIONAL = Component.translatable("gtceu.pattern_builder.optional");
    public static final Component INPUTS = Component.translatable("gtceu.pattern_builder.inputs");
    public static final Component WRITE = Component.translatable("gtceu.pattern_builder.write");
    public static final Component CANCEL = Component.translatable("gtceu.pattern_builder.cancel");
    public static final Component CANNOT_WRITE = Component.translatable("gtceu.pattern_builder.cannot_write");
    public static final String SORT_PREFERENCE = "pattern_builder.sort";
    public static final Component BACK = Component.translatable("gtceu.pattern_builder.back");
    public static final Component EXTRAS = Component.translatable("gtceu.pattern_builder.extras");
    public static final Component FAVORITE = Component.translatable("gtceu.pattern_builder.favorite");
    public static final String TOTAL = "gtceu.pattern_builder.total";
    public static final Component NO_HATCHES_ON = Component.translatable("gtceu.pattern_builder.no_hatches.on");
    public static final Component NO_HATCHES_OFF = Component.translatable("gtceu.pattern_builder.no_hatches.off");
    public static final Component NO_HATCHES_DESC = Component.translatable("gtceu.pattern_builder.no_hatches.desc");
    private static final String NO_HATCHES_PREFERENCE = "pattern_builder.no_hatches";

    public record Footer(UnaryOperator<Component> titleFormat, Component confirmText, Component includeTooltip, Component blockedReason,
                         boolean showInputs, boolean requireComplete, @Nullable Runnable back, boolean hatchToggle) {

        public static final Footer ENCODE = new Footer(TITLE, WRITE,
                INCLUDE, CANNOT_WRITE, true, false, null, true);

        public Footer(String titleFormatKey, Component confirmText, Component includeTooltip, Component blockedReason,
                      boolean showInputs, boolean requireComplete, @Nullable Runnable back, boolean hatchToggle) {
            this(title -> Component.translatable(titleFormatKey, title), confirmText, includeTooltip, blockedReason, showInputs, requireComplete, back, hatchToggle);
        }

        public Footer(UnaryOperator<Component> titleFormat, Component confirmText, Component includeTooltip, Component blockedReason,
                      boolean showInputs, boolean requireComplete, @Nullable Runnable back) {
            this(titleFormat, confirmText, includeTooltip, blockedReason, showInputs, requireComplete, back, false);
        }
    }

    private static final int COUNT_FIELD_WIDTH = 2 * UISizes.VALUE_WIDTH + 3 * UISizes.GAP + UISizes.SECTION_GAP;
    private static final int TALLY_WIDTH = 2 * UISizes.VALUE_WIDTH;
    private static final long[] COUNT_STEPS = { 1, 8 };
    private static final int ROLE_POPUP_WIDTH = UISizes.POPUP_CONTENT_WIDTH + UISizes.ICON_BUTTON_SIZE + UISizes.GAP;
    private static final int FILL_POPUP_WIDTH = ROLE_POPUP_WIDTH + UISizes.BUTTON_WIDTH + UISizes.GAP;

    public interface PopupSlot {

        PopupSlot NONE = new PopupSlot() {

            @Override
            public void toggle(String key, Supplier<Popup> factory) {}

            @Override
            public boolean isOpen(String key) {
                return false;
            }

            @Override
            public void rebuild() {}
        };

        void toggle(String key, Supplier<Popup> factory);

        boolean isOpen(String key);

        void rebuild();
    }

    private static final Component ADD_FAVORITE = Component.literal("☆ → ★  ").append(FAVORITE);
    private static final Component REMOVE_FAVORITE = Component.literal("★ → ☆  ").append(FAVORITE);

    private final PatternBuilderModel model;
    private final int inputLimit;
    private final Footer footer;
    private final UIElement extraActions = UIElement.centeredRow(UISizes.CONTROL_HEIGHT);
    private final UIElement content;
    private final UIElement actions;
    private final ScrollerView scroller;
    private final int maxHeight;
    private int chrome;
    private PopupSlot popups = PopupSlot.NONE;
    @Getter
    private PatternBuilderModel.Sort sort;
    private boolean favoritesChanged;
    private int stockVersion = CarriedStock.version();

    public PatternBuilderPanel(PatternBuilderModel model, ItemStack icon, Component title, int inputLimit, int maxHeight, Runnable onWrite,
                               Runnable onClose) {
        this(model, icon, title, inputLimit, maxHeight, onWrite, onClose, Footer.ENCODE);
    }

    public PatternBuilderPanel(PatternBuilderModel model, ItemStack icon, Component title, int inputLimit, int maxHeight, Runnable onWrite,
                               Runnable onClose, Footer footer) {
        this.model = model;
        this.inputLimit = inputLimit;
        this.footer = footer;
        this.sort = UIPreferences.get(SORT_PREFERENCE, PatternBuilderModel.Sort.STOCK);
        model.sort(sort);
        if (footer.hatchToggle() && isNoHatches()) model.clearHatches();
        setClientSideWidget();
        layout(l -> l.column().gapAll(UISizes.SECTION_GAP).paddingAll(UISizes.POPUP_PADDING).paddingBottom(UISizes.POPUP_PADDING_BOTTOM));
        setBackground(UITheme.WINDOW);

        var close = Button.glyph("×").setOnClientClick(onClose);
        close.tooltips(MachineWindow.POPUP_CLOSE);
        var titleRow = UIElement.centeredRow(UISizes.CONTROL_HEIGHT);
        if (!icon.isEmpty()) titleRow.addChild(ItemView.of(icon));
        titleRow.addChildren(TextLine.constant(LayoutStyle.AUTO, footer.titleFormat().apply(title)).layout(l -> l.flex(1)), close);

        content = new UIElement().layout(l -> l.column().widthAuto().minWidth(UISizes.POPUP_CONTENT_WIDTH).gapAll(UISizes.SECTION_GAP));
        if (!model.getFixed().isEmpty() || !model.getGroups().isEmpty()) content.addChild(blocksSection());
        var roles = model.getRoles();
        var sections = model.getSections();
        if (sections.size() > 1) {
            for (int i = 0; i < sections.size(); i++) content.addChild(sectionCard(sections.getInt(i)));
        } else {
            for (int i = 0; i < roles.size(); i++) content.addChild(roleCard(i, roles.get(i)));
        }

        var back = footer.back();
        actions = UIElement.centeredRow(UISizes.CONTROL_HEIGHT).addChildren(
                back == null ? Button.text(UISizes.BUTTON_WIDTH, CANCEL).setOnClientClick(onClose) :
                        Button.text(UISizes.BUTTON_WIDTH, BACK).setOnClientClick(back),
                UIElement.flexSpacer(),
                Button.text(UISizes.BUTTON_WIDTH, footer.confirmText()).setVariant(UITheme.ButtonVariant.CONFIRM)
                        .disabled(() -> !canWrite(), footer.blockedReason())
                        .setOnServerClick(onWrite));
        var counter = footer.showInputs() ?
                TextLine.of(LayoutStyle.AUTO, () -> INPUTS.copy().append(" " + model.getInputs().size() + " / " + inputLimit))
                        .setTextAlign(Horizontal.RIGHT).bindLevel(() -> model.getInputs().size() <= inputLimit ? Level.NORMAL : Level.ERROR) :
                null;

        this.maxHeight = maxHeight;
        chrome = UISizes.POPUP_PADDING + 2 * UISizes.CONTROL_HEIGHT + 2 * UISizes.SECTION_GAP + UISizes.POPUP_PADDING_BOTTOM +
                (counter == null ? 0 : UISizes.CONTROL_HEIGHT + UISizes.SECTION_GAP);
        scroller = new ScrollerView("pattern_builder", UISizes.POPUP_CONTENT_WIDTH, UISizes.SLOT_SIZE).adaptiveWidth();
        scroller.addScrollViewChild(content);
        scroller.setAdaptiveHeight(Math.max(UISizes.SLOT_SIZE, maxHeight - chrome));
        addChildren(titleRow, scroller);
        if (counter != null) addChild(counter);
        addChild(actions);
    }

    public PatternBuilderPanel addAction(Component text, Runnable onClick) {
        if (extraActions.getParent() == null) {
            addWidget(widgets.indexOf(actions), extraActions);
            chrome += UISizes.CONTROL_HEIGHT + UISizes.SECTION_GAP;
            scroller.setAdaptiveHeight(Math.max(UISizes.SLOT_SIZE, maxHeight - chrome));
        }
        extraActions.addChild(Button.text(LayoutStyle.AUTO, text).layout(l -> l.flex(1))
                .disabled(() -> !canWrite(), footer.blockedReason()).setOnClientClick(onClick));
        return this;
    }

    public PatternBuilderPanel prependSection(UIElement section) {
        content.addWidget(0, section);
        return this;
    }

    public void setPopupSlot(PopupSlot popups) {
        this.popups = popups;
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        int current = CarriedStock.version();
        if (current == stockVersion) return;
        stockVersion = current;
        if (sort == PatternBuilderModel.Sort.NONE) return;
        model.sortStock(sort);
        popups.rebuild();
    }

    public boolean canWrite() {
        int inputs = model.getInputs().size();
        return inputs > 0 && (!footer.showInputs() || inputs <= inputLimit) && !model.hasOverflow() && (!footer.requireComplete() || model.isComplete());
    }

    public boolean hasHatchToggle() {
        return footer.hatchToggle();
    }

    public static boolean isNoHatches() {
        return Boolean.parseBoolean(UIPreferences.get(NO_HATCHES_PREFERENCE, "false"));
    }

    public void setNoHatches(boolean noHatches) {
        UIPreferences.put(NO_HATCHES_PREFERENCE, String.valueOf(noHatches));
        if (noHatches) model.clearHatches();
        else model.selectMinimum();
        popups.rebuild();
    }

    public void setSort(PatternBuilderModel.Sort sort) {
        if (this.sort == sort) return;
        this.sort = sort;
        UIPreferences.put(SORT_PREFERENCE, sort);
        model.sort(sort);
        popups.rebuild();
    }

    private Button selectButton(String key, Supplier<Popup> factory) {
        var button = Button.icon(UITheme.ARROW_RIGHT).setOnClientClick(() -> {
            if (favoritesChanged && !popups.isOpen(key)) {
                model.sort(sort);
                favoritesChanged = false;
            }
            popups.toggle(key, factory);
        });
        button.setSelected(() -> popups.isOpen(key));
        button.tooltips(SELECT);
        return button;
    }

    private UIElement blocksSection() {
        var section = UIElement.section();
        section.addChild(TextLine.constant(LayoutStyle.AUTO, BLOCKS));
        boolean choices = !model.getGroups().isEmpty();
        var fixed = model.getFixed();
        if (!fixed.isEmpty()) {
            section.addChild(new VirtualList(1, UISizes.SLOT_SIZE, UISizes.GAP, fixed::size, index -> {
                var entry = fixed.get(index);
                var row = itemRow(Switch.of(entry::isIncluded, entry::setIncluded), ItemCell.constant(entry.getStack()), entry::getStack,
                        entry::getCount, countText(entry::getCount));
                if (choices) row.addChild(UIElement.spacer(UISizes.ICON_BUTTON_SIZE, UISizes.ICON_BUTTON_SIZE));
                return row;
            }));
        }
        var groups = model.getGroups();
        for (int i = 0; i < groups.size(); i++) {
            var group = groups.get(i);
            var row = itemRow(Switch.of(group::isIncluded, group::setIncluded), ItemCell.of(group::getFillStack),
                    group::getFillStack, group::getFillCount, countText(group::getFillCount));
            row.addChild(selectButton("group." + i, () -> fillPopup(group)));
            section.addChild(row);
        }
        return section;
    }

    private UIElement roleCard(int index, PatternBuilderModel.Role role) {
        var section = UIElement.section();
        section.addChild(UIElement.centeredRow(UISizes.CONTROL_HEIGHT).addChildren(
                TextLine.constant(LayoutStyle.AUTO, role.getName()).layout(l -> l.flex(1)),
                TextLine.of(TALLY_WIDTH, () -> tallyText(role)).setTextAlign(Horizontal.RIGHT).bindLevel(() -> roleLevel(role)),
                selectButton("role." + index, () -> rolePopup(role))));
        return section;
    }

    private UIElement sectionCard(int section) {
        var card = UIElement.section();
        card.addChild(TextLine.constant(LayoutStyle.AUTO, model.getSectionTitle(section)));
        var roles = model.getRoles();
        for (int i = 0; i < roles.size(); i++) {
            var role = roles.get(i);
            if (role.getCandidates(section).isEmpty()) continue;
            var tally = TextLine.of(TALLY_WIDTH, () -> tallyText(role, section)).setTextAlign(Horizontal.RIGHT).bindLevel(() -> roleLevel(role));
            tally.tooltips(Component.translatable(TOTAL, tallyText(role)));
            card.addChild(UIElement.centeredRow(UISizes.CONTROL_HEIGHT).addChildren(
                    TextLine.constant(LayoutStyle.AUTO, role.getName()).layout(l -> l.flex(1)), tally,
                    selectButton("role." + i + "." + section, () -> rolePopup(role, section))));
        }
        return card;
    }

    private Popup rolePopup(PatternBuilderModel.Role role) {
        return rolePopup(role, -1);
    }

    private Popup rolePopup(PatternBuilderModel.Role role, int part) {
        Supplier<List<PatternBuilderModel.Candidate>> list = () -> part < 0 ? role.getCandidates() : role.getCandidates(part);
        return Popup.of(() -> Component.empty().append(role.getName()).append("  ").append(part < 0 ? tallyText(role) : tallyText(role, part)), column -> {
            var section = UIElement.section();
            section.layout(l -> l.minWidth(ROLE_POPUP_WIDTH));
            section.addChild(new VirtualList(1, UISizes.SLOT_SIZE, UISizes.GAP, () -> list.get().size(), index -> {
                var candidates = list.get();
                var candidate = candidates.get(index);
                var field = NumberField.ofInt(COUNT_FIELD_WIDTH, candidate::getSelected, candidate::setSelected, () -> 0, candidate::getMax).setSteps(COUNT_STEPS);
                var trailing = UIElement.centeredRow(UISizes.SLOT_SIZE).addChildren(favorite(candidate.getStack()), field);
                var row = itemRow(null, ItemCell.constant(candidate.getStack()), candidate::getStack,
                        () -> Math.max(candidate.getSelected(), 1), trailing);
                return favoriteRow(row, candidate.getStack(), index > 0 && model.isPinned(candidates.get(index - 1).getStack()));
            }));
            column.addChild(section);
        });
    }

    private UIElement favoriteRow(UIElement row, ItemStack stack, boolean previousPinned) {
        var item = stack.getItem();
        boolean divider = previousPinned && !model.isPinned(stack);
        row.setBackground(new IGuiTexture() {

            @Override
            public void draw(GuiGraphics graphics, int mouseX, int mouseY, float x, float y, int width, int height) {
                int left = (int) x;
                int top = (int) y;
                if (PatternFavorites.isFavorite(item)) graphics.fill(left, top, left + width, top + height, 0x30FFCA48);
                if (divider) graphics.fill(left, top - 1, left + width, top, 0xA0D19B36);
            }
        });
        return row;
    }

    private Button favorite(ItemStack stack) {
        var item = stack.getItem();
        var star = Button.icon((graphics, mouseX, mouseY, x, y, width, height) -> {
            boolean hover = mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
            if (hover) graphics.fill((int) x, (int) y, (int) x + width, (int) y + height, 0x60FFEA60);
            var icon = PatternFavorites.isFavorite(item) ? WidgetIcons.FAVORITE_ON : WidgetIcons.FAVORITE_OFF;
            icon.draw(graphics, mouseX, mouseY, x, y, width, height);
        });
        star.bindTooltip(() -> PatternFavorites.isFavorite(item) ? REMOVE_FAVORITE : ADD_FAVORITE);
        return star.setOnClientClick(() -> {
            PatternFavorites.toggle(item);
            favoritesChanged = true;
        });
    }

    private Popup fillPopup(PatternBuilderModel.Group group) {
        return Popup.of(() -> CHANGE_BLOCK, column -> {
            var section = UIElement.section();
            section.layout(l -> l.minWidth(FILL_POPUP_WIDTH));
            var fills = group.getSortedFills();
            section.addChild(new VirtualList(1, UISizes.SLOT_SIZE, UISizes.GAP, fills::size, index -> {
                var stack = fills.get(index);
                var candidate = group.getFillCandidate(stack);
                var choose = Button.of(UISizes.BUTTON_WIDTH).bindClientText(() -> (group.getFillStack() == stack ? SELECTED : SELECT).getString())
                        .bindClientVariant(() -> group.getFillStack() == stack ? UITheme.ButtonVariant.CONFIRM : UITheme.ButtonVariant.DEFAULT)
                        .setOnServerClick(() -> {
                            group.setFill(stack);
                            popups.rebuild();
                        });
                var trailing = UIElement.centeredRow(UISizes.SLOT_SIZE);
                trailing.addChild(favorite(stack));
                if (group.getFillStack() == stack && group.isFillAdjustable()) {
                    trailing.addChild(NumberField.ofInt(COUNT_FIELD_WIDTH, group::getFillCount, group::setFillCount, () -> 0, group::getFreeCount)
                            .setSteps(COUNT_STEPS));
                } else if (group.getFillStack() == stack || candidate == null) {
                    trailing.addChild(TextLine.of(COUNT_FIELD_WIDTH, () -> Component.literal("×" + group.getFillCount())).setTextAlign(Horizontal.RIGHT));
                } else {
                    trailing.addChild(NumberField.ofInt(COUNT_FIELD_WIDTH, candidate::getSelected, candidate::setSelected, () -> 0, candidate::getMax).setSteps(COUNT_STEPS));
                }
                trailing.addChild(choose);
                IntSupplier need = group.getFillStack() == stack || candidate == null ? group::getFillCount : () -> Math.max(candidate.getSelected(), 1);
                var row = itemRow(null, ItemCell.constant(stack), () -> stack, need, trailing);
                return favoriteRow(row, stack, index > 0 && model.isPinned(fills.get(index - 1)));
            }));
            column.addChild(section);
            var extras = group.getExtras();
            if (extras.isEmpty()) return;
            var extraSection = UIElement.section();
            extraSection.addChild(TextLine.constant(LayoutStyle.AUTO, EXTRAS));
            extraSection.addChild(new VirtualList(1, UISizes.SLOT_SIZE, UISizes.GAP, extras::size, index -> {
                var candidate = extras.get(index);
                var field = NumberField.ofInt(COUNT_FIELD_WIDTH, candidate::getSelected, candidate::setSelected, () -> 0, candidate::getMax).setSteps(COUNT_STEPS);
                return itemRow(null, ItemCell.constant(candidate.getStack()), candidate::getStack,
                        () -> Math.max(candidate.getSelected(), 1), field);
            }));
            column.addChild(extraSection);
        });
    }

    private UIElement itemRow(Switch include, ItemCell cell, Supplier<ItemStack> stack, IntSupplier need, Widget trailing) {
        var names = new UIElement().layout(l -> l.column().flex(1).minWidth(0).justifyContent(AlignContent.CENTER))
                .addChildren(TextLine.of(LayoutStyle.AUTO, () -> plainName(stack.get())),
                        TextLine.of(LayoutStyle.AUTO, () -> stockText(stack.get())).styled()
                                .bindLevel(() -> stockLevel(stack.get(), need.getAsInt())));
        var row = UIElement.centeredRow(UISizes.SLOT_SIZE);
        if (include != null) {
            include.tooltips(footer.includeTooltip());
            row.addChild(include);
        }
        return row.addChildren(cell, names, trailing);
    }

    private static TextLine countText(IntSupplier count) {
        return TextLine.of(UISizes.VALUE_WIDTH, () -> Component.literal("×" + count.getAsInt())).setTextAlign(Horizontal.RIGHT);
    }

    private static Component plainName(ItemStack stack) {
        return Component.literal(ChatFormatting.stripFormatting(stack.getHoverName().getString()));
    }

    private Component stockText(ItemStack stack) {
        var stock = model.getStock(stack);
        if (stock == null) return Component.empty();
        var text = Component.empty();
        if (stock.stored() >= 0) text.append(Component.translatable(STOCK, FormattingUtil.formatNumberReadable(stock.stored())));
        if (stock.carried() >= 0) {
            if (stock.stored() >= 0) text.append(" · ");
            text.append(Component.translatable(CARRIED, FormattingUtil.formatNumberReadable(stock.carried())));
        }
        if (stock.craftable()) {
            text.append(" · ").append(CRAFTABLE.copy().withStyle(style -> style.withColor(UITheme.STATUS_TEXT_WARNING & 0xFFFFFF)));
        }
        return text;
    }

    private Level stockLevel(ItemStack stack, int need) {
        var stock = model.getStock(stack);
        if (stock == null) return Level.NORMAL;
        return stock.total() >= need ? Level.GOOD : Level.ERROR;
    }

    private static Component tallyText(PatternBuilderModel.Role role) {
        var requirement = requirement(role);
        return Component.literal(role.getTally() + " / ").append(requirement.isEmpty() ? OPTIONAL : Component.literal(requirement));
    }

    private static Component tallyText(PatternBuilderModel.Role role, int section) {
        var requirement = requirement(role);
        return Component.literal(role.getTally(section) + " / ").append(requirement.isEmpty() ? OPTIONAL : Component.literal(requirement));
    }

    private static Level roleLevel(PatternBuilderModel.Role role) {
        if (role.isRequired()) return role.isSatisfied() ? Level.GOOD : Level.ERROR;
        return role.isSatisfied() ? Level.NORMAL : Level.ERROR;
    }

    private static String requirement(PatternBuilderModel.Role role) {
        int min = role.getMin(), max = role.getMaxCount();
        if (min > 0 && max >= 0) return min == max ? String.valueOf(min) : min + "~" + max;
        if (min > 0) return "≥" + min;
        if (max >= 0) return "≤" + max;
        return "";
    }
}
