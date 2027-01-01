package com.gregtechceu.gtceu.common.pipelike.item;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.cover.CoverBehavior;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.ItemPipeProperties;
import com.gregtechceu.gtceu.api.pipenet.PipeNetWalker;
import com.gregtechceu.gtceu.api.pipenet.RouteFilter;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.common.blockentity.ItemPipeBlockEntity;
import com.gregtechceu.gtceu.common.cover.ItemFilterCover;
import com.gregtechceu.gtceu.common.cover.ShutterCover;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import appeng.api.stacks.AEKeyTypes;
import appeng.api.storage.StorageAccess;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.function.Predicate;

public final class ItemNetWalker extends PipeNetWalker<ItemPipeBlockEntity, ItemPipeProperties, ItemPipeNet> {

    public static List<ItemRoutePath> createNetData(ItemPipeNet pipeNet, BlockPos sourcePipe, Direction sourceFacing) {
        if (!(pipeNet.getLevel().getBlockEntity(sourcePipe) instanceof ItemPipeBlockEntity)) {
            return null;
        }
        try {
            ItemNetWalker walker = new ItemNetWalker(pipeNet, sourcePipe, 1, new ArrayList<>(), null);
            walker.sourcePipe = sourcePipe;
            walker.facingToHandler = sourceFacing;
            walker.visitedStates = new Reference2ObjectOpenHashMap<>();
            walker.traversePipeNet();
            return walker.inventories;
        } catch (Exception e) {
            GTCEu.LOGGER.error("error while create net data for ItemPipeNet", e);
        }
        return null;
    }

    private ItemPipeProperties minProperties;
    private final List<ItemRoutePath> inventories;
    private RouteFilter<ItemStack> filters;
    private final EnumMap<Direction, Predicate<ItemStack>> nextFilters = new EnumMap<>(Direction.class);
    private Reference2ObjectOpenHashMap<ItemPipeBlockEntity, RouteState> visitedStates;
    private BlockPos sourcePipe;
    @Nullable
    private Direction facingToHandler;
    private boolean isRestricted;

    private ItemNetWalker(ItemPipeNet world, BlockPos sourcePipe, int distance, List<ItemRoutePath> inventories,
                          ItemPipeProperties properties) {
        super(world, sourcePipe, distance);
        this.inventories = inventories;
        this.minProperties = properties;
    }

    @NotNull
    @Override
    protected PipeNetWalker<ItemPipeBlockEntity, ItemPipeProperties, ItemPipeNet> createSubWalker(ItemPipeNet pipeNet,
                                                                                                  Direction facingToNextPos,
                                                                                                  BlockPos nextPos,
                                                                                                  int walkedBlocks) {
        ItemNetWalker walker = new ItemNetWalker(pipeNet, nextPos, walkedBlocks, inventories, minProperties);
        walker.facingToHandler = facingToHandler;
        walker.sourcePipe = sourcePipe;
        walker.isRestricted = isRestricted;
        walker.filters = filters;
        var condition = nextFilters.get(facingToNextPos);
        if (condition != null) walker.nextFilters.put(facingToNextPos, condition);
        return walker;
    }

    @Override
    protected Class<ItemPipeBlockEntity> getBasePipeClass() {
        return ItemPipeBlockEntity.class;
    }

    @Override
    protected void checkPipe(ItemPipeBlockEntity pipeTile, BlockPos pos) {
        advanceAndRecordState(pipeTile);
    }

    @Override
    protected boolean revisitPipe(ItemPipeBlockEntity pipeTile, BlockPos pos) {
        // 优先级取整后可能相同，受限与普通支路仍须分别保留
        return advanceAndRecordState(pipeTile);
    }

    private boolean advanceAndRecordState(ItemPipeBlockEntity pipeTile) {
        // 直行时只有一个出口，分叉时子 walker 只复制自己一侧的条件。
        filters = new RouteFilter<>(filters, nextFilters.isEmpty() ? null : nextFilters.values().iterator().next());
        nextFilters.clear();
        ItemPipeProperties pipeProperties = pipeTile.getNodeData();
        if (pipeTile.getPipeType().isRestrictive()) this.isRestricted = true;
        if (minProperties == null) {
            minProperties = pipeProperties;
        } else {
            minProperties = new ItemPipeProperties((minProperties.getPriority() + pipeProperties.getPriority()) / 2,
                    Math.min(minProperties.getTransferRate(), pipeProperties.getTransferRate()));
        }
        var visited = ((ItemNetWalker) root).visitedStates;
        var first = visited.get(pipeTile);
        for (var state = first; state != null; state = state.next) {
            if (state.restricted == isRestricted && state.properties.equals(minProperties)) {
                state.filters.addAlternative(filters);
                return false;
            }
        }
        visited.put(pipeTile, new RouteState(minProperties, isRestricted, filters, first));
        return true;
    }

    @Override
    protected void checkNeighbour(ItemPipeBlockEntity pipeTile, BlockPos pipePos, Direction faceToNeighbour,
                                  @Nullable BlockEntity neighbourTile) {
        if (neighbourTile == null || (pipePos.equals(sourcePipe) && (facingToHandler == null || faceToNeighbour == facingToHandler))) {
            return;
        }
        if (GTCapabilityHelper.hasTarget(neighbourTile, faceToNeighbour.getOpposite(), AEKeyTypes.ITEMS, StorageAccess.INSERT)) {
            inventories.add(new ItemRoutePath(pipeTile, faceToNeighbour, getWalkedBlocks(), minProperties, isRestricted, filters.asFilters()));
        }
    }

    private record CoverFilter(ItemFilterCover cover, IO io) implements Predicate<ItemStack> {

        @Override
        public boolean test(ItemStack stack) {
            return cover.test(io, stack);
        }
    }

    @Override
    protected boolean isValidPipe(ItemPipeBlockEntity currentPipe, ItemPipeBlockEntity neighbourPipe, BlockPos pipePos,
                                  Direction faceToNeighbour) {
        CoverBehavior thisCover = currentPipe.getCoverContainer().getCoverAtSide(faceToNeighbour);
        CoverBehavior neighbourCover = neighbourPipe.getCoverContainer().getCoverAtSide(faceToNeighbour.getOpposite());
        var out = condition(thisCover, IO.OUT);
        var in = condition(neighbourCover, IO.IN);
        if (out != null || in != null) nextFilters.put(faceToNeighbour, out == null ? in : in == null ? out : out.and(in));
        return true;
    }

    @Nullable
    private static Predicate<ItemStack> condition(@Nullable CoverBehavior cover, IO io) {
        if (cover instanceof ShutterCover shutter) return new ShutterFilter(shutter);
        return cover instanceof ItemFilterCover filter ? new CoverFilter(filter, io) : null;
    }

    private record ShutterFilter(ShutterCover shutter) implements Predicate<ItemStack> {

        @Override
        public boolean test(ItemStack stack) {
            return !shutter.isWorkingEnabled();
        }
    }

    private record RouteState(ItemPipeProperties properties, boolean restricted, RouteFilter<ItemStack> filters, RouteState next) {}
}
