package com.gregtechceu.gtceu.api.pattern.predicates;

import com.gregtechceu.gtceu.api.machine.multiblockpro.assembly.StructureIssue;
import com.gregtechceu.gtceu.api.machine.multiblockpro.constraint.StructureCellPredicate;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.Predicates;
import com.gregtechceu.gtceu.data.lang.LangHandler;
import com.gregtechceu.gtceu.utils.GTUtil;

import com.lowdragmc.lowdraglib.utils.BlockInfo;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

public class SimplePredicate {

    public static final SimplePredicate ANY = new SimplePredicate(GTUtil.FAVORABLE, null, null);
    public static final SimplePredicate AIR = new SimplePredicate(blockWorldState -> blockWorldState.getBlockState().isAir(), null, null);

    @Nullable
    public Supplier<Block[]> candidates;
    public Supplier<BlockInfo> blockInfo;
    public Predicate<MultiblockState> predicate;
    public List<Component> toolTips;
    public int minCount = -1;
    public int maxCount = -1;
    public int minLayerCount = -1;
    public int maxLayerCount = -1;
    public int previewCount = -1;
    public boolean disableRenderFormed = false;
    @Nullable
    private SimplePredicate sharedOrigin;

    public SimplePredicate() {}

    public SimplePredicate(Predicate<MultiblockState> predicate, Supplier<BlockInfo> blockInfo, @Nullable Supplier<Block[]> candidates) {
        this.predicate = predicate;
        this.blockInfo = blockInfo == null ? GTUtil.NULL_SUPPLIER : blockInfo;
        this.candidates = candidates;
    }

    public SimplePredicate buildPredicate() {
        return this;
    }

    public boolean is(SimplePredicate shared) {
        return this == shared || sharedOrigin == shared;
    }

    public SimplePredicate copyShared() {
        if (getClass() != SimplePredicate.class) {
            throw new IllegalStateException("Only plain shared predicates can be copied: " + getClass().getName());
        }
        var copy = new SimplePredicate(predicate, blockInfo, candidates);
        copy.toolTips = toolTips == null ? null : new ArrayList<>(toolTips);
        copy.minCount = minCount;
        copy.maxCount = maxCount;
        copy.minLayerCount = minLayerCount;
        copy.maxLayerCount = maxLayerCount;
        copy.previewCount = previewCount;
        copy.disableRenderFormed = disableRenderFormed;
        copy.sharedOrigin = sharedOrigin == null ? this : sharedOrigin;
        return copy;
    }

    @OnlyIn(Dist.CLIENT)
    public List<Component> getToolTips(StructureCellPredicate predicates) {
        List<Component> result = new ArrayList<>();
        if (toolTips != null) {
            result.addAll(toolTips);
        }
        if (minCount == maxCount && maxCount != -1) {
            result.add(Component.translatable("gtceu.multiblock.pattern.error.limited_exact", minCount));
        } else if (minCount != maxCount && minCount != -1 && maxCount != -1) {
            result.add(Component.translatable("gtceu.multiblock.pattern.error.limited_within", minCount, maxCount));
        } else {
            if (minCount != -1) {
                result.add(LangHandler.getFromMultiLang("gtceu.multiblock.pattern.error.limited", 1, minCount));
            }
            if (maxCount != -1) {
                result.add(LangHandler.getFromMultiLang("gtceu.multiblock.pattern.error.limited", 0, maxCount));
            }
        }
        if (predicates == null) return result;
        if (predicates.isSingle()) {
            result.add(Component.translatable("gtceu.multiblock.pattern.single"));
        }
        if (predicates.hasAir()) {
            result.add(Component.translatable("gtceu.multiblock.pattern.replaceable_air"));
        }
        return result;
    }

    public boolean test(MultiblockState blockWorldState) {
        if (predicate.test(blockWorldState)) {
            return checkInnerConditions(blockWorldState);
        }
        return false;
    }

    public boolean testLimited(MultiblockState blockWorldState) {
        if (testGlobal(blockWorldState) && testLayer(blockWorldState)) {
            return checkInnerConditions(blockWorldState);
        }
        return false;
    }

    private boolean checkInnerConditions(MultiblockState blockWorldState) {
        if (disableRenderFormed) {
            blockWorldState.getMatchContext().getOrCreate(Predicates.DataKey.RENDER_MASK, LongOpenHashSet::new)
                    .add(blockWorldState.getPos().asLong());
        }
        return true;
    }

    public boolean testGlobal(MultiblockState blockWorldState) {
        if (minCount == -1 && maxCount == -1) return true;
        boolean base = predicate.test(blockWorldState);
        int count = blockWorldState.getGlobalCount().mergeInt(this, base ? 1 : 0, Integer::sum);
        if (maxCount == -1 || count <= maxCount) return base;
        blockWorldState.setIssue(StructureIssue.tooMany(this, maxCount));
        return false;
    }

    public boolean testLayer(MultiblockState blockWorldState) {
        if (minLayerCount == -1 && maxLayerCount == -1) return true;
        boolean base = predicate.test(blockWorldState);
        int count = blockWorldState.getLayerCount().mergeInt(this, base ? 1 : 0, Integer::sum);
        if (maxLayerCount == -1 || count <= maxLayerCount) return base;
        blockWorldState.setIssue(StructureIssue.tooManyInLayer(this, maxLayerCount));
        return false;
    }

    public List<ItemStack> getCandidates() {
        return candidates == null ? Collections.emptyList() : Arrays.stream(this.candidates.get()).map(SimplePredicate::toItem).filter(i -> i != Items.AIR).map(Item::getDefaultInstance).toList();
    }

    public static Item toItem(Block block) {
        if (block instanceof LiquidBlock liquidBlock) {
            return liquidBlock.getFluid().getBucket();
        } else {
            return block.asItem();
        }
    }
}
