package com.gregtechceu.gtceu.common.pipelike.item;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.cover.CoverBehavior;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.ItemPipeProperties;
import com.gregtechceu.gtceu.api.pipenet.PipeNetWalker;
import com.gregtechceu.gtceu.common.blockentity.ItemPipeBlockEntity;
import com.gregtechceu.gtceu.common.cover.ItemFilterCover;
import com.gregtechceu.gtceu.common.cover.ShutterCover;
import com.gregtechceu.gtceu.common.cover.data.FilterMode;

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
import java.util.Objects;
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
    private final List<Predicate<ItemStack>> filters = new ArrayList<>();
    private final EnumMap<Direction, List<Predicate<ItemStack>>> nextFilters = new EnumMap<>(Direction.class);
    private Reference2ObjectOpenHashMap<ItemPipeBlockEntity, Object> visitedStates;
    private BlockPos sourcePipe;
    @Nullable
    private Direction facingToHandler;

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
        walker.filters.addAll(filters);
        List<Predicate<ItemStack>> moreFilters = nextFilters.get(facingToNextPos);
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
        // 等长支路汇合时仅合并路径属性与过滤条件等价的路线
        return advanceAndRecordState(pipeTile);
    }

    private boolean advanceAndRecordState(ItemPipeBlockEntity pipeTile) {
        for (List<Predicate<ItemStack>> pending : nextFilters.values()) {
            if (!pending.isEmpty()) {
                addUniqueFilters(this.filters, pending);
            }
        }
        nextFilters.clear();
        ItemPipeProperties pipeProperties = pipeTile.getNodeData();
        if (minProperties == null) {
            minProperties = pipeProperties;
        } else {
            minProperties = new ItemPipeProperties((minProperties.getPriority() + pipeProperties.getPriority()) / 2,
                    Math.min(minProperties.getTransferRate(), pipeProperties.getTransferRate()));
        }
        return ((ItemNetWalker) root).recordState(pipeTile, minProperties, this.filters);
    }

    @SuppressWarnings("unchecked")
    private boolean recordState(ItemPipeBlockEntity pipeTile, ItemPipeProperties properties, List<Predicate<ItemStack>> pathFilters) {
        Object existing = visitedStates.get(pipeTile);
        if (existing == null) {
            visitedStates.put(pipeTile, new RouteState(properties, snapshotFilters(pathFilters)));
            return true;
        }
        if (existing instanceof RouteState single) {
            if (single.matches(properties, pathFilters)) return false;
            var list = new ArrayList<RouteState>(2);
            list.add(single);
            list.add(new RouteState(properties, snapshotFilters(pathFilters)));
            visitedStates.put(pipeTile, list);
            return true;
        }
        var states = (ArrayList<RouteState>) existing;
        for (int i = 0; i < states.size(); i++) {
            if (states.get(i).matches(properties, pathFilters)) return false;
        }
        states.add(new RouteState(properties, snapshotFilters(pathFilters)));
        return true;
    }

    @SuppressWarnings("unchecked")
    private static Predicate<ItemStack>[] snapshotFilters(List<Predicate<ItemStack>> pathFilters) {
        return pathFilters.isEmpty() ? EMPTY_FILTERS : pathFilters.toArray(new Predicate[0]);
    }

    private static void addUniqueFilters(List<Predicate<ItemStack>> target, List<Predicate<ItemStack>> additions) {
        for (int i = 0; i < additions.size(); i++) {
            var filter = additions.get(i);
            if (!containsFilter(target, filter)) target.add(filter);
        }
    }

    private static boolean containsFilter(List<Predicate<ItemStack>> list, Predicate<ItemStack> candidate) {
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
            List<Predicate<ItemStack>> filters = new ArrayList<>(this.filters);
            List<Predicate<ItemStack>> moreFilters = nextFilters.get(faceToNeighbour);
            if (moreFilters != null && !moreFilters.isEmpty()) {
                addUniqueFilters(filters, moreFilters);
            }
            inventories.add(new ItemRoutePath(pipeTile, faceToNeighbour, getWalkedBlocks(), minProperties, filters));
        }
    }

    @Override
    protected boolean isValidPipe(ItemPipeBlockEntity currentPipe, ItemPipeBlockEntity neighbourPipe, BlockPos pipePos,
                                  Direction faceToNeighbour) {
        CoverBehavior thisCover = currentPipe.getCoverContainer().getCoverAtSide(faceToNeighbour);
        CoverBehavior neighbourCover = neighbourPipe.getCoverContainer().getCoverAtSide(faceToNeighbour.getOpposite());
        List<Predicate<ItemStack>> filters = new ArrayList<>();
        if (thisCover instanceof ShutterCover shutter) {
            filters.add(new ShutterFilter(shutter));
        } else if (thisCover instanceof ItemFilterCover itemFilterCover &&
                itemFilterCover.getFilterMode() != FilterMode.FILTER_INSERT) {
                    filters.add(itemFilterCover.getItemFilter());
                }
        if (neighbourCover instanceof ShutterCover shutter) {
            filters.add(new ShutterFilter(shutter));
        } else if (neighbourCover instanceof ItemFilterCover itemFilterCover &&
                itemFilterCover.getFilterMode() != FilterMode.FILTER_EXTRACT) {
                    filters.add(itemFilterCover.getItemFilter());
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

    private record RouteState(ItemPipeProperties properties, Predicate<ItemStack>[] filters) {

        boolean matches(ItemPipeProperties otherProperties, List<Predicate<ItemStack>> otherFilters) {
            if (!Objects.equals(properties, otherProperties) || filters.length != otherFilters.size()) return false;
            for (var filter : filters) {
                if (!containsFilter(otherFilters, filter)) return false;
            }
            return true;
        }
    }
}
