package com.gregtechceu.gtceu.common.pipelike.item;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.cover.CoverBehavior;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.ItemPipeProperties;
import com.gregtechceu.gtceu.api.pipenet.PipeNetWalker;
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

    @SuppressWarnings("unchecked")
    private static final Predicate<ItemStack>[] EMPTY_FILTERS = new Predicate[0];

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
    private final ArrayList<Predicate<ItemStack>> filters = new ArrayList<>();
    private final EnumMap<Direction, ArrayList<Predicate<ItemStack>>> nextFilters = new EnumMap<>(Direction.class);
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
        walker.filters.addAll(filters);
        ArrayList<Predicate<ItemStack>> moreFilters = nextFilters.get(facingToNextPos);
        if (moreFilters != null && !moreFilters.isEmpty()) {
            addUniqueFilters(walker.filters, moreFilters);
        }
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
        for (ArrayList<Predicate<ItemStack>> pending : nextFilters.values()) {
            if (!pending.isEmpty()) {
                addUniqueFilters(this.filters, pending);
            }
        }
        nextFilters.clear();
        ItemPipeProperties pipeProperties = pipeTile.getNodeData();
        if (pipeTile.getPipeType().isRestrictive()) this.isRestricted = true;
        if (minProperties == null) {
            minProperties = pipeProperties;
        } else {
            minProperties = new ItemPipeProperties((minProperties.getPriority() + pipeProperties.getPriority()) / 2,
                    Math.min(minProperties.getTransferRate(), pipeProperties.getTransferRate()));
        }
        return ((ItemNetWalker) root).recordState(pipeTile, minProperties, isRestricted, this.filters);
    }

    private boolean recordState(ItemPipeBlockEntity pipeTile, ItemPipeProperties properties, boolean restricted, ArrayList<Predicate<ItemStack>> pathFilters) {
        var first = visitedStates.get(pipeTile);
        for (var state = first; state != null; state = state.next) {
            if (state.matches(properties, restricted, pathFilters)) return false;
        }
        // 同一条路线继续前进时会追加过滤器，汇合点只能保存快照。
        var snapshot = pathFilters.isEmpty() ? EMPTY_FILTERS : pathFilters.toArray(EMPTY_FILTERS);
        visitedStates.put(pipeTile, new RouteState(properties, restricted, snapshot, first));
        return true;
    }

    private static void addUniqueFilters(ArrayList<Predicate<ItemStack>> target, ArrayList<Predicate<ItemStack>> additions) {
        for (int i = 0; i < additions.size(); i++) {
            var filter = additions.get(i);
            if (!containsFilter(target, filter)) target.add(filter);
        }
    }

    private static boolean containsFilter(ArrayList<Predicate<ItemStack>> list, Predicate<ItemStack> candidate) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).equals(candidate)) return true;
        }
        return false;
    }

    @Override
    protected void checkNeighbour(ItemPipeBlockEntity pipeTile, BlockPos pipePos, Direction faceToNeighbour,
                                  @Nullable BlockEntity neighbourTile) {
        if (neighbourTile == null || (pipePos.equals(sourcePipe) && (facingToHandler == null || faceToNeighbour == facingToHandler))) {
            return;
        }
        if (GTCapabilityHelper.hasTarget(neighbourTile, faceToNeighbour.getOpposite(), AEKeyTypes.ITEMS, StorageAccess.INSERT)) {
            ArrayList<Predicate<ItemStack>> filters = new ArrayList<>(this.filters);
            ArrayList<Predicate<ItemStack>> moreFilters = nextFilters.get(faceToNeighbour);
            if (moreFilters != null && !moreFilters.isEmpty()) {
                addUniqueFilters(filters, moreFilters);
            }
            inventories.add(new ItemRoutePath(pipeTile, faceToNeighbour, getWalkedBlocks(), minProperties, isRestricted, filters));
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
        ArrayList<Predicate<ItemStack>> filters = new ArrayList<>();
        if (thisCover instanceof ShutterCover shutter) {
            filters.add(new ShutterFilter(shutter));
        } else if (thisCover instanceof ItemFilterCover filter) {
            filters.add(new CoverFilter(filter, IO.OUT));
        }
        if (neighbourCover instanceof ShutterCover shutter) {
            filters.add(new ShutterFilter(shutter));
        } else if (neighbourCover instanceof ItemFilterCover filter) {
            filters.add(new CoverFilter(filter, IO.IN));
        }
        if (!filters.isEmpty()) {
            nextFilters.put(faceToNeighbour, filters);
        }
        return true;
    }

    private record ShutterFilter(ShutterCover shutter) implements Predicate<ItemStack> {

        @Override
        public boolean test(ItemStack stack) {
            return !shutter.isWorkingEnabled();
        }
    }

    private record RouteState(ItemPipeProperties properties, boolean restricted, Predicate<ItemStack>[] filters, RouteState next) {

        boolean matches(ItemPipeProperties otherProperties, boolean otherRestricted, ArrayList<Predicate<ItemStack>> otherFilters) {
            if (restricted != otherRestricted || !properties.equals(otherProperties) || filters.length != otherFilters.size()) return false;
            for (var filter : filters) {
                if (!containsFilter(otherFilters, filter)) return false;
            }
            return true;
        }
    }
}
