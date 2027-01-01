package com.gregtechceu.gtceu.uiwidgets.structure;

import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.multiblockpro.assembly.StructureLayout;
import com.gregtechceu.gtceu.api.machine.multiblockpro.construction.StructureBuilder;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * 替换模式的客户端预判：按客户端世界逐格比对所选方块，得出将被替换的格子与"原方块→新方块"计数，预览高亮与建造配置页共用。
 */
@OnlyIn(Dist.CLIENT)
public final class ReplaceScan {

    public record Result(IntArrayList cells, Object2IntLinkedOpenHashMap<StructureBuilder.Swap> swaps) {}

    private static int breakPermissionLevel = -1;

    private ReplaceScan() {}

    public static void setBreakPermissionLevel(int level) {
        breakPermissionLevel = level;
    }

    static boolean available() {
        return breakPermissionLevel >= 0;
    }

    static Item[] align(IMultiController controller, StructureLayout layout, Item[] items, boolean flip) {
        var level = Minecraft.getInstance().level;
        var machine = controller.self();
        if (level == null || machine.getLevel() != level) return items;
        return StructureBuilder.alignSwaps(level, machine.getPos(), machine.getFrontFacing(), machine.getUpwardsFacing(), flip && machine.allowFlip(), layout, items);
    }

    public static Result scan(IMultiController controller, StructureLayout layout, Item[] items, boolean flip, Set<StructureBuilder.Swap> kept) {
        return scanAligned(controller, layout, align(controller, layout, items, flip), flip, kept);
    }

    static Result scanAligned(IMultiController controller, StructureLayout layout, Item[] aligned, boolean flip, Set<StructureBuilder.Swap> kept) {
        return scanAligned(controller, layout, aligned, flip, kept, null);
    }

    static Result scanAligned(IMultiController controller, StructureLayout layout, Item[] aligned, boolean flip, Set<StructureBuilder.Swap> kept,
                              @Nullable Object2LongOpenHashMap<StructureBuilder.Swap> fingerprints) {
        var cells = new IntArrayList();
        var swaps = new Object2IntLinkedOpenHashMap<StructureBuilder.Swap>();
        var player = Minecraft.getInstance().player;
        var machine = controller.self();
        if (available() && player != null && machine.getLevel() == player.level()) {
            StructureBuilder.scanSwaps(player, controller, layout, aligned, flip && machine.allowFlip(), kept, breakPermissionLevel, (i, swap, key) -> {
                cells.add(i);
                swaps.addTo(swap, 1);
                if (fingerprints != null) fingerprints.addTo(swap, key);
            });
        }
        return new Result(cells, swaps);
    }
}
