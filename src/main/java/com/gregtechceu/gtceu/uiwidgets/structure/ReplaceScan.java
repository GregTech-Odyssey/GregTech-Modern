package com.gregtechceu.gtceu.uiwidgets.structure;

import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.multiblockpro.assembly.StructureLayout;
import com.gregtechceu.gtceu.api.machine.multiblockpro.construction.StructureBuilder;
import com.gregtechceu.gtceu.api.pattern.ControllerPredicate;
import com.gregtechceu.gtceu.common.machine.owner.MachineOwner;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap;

import java.util.Set;

/**
 * 替换模式的客户端预判：按客户端世界逐格比对所选方块，得出将被替换的格子与"原方块→新方块"计数，预览高亮与建造配置页共用。
 */
@OnlyIn(Dist.CLIENT)
public final class ReplaceScan {

    public record Result(IntArrayList cells, Object2IntLinkedOpenHashMap<StructureBuilder.Swap> swaps) {}

    private ReplaceScan() {}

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
        var cells = new IntArrayList();
        var swaps = new Object2IntLinkedOpenHashMap<StructureBuilder.Swap>();
        var client = Minecraft.getInstance();
        var level = client.level;
        var player = client.player;
        var machine = controller.self();
        if (level == null || player == null || machine.getLevel() != level) return new Result(cells, swaps);
        var origin = machine.getPos();
        var front = machine.getFrontFacing();
        var up = machine.getUpwardsFacing();
        boolean mirror = flip && machine.allowFlip();
        var layoutCells = layout.cells();
        var pos = new BlockPos.MutableBlockPos();
        int count = Math.min(aligned.length, layoutCells.size());
        for (int i = 0; i < count; i++) {
            var item = aligned[i];
            if (item == null || layoutCells.get(i).predicate() instanceof ControllerPredicate) continue;
            layout.worldPos(origin, i, front, up, mirror, pos);
            if (!level.isLoaded(pos)) continue;
            var from = StructureBuilder.swapFrom(level, pos, item);
            if (from == null) continue;
            var swap = new StructureBuilder.Swap(from, item);
            if (kept.contains(swap)) continue;
            if (level.getBlockEntity(pos) instanceof MetaMachineBlockEntity holder &&
                    !MachineOwner.canBreakOwnerMachine(player, holder.getMetaMachine()))
                continue;
            cells.add(i);
            swaps.addTo(swap, 1);
        }
        return new Result(cells, swaps);
    }
}
