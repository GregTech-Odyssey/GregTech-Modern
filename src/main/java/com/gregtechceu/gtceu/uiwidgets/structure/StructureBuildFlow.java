package com.gregtechceu.gtceu.uiwidgets.structure;

import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.multiblockpro.StructureDefinition;
import com.gregtechceu.gtceu.api.machine.multiblockpro.assembly.StructureLayout;
import com.gregtechceu.gtceu.api.machine.multiblockpro.construction.StructureBuildPlans;
import com.gregtechceu.gtceu.api.machine.multiblockpro.construction.StructureBuildUpload;
import com.gregtechceu.gtceu.api.machine.multiblockpro.construction.StructureBuilder;
import com.gregtechceu.gtceu.common.network.GTNetwork;
import com.gregtechceu.gtceu.common.network.packets.CPacketStructureBuild;
import com.gregtechceu.gtceu.uipro.UIElement;
import com.gregtechceu.gtceu.uiwidgets.patternbuilder.CarriedStock;
import com.gregtechceu.gtceu.uiwidgets.patternbuilder.PatternBuilderModel;
import com.gregtechceu.gtceu.uiwidgets.patternbuilder.PatternBuilderPanel;
import com.gregtechceu.gtceu.uiwidgets.patternbuilder.PatternBuilderScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

@OnlyIn(Dist.CLIENT)
public final class StructureBuildFlow {

    public static final String BUILD_TITLE = "gtceu.structure_build.title";
    public static final Component BUILD = Component.translatable("gtceu.structure_build.confirm");
    public static final Component INCLUDE = Component.translatable("gtceu.structure_build.include");
    public static final Component BLOCKED = Component.translatable("gtceu.structure_build.blocked");
    public static final Component DEMOLISH_CONFIRM = Component.translatable("gtceu.structure_build.demolish.confirm");
    public static final Component REPLACE_CONFIRM = Component.translatable("gtceu.structure_build.replace.confirm");

    private static final Reference2ObjectOpenHashMap<MultiblockMachineDefinition, int[]> REMEMBERED = new Reference2ObjectOpenHashMap<>();
    private static final Reference2ObjectOpenHashMap<MultiblockMachineDefinition, Choices> CHOICES = new Reference2ObjectOpenHashMap<>();
    private static final Reference2ObjectOpenHashMap<MultiblockMachineDefinition, StructureBuildPlans.Plan> SEEDED = new Reference2ObjectOpenHashMap<>();

    private record Choices(int[] values, boolean[] excluded, PatternBuilderModel model, Set<StructureBuilder.Swap> kept) {}

    @FunctionalInterface
    public interface SecondPage {

        UIElement create(StructureLayout layout, int[] values, PatternBuilderScreen.Navigator navigator, StructurePreviewScreen.Context preview);
    }

    private StructureBuildFlow() {}

    public static void clear() {
        ReplaceScan.setBreakPermissionLevel(-1);
        CHOICES.clear();
        SEEDED.clear();
    }

    public static int[] remembered(MultiblockMachineDefinition definition, StructureDefinition structure) {
        var values = REMEMBERED.get(definition);
        if (values == null || !structure.accepts(values)) {
            values = structure.defaultValues();
            REMEMBERED.put(definition, values);
        }
        return values;
    }

    public static void remember(MultiblockMachineDefinition definition, int[] values) {
        REMEMBERED.put(definition, values.clone());
    }

    public static StructurePreviewScreen.Action action(Component label, SecondPage second) {
        return new StructurePreviewScreen.Action(label, preview -> PatternBuilderScreen.open(
                navigator -> second.create(preview.layout(), preview.values(), navigator, preview)));
    }

    public static void onTerminalUse(IMultiController controller, ItemStack terminal) {
        if (StructureProjection.isProjecting(controller.self().getPos())) StructureProjection.clear();
        else openTerminal(controller, terminal);
    }

    public static boolean cancelProjection() {
        if (!StructureProjection.isActive()) return false;
        StructureProjection.clear();
        return true;
    }

