package com.gregtechceu.gtceu.uiwidgets.multiblock;

import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableMultiblockMachine;
import com.gregtechceu.gtceu.api.machine.multiblockpro.assembly.StructureIssue;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.tooltip.ElectricText;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.uipro.LayoutStyle;
import com.gregtechceu.gtceu.uipro.Level;
import com.gregtechceu.gtceu.uipro.UIElement;
import com.gregtechceu.gtceu.uipro.data.SyncValue;
import com.gregtechceu.gtceu.uipro.elements.ProgressBar;
import com.gregtechceu.gtceu.uipro.elements.RichText;
import com.gregtechceu.gtceu.uipro.elements.ScrollerView;
import com.gregtechceu.gtceu.uipro.elements.StatusLine;
import com.gregtechceu.gtceu.uipro.styletemplate.ScreenSprite;
import com.gregtechceu.gtceu.uipro.styletemplate.UISizes;
import com.gregtechceu.gtceu.uipro.styletemplate.UITheme;
import com.gregtechceu.gtceu.uiwidgets.display.MachineScreen;
import com.gregtechceu.gtceu.uiwidgets.icon.IdleReasonInfo;
import com.gregtechceu.gtceu.uiwidgets.recipe.RecipeIOList;
import com.gregtechceu.gtceu.uiwidgets.structure.StructureIssueOverlay;
import com.gregtechceu.gtceu.utils.FormattingUtil;

import com.lowdragmc.lowdraglib.gui.util.ClickData;
import com.lowdragmc.lowdraglib.gui.widget.Widget;

import net.minecraft.ChatFormatting;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.LongFunction;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * 标准多方块主页：一块机器显示屏（状态、进度、机器自己的读数、当前配方清单，底图按机器年代区分）+ 屏下的操作区块，按屏幕高度滚动。
 * 完整的逐行文字留在"详细信息"页签。
 */
public final class MultiblockPage {

    public static final Component STATE = Component.translatable("gtceu.gui.multiblock.state");
    public static final Component STATE_UNFORMED = Component.translatable("gtceu.gui.multiblock.state.unformed");
    public static final Component STATE_PAUSED = Component.translatable("gtceu.gui.multiblock.state.paused");
    public static final Component STATE_RUNNING = Component.translatable("gtceu.gui.multiblock.state.running");
    public static final Component STATE_WAITING = Component.translatable("gtceu.gui.multiblock.state.waiting");
    public static final Component STATE_IDLE = Component.translatable("gtceu.gui.multiblock.state.idle");
    public static final Component RECIPE_TYPE = Component.translatable("gtceu.gui.multiblock.recipe_type");
    public static final Component PROGRESS = Component.translatable("gtceu.gui.multiblock.progress");
    public static final Component PARALLEL = Component.translatable("gtceu.gui.multiblock.parallel");
    public static final Component ON = Component.translatable("gtceu.gui.multiblock.on");
    public static final Component OFF = Component.translatable("gtceu.gui.multiblock.off");
    public static final Component NO_VALUE = Component.literal("-");
    private static final ThreadLocal<Boolean> COLLECTING_SCREEN_TEXT = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static final Component NONE = Component.empty();
    private static final Long NO_ISSUE_POS = StructureIssue.NO_POS;

    private final WorkableMultiblockMachine machine;
    private RecipeIOList recipeList;
    private final MachineScreen screen = MachineScreen.create();
    private final List<Widget> sections = new ArrayList<>();
    @Nullable
    private ControlPanel controls;
    @Nullable
    private BooleanSupplier alert;
    private Component alertText = NONE;
    @Nullable
    private ReasonView reasonView;
    @Nullable
    private IssueView issueView;

    private MultiblockPage(WorkableMultiblockMachine machine) {
        this.machine = machine;
        this.recipeList = RecipeIOList.of(machine.getRecipeLogic());
        addStateLine();
        addProgressBar();
        if (machine.getAvailableRecipeTypes().length > 1) addLine(RECIPE_TYPE, recipeTypeText(machine, null));
    }

    public static MultiblockPage of(WorkableMultiblockMachine machine) {
        return new MultiblockPage(machine);
    }

    public RecipeIOList getRecipeList() {
        return recipeList;
    }

    public MultiblockPage setRecipeList(RecipeIOList list) {
        this.recipeList = list;
        return this;
    }

    public MultiblockPage setScreen(ScreenSprite sprite) {
        screen.setSprite(sprite);
        return this;
    }

    public StatusLine addLine(Component label, Supplier<Component> value) {
        return screen.addLine(label, value);
    }

    public StatusLine addReading(String templateKey, Supplier<Component> value) {
        String label = machine.isRemote() ? clientReadingLabel(templateKey) : null;
        if (!machine.isRemote() || label != null) {
            return screen.addLine(StatusLine.of(LayoutStyle.AUTO, label == null ? NONE : Component.literal(label), value));
        }
        return screen.addLine(StatusLine.sentence(LayoutStyle.AUTO, value).setFormatter(v -> Component.translatable(templateKey, v)));
    }