    public static void openTerminal(IMultiController controller, ItemStack terminal) {
        var machine = controller.self();
        var definition = machine.getDefinition();
        var structure = definition.displayStructure();
        if (structure == null) return;
        var plan = StructureBuildPlans.get(terminal, definition);
        if (plan != null) seed(definition, structure, plan);
        var pos = machine.getPos();
        var icon = definition.asStack();
        var modes = new TerminalModes(controller, structure.tree());
        var project = new StructurePreviewScreen.Action(StructurePreviewScreen.PROJECT, preview -> {
            var layout = preview.layout();
            var chosen = chosen(definition, preview.values(), layout.excludedNodes());
            var items = chosen != null ? StructurePlans.assign(chosen, layout) : StructurePlans.preview(definition, layout).items();
            boolean flip = modes.isMirror();
            if (modes.isReplace()) items = ReplaceScan.align(controller, layout, items, flip);
            StructureProjection.project(controller, layout, items, flip);
            preview.closePreview();
        });
        StructurePreviewScreen.open(definition, structure, null, modes, project, action(StructurePreviewScreen.BUILD, (layout, values, navigator, preview) -> {
            var stock = layoutStock(Minecraft.getInstance().player, layout);
            var excluded = layout.excludedNodes();
            var choices = choices(definition, values, excluded);
            if (choices == null) {
                var model = StructurePlans.modelBuilder(icon, layout, false).build(stock);
                model.selectMinimum();
                choices = new Choices(values.clone(), excluded, model, new ObjectOpenHashSet<>());
                CHOICES.put(definition, choices);
            }
            var built = choices.model();
            var kept = choices.kept();
            boolean demolish = modes.isDemolish();
            boolean replace = modes.isReplace();
            var section = replace ? new ReplaceSection(controller, layout, built, modes.isMirror(), kept) : null;
            var panel = new PatternBuilderPanel(built, icon, icon.getHoverName(), Integer.MAX_VALUE, navigator.maxHeight(), () -> {
                var items = StructurePlans.assign(built, layout);
                if (section != null && !section.confirm(items)) return;
                int upload = StructureBuildUpload.send(definition, values, items);
                if (upload >= 0) GTNetwork.NETWORK.sendToServer(new CPacketStructureBuild(pos, values, upload, modes.buildFlags(), modes.getDemolishNodes(),
                        sent(replace, kept), section == null ? 0 : section.preview()));
                preview.closePreview();
            }, navigator::close, new PatternBuilderPanel.Footer(title -> Component.translatable(BUILD_TITLE, title),
                    demolish ? DEMOLISH_CONFIRM : replace ? REPLACE_CONFIRM : BUILD, INCLUDE, BLOCKED,
                    false, !demolish, navigator::close));
            if (section != null) panel.prependSection(section);
            return panel;
        }));
    }

    private static void seed(MultiblockMachineDefinition definition, StructureDefinition structure, StructureBuildPlans.Plan plan) {
        if (plan.equals(SEEDED.put(definition, plan)) || !structure.accepts(plan.values())) return;
        var values = plan.values().clone();
        REMEMBERED.put(definition, values);
        var full = structure.layout(values);
        var cells = full == null ? null : plan.cells(full.cells().size());
        if (cells == null) return;
        var excluded = StructureConfigView.defaultExcluded(structure.tree(), values);
        var layout = full.exclude(excluded);
        var model = StructurePlans.modelBuilder(definition.asStack(), layout, false).build(layoutStock(Minecraft.getInstance().player, layout));
        if (StructurePlans.restore(model, layout, cells)) {
            CHOICES.put(definition, new Choices(values.clone(), excluded, model, new ObjectOpenHashSet<>(plan.kept())));
        }
    }

    private static Set<StructureBuilder.Swap> sent(boolean replace, Set<StructureBuilder.Swap> kept) {
        return replace ? Set.copyOf(kept) : Set.of();
    }

    private static ReferenceOpenHashSet<Item> wantedItems(StructureLayout layout) {
        var items = new ReferenceOpenHashSet<Item>();
        for (var predicate : new ReferenceOpenHashSet<>(layout.predicates())) {
            if (predicate != null) items.addAll(StructureBuilder.candidates(predicate));
        }
        return items;
    }

    @Nullable
    public static PatternBuilderModel chosen(MultiblockMachineDefinition definition, int[] values, boolean[] excludedNodes) {
        var choices = choices(definition, values, excludedNodes);
        return choices == null ? null : choices.model();
    }

    public static Set<StructureBuilder.Swap> kept(MultiblockMachineDefinition definition, int[] values, boolean[] excludedNodes) {
        var choices = choices(definition, values, excludedNodes);
        return choices == null ? Set.of() : choices.kept();
    }

    @Nullable
    private static Choices choices(MultiblockMachineDefinition definition, int[] values, boolean[] excludedNodes) {
        var choices = CHOICES.get(definition);
        return choices != null && Arrays.equals(choices.values(), values) && sameExclusion(choices.excluded(), excludedNodes) ? choices : null;
    }

    private static boolean sameExclusion(boolean[] a, boolean[] b) {
        int length = Math.max(a.length, b.length);
        for (int i = 0; i < length; i++) {
            if ((i < a.length && a[i]) != (i < b.length && b[i])) return false;
        }
        return true;
    }

    public static Function<ItemStack, PatternBuilderModel.Stock> inventoryStock(Player player) {
        return inventoryStock(player, false, List.of());
    }

    public static Function<ItemStack, PatternBuilderModel.Stock> layoutStock(Player player, StructureLayout layout) {
        return inventoryStock(player, TerminalModes.isNetwork(), wantedItems(layout));
    }

    public static Function<ItemStack, PatternBuilderModel.Stock> inventoryStock(Player player, boolean network, Collection<Item> wanted) {
        if (player == null || player.isCreative() || !CarriedStock.request(network, wanted)) return stack -> null;
        return stack -> new PatternBuilderModel.Stock(-1, false, CarriedStock.get(stack.getItem()));
    }
}