    @Nullable
    private static String clientReadingLabel(String templateKey) {
        String template = Language.getInstance().getOrDefault(templateKey).stripTrailing();
        int end;
        if (template.endsWith("%1$s") || template.endsWith("%1$d")) end = template.length() - 4;
        else if (template.endsWith("%s") || template.endsWith("%d")) end = template.length() - 2;
        else return null;
        String prefix = ChatFormatting.stripFormatting(template.substring(0, end));
        if (prefix == null || prefix.indexOf('%') >= 0) return null;
        int cut = prefix.length();
        while (cut > 0 && (Character.isWhitespace(prefix.charAt(cut - 1)) || prefix.charAt(cut - 1) == ':' || prefix.charAt(cut - 1) == '：')) cut--;
        return cut == 0 ? null : prefix.substring(0, cut);
    }

    public StatusLine addNumber(Component label, LongSupplier value, String unit) {
        return addLine(label, numberText(value, unit));
    }

    public StatusLine addDecimal(Component label, DoubleSupplier value, String unit) {
        return addLine(label, decimalText(value, unit));
    }

    public StatusLine addOnOff(Component label, BooleanSupplier value) {
        return addLine(label, () -> value.getAsBoolean() ? ON : OFF);
    }

    public ControlPanel getControls() {
        if (controls == null) controls = ControlPanel.of(machine);
        return controls;
    }

    public static boolean isScreenText() {
        return COLLECTING_SCREEN_TEXT.get();
    }

    public MultiblockPage addText(Consumer<List<Component>> text, BiConsumer<String, ClickData> click) {
        var richText = new RichText().darkBackground().collapseEmpty();
        richText.textSupplier(machine.isRemote() ? null : list -> {
            COLLECTING_SCREEN_TEXT.set(Boolean.TRUE);
            try {
                text.accept(list);
            } finally {
                COLLECTING_SCREEN_TEXT.set(Boolean.FALSE);
            }
        }).clickHandler(click);
        screen.addChild(richText);
        return this;
    }

    public ProgressBar addBar(Component label, int color, Supplier<ProgressBar.Progress> progress) {
        return screen.addBar(label, color, progress);
    }

    public ProgressBar addBar(Component label, IntSupplier color, Supplier<ProgressBar.Progress> progress) {
        return screen.addBar(label, color, progress);
    }

    public MultiblockPage bindAlert(BooleanSupplier condition, Component text) {
        this.alert = condition;
        this.alertText = text;
        return this;
    }

    public MultiblockPage addSection(Widget section) {
        sections.add(section);
        return this;
    }

    public UIElement build() {
        var content = UIElement.column(UISizes.CONTENT_WIDTH).layout(l -> l.gapAll(UISizes.SECTION_GAP));
        screen.addChild(recipeList);
        content.addChild(screen.getPanel());
        if (controls != null && !controls.isEmpty()) content.addChild(controls.build());
        for (var section : sections) content.addChild(section);
        var scroller = ScrollerView.page("multiblock.page", UISizes.CONTENT_WIDTH).adaptiveWidth();
        scroller.addScrollViewChild(content);
        return UIElement.column(LayoutStyle.AUTO).addChild(scroller);
    }

    private void addProgressBar() {
        var logic = machine.getRecipeLogic();
        addBar(PROGRESS, UITheme::barProgress,
                () -> logic.isIdle() || logic.getDuration() <= 0 || logic.getLastRecipe() == null && !logic.isWorking() ? ProgressBar.Progress.EMPTY : new ProgressBar.Progress(logic.getProgress(), logic.getDuration(), 0)).ticks();
    }

    public static Supplier<Component> numberText(LongSupplier value, String unit) {
        return cached(value, unit.isEmpty() ? v -> Component.literal(FormattingUtil.formatNumbers(v)) :
                v -> Component.literal(FormattingUtil.formatNumbers(v) + " " + unit));
    }

    public static Supplier<Component> decimalText(DoubleSupplier value, String unit) {
        return cached(() -> Double.doubleToLongBits(value.getAsDouble()), bits -> {
            var text = FormattingUtil.formatNumber2Places(Double.longBitsToDouble(bits));
            return Component.literal(unit.isEmpty() ? text : text + " " + unit);
        });
    }

    public static Supplier<Component> percentText(LongSupplier value) {
        return cached(value, v -> Component.literal(FormattingUtil.formatNumbers(v) + "%"));
    }

    public static Supplier<Component> fractionText(LongSupplier current, LongSupplier max, String unit) {
        return pairText(current, max, (c, m) -> {
            var value = FormattingUtil.formatNumbers(c) + " / " + FormattingUtil.formatNumbers(m);
            return Component.literal(unit.isEmpty() ? value : value + " " + unit);
        });
    }

    public static Supplier<Component> chargeText(LongSupplier current, LongSupplier max) {
        return pairText(current, max, ElectricText::chargeExact);
    }

    public static Supplier<Component> pairText(LongSupplier current, LongSupplier max, PairFormat format) {
        return new Supplier<>() {

            private long lastCurrent = Long.MIN_VALUE;
            private long lastMax = Long.MIN_VALUE;
            private Component text = NONE;

            @Override
            public Component get() {
                long c = current.getAsLong(), m = max.getAsLong();
                if (c != lastCurrent || m != lastMax) {
                    lastCurrent = c;
                    lastMax = m;
                    text = format.apply(c, m);
                }
                return text;
            }
        };
    }

    @FunctionalInterface
    public interface PairFormat {

        Component apply(long current, long max);
    }

    public static Supplier<Component> cached(LongSupplier value, LongFunction<Component> format) {
        return new Supplier<>() {

            private long last = Long.MIN_VALUE;
            private Component text = NONE;

            @Override
            public Component get() {
                long current = value.getAsLong();
                if (current != last) {
                    last = current;
                    text = format.apply(current);
                }
                return text;
            }
        };
    }

    public static <T> Supplier<Component> cachedRef(Supplier<T> value, Function<T, Component> format) {
        return new Supplier<>() {

            private boolean computed;
            @Nullable
            private T last;
            private Component text = NONE;

            @Override
            public Component get() {
                var current = value.get();
                if (!computed || current != last) {
                    computed = true;
                    last = current;
                    text = format.apply(current);
                }
                return text;
            }
        };
    }

    public static Supplier<Component> recipeTypeText(IRecipeLogicMachine machine, @Nullable Component emptyText) {
        return cachedRef(machine::getRecipeType, type -> {
            if (type == null) return NONE;
            if (emptyText != null && type == GTRecipeTypes.DUMMY_RECIPES) return emptyText;
            return Component.translatable(type.registryName.toLanguageKey());
        });
    }

    private void addStateLine() {
        var state = addLine(STATE, this::stateText).bindLevel(this::stateLevel).bindDetail(() -> reasonView().hover);
        state.addSyncValue(SyncValue.ofLong(this::issuePos, StructureIssue.NO_POS).onChanged(pos -> {
            if (machine.isRemote()) showIssue(pos);
        }));
        var detail = new RichText().darkBackground().collapseEmpty();
        detail.textSupplier(machine.isRemote() ? null : list -> {
            if (!machine.isFormed()) {
                list.addAll(issueView().lines);
                return;
            }
            var view = reasonView();
            if (view.line != null) list.add(view.line);
        });
        screen.addChild(detail);
    }

    private IssueView issueView() {
        var issue = machine.getMultiblockState().getReportedIssue();
        if (issueView == null || issueView.issue != issue) issueView = IssueView.of(issue);
        return issueView;
    }

    private Long issuePos() {
        return machine.isFormed() ? NO_ISSUE_POS : issueView().pos;
    }

    @OnlyIn(Dist.CLIENT)
    private void showIssue(long pos) {
        StructureIssueOverlay.show(machine.getPos(), pos);
    }

    private Component stateText() {
        var logic = machine.getRecipeLogic();
        if (!machine.isFormed()) return STATE_UNFORMED;
        if (!logic.isWorkingEnabled()) return STATE_PAUSED;
        if (logic.isWorking()) return alert != null && alert.getAsBoolean() ? alertText : STATE_RUNNING;
        var view = reasonView();
        return view.shown ? view.headline : STATE_IDLE;
    }

    private Level stateLevel() {
        var logic = machine.getRecipeLogic();
        if (!machine.isFormed()) return Level.ERROR;
        if (!logic.isWorkingEnabled()) return Level.WARNING;
        if (logic.isWorking()) return alert != null && alert.getAsBoolean() ? Level.WARNING : Level.GOOD;
        return reasonView().level;
    }

    private ReasonView reasonView() {
        var logic = machine.getRecipeLogic();
        int status = logic.getStatus();
        var reason = machine.isFormed() && logic.isWorkingEnabled() ? IdleReasonInfo.reasonOf(logic) : null;
        if (reasonView == null || reasonView.status != status || reasonView.reason != reason) reasonView = ReasonView.of(status, reason);
        return reasonView;
    }

    private record IssueView(@Nullable StructureIssue issue, List<Component> lines, Long pos) {

        private static IssueView of(@Nullable StructureIssue issue) {
            return new IssueView(issue, StructureIssue.lines(issue), issue == null ? NO_ISSUE_POS : Long.valueOf(issue.getPosLong()));
        }
    }

    private record ReasonView(int status, @Nullable Component reason, boolean shown, Component headline, Level level,
                              @Nullable Component line, Component hover) {

        private static ReasonView of(int status, @Nullable Component reason) {
            boolean shown = reason != null || status == RecipeLogic.WAITING;
            if (!shown) return new ReasonView(status, null, false, STATE_IDLE, Level.NORMAL, null, NONE);
            var entry = IdleReasonInfo.lookup(reason);
            var headline = IdleReasonInfo.headline(status, reason, entry);
            var level = IdleReasonInfo.level(status, reason);
            var detail = IdleReasonInfo.detail(status, reason, entry);
            if (detail == null) return new ReasonView(status, reason, true, headline, level, null, NONE);
            if (IdleReasonInfo.showsDetail(status, reason, entry)) return new ReasonView(status, reason, true, headline, level, detail, NONE);
            return new ReasonView(status, reason, true, headline, level, null, detail);
        }
    }
}
