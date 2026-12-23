package com.gregtechceu.gtceu.common.pipelike.fluid;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.cover.CoverBehavior;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidPipeProperties;
import com.gregtechceu.gtceu.api.pipenet.PipeNetWalker;
import com.gregtechceu.gtceu.common.blockentity.FluidPipeBlockEntity;
import com.gregtechceu.gtceu.common.cover.FluidFilterCover;
import com.gregtechceu.gtceu.common.cover.ShutterCover;
import com.gregtechceu.gtceu.common.cover.data.FilterMode;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.fluids.FluidStack;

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

public final class FluidNetWalker extends PipeNetWalker<FluidPipeBlockEntity, FluidPipeProperties, FluidPipeNet> {

    @SuppressWarnings("unchecked")
    private static final Predicate<FluidStack>[] EMPTY_FILTERS = new Predicate[0];

    public static List<FluidRoutePath> createNetData(FluidPipeNet pipeNet, BlockPos sourcePipe, Direction sourceFacing) {
        if (!(pipeNet.getLevel().getBlockEntity(sourcePipe) instanceof FluidPipeBlockEntity)) {
            return null;
        }
        try {
            FluidNetWalker walker = new FluidNetWalker(pipeNet, sourcePipe, 1, new ArrayList<>(), null);
            walker.sourcePipe = sourcePipe;
            walker.facingToHandler = sourceFacing;
            walker.visitedStates = new Reference2ObjectOpenHashMap<>();
            walker.traversePipeNet();
            return walker.inventories;
        } catch (Exception e) {
            GTCEu.LOGGER.error("error while create net data for FluidPipeNet", e);
        }
        return null;
    }

    private FluidPipeProperties minProperties;
    private final List<FluidRoutePath> inventories;
    private final List<Predicate<FluidStack>> filters = new ArrayList<>();
    private final EnumMap<Direction, List<Predicate<FluidStack>>> nextFilters = new EnumMap<>(Direction.class);
    private Reference2ObjectOpenHashMap<FluidPipeBlockEntity, Object> visitedStates;
    private BlockPos sourcePipe;
    @Nullable
    private Direction facingToHandler;

    private FluidNetWalker(FluidPipeNet world, BlockPos sourcePipe, int distance, List<FluidRoutePath> inventories,
                           FluidPipeProperties properties) {
        super(world, sourcePipe, distance);
        this.inventories = inventories;
        this.minProperties = properties;
    }

    @NotNull
    @Override
    protected PipeNetWalker<FluidPipeBlockEntity, FluidPipeProperties, FluidPipeNet> createSubWalker(FluidPipeNet pipeNet,
                                                                                                     Direction facingToNextPos,
                                                                                                     BlockPos nextPos,
                                                                                                     int walkedBlocks) {
        FluidNetWalker walker = new FluidNetWalker(pipeNet, nextPos, walkedBlocks, inventories, minProperties);
        walker.filters.addAll(filters);
        walker.facingToHandler = facingToHandler;
        walker.sourcePipe = sourcePipe;
        List<Predicate<FluidStack>> moreFilters = nextFilters.get(facingToNextPos);
        if (moreFilters != null && !moreFilters.isEmpty()) {
            addUniqueFilters(walker.filters, moreFilters);
        }
        return walker;
    }

    @Override
    protected Class<FluidPipeBlockEntity> getBasePipeClass() {
        return FluidPipeBlockEntity.class;
    }

    @Override
    protected void checkPipe(FluidPipeBlockEntity pipeTile, BlockPos pos) {
        advanceAndRecordState(pipeTile);
    }

    @Override
    protected boolean revisitPipe(FluidPipeBlockEntity pipeTile, BlockPos pos) {
        // 等长支路汇合时仅合并路径属性与过滤条件等价的路线
        return advanceAndRecordState(pipeTile);
    }

    private boolean advanceAndRecordState(FluidPipeBlockEntity pipeTile) {
        for (List<Predicate<FluidStack>> pending : nextFilters.values()) {
            if (!pending.isEmpty()) {
                addUniqueFilters(this.filters, pending);
            }
        }
        nextFilters.clear();
        FluidPipeProperties pipeProperties = pipeTile.getNodeData();
        if (minProperties == null) {
            minProperties = pipeProperties;
        } else {
            minProperties = new FluidPipeProperties(
                    Math.min(minProperties.getThroughput(), pipeProperties.getThroughput()),
                    Math.min(minProperties.getMaxTemp(), pipeProperties.getMaxTemp()),
                    minProperties.isGasProof() && pipeProperties.isGasProof(),
                    minProperties.isCryoProof() && pipeProperties.isCryoProof(),
                    minProperties.isPlasmaProof() && pipeProperties.isPlasmaProof());
        }
        return ((FluidNetWalker) root).recordState(pipeTile, minProperties, this.filters);
    }

    @SuppressWarnings("unchecked")
    private boolean recordState(FluidPipeBlockEntity pipeTile, FluidPipeProperties properties, List<Predicate<FluidStack>> pathFilters) {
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
    private static Predicate<FluidStack>[] snapshotFilters(List<Predicate<FluidStack>> pathFilters) {
        return pathFilters.isEmpty() ? EMPTY_FILTERS : pathFilters.toArray(new Predicate[0]);
    }

    private static void addUniqueFilters(List<Predicate<FluidStack>> target, List<Predicate<FluidStack>> additions) {
        for (int i = 0; i < additions.size(); i++) {
            var filter = additions.get(i);
            if (!containsFilter(target, filter)) target.add(filter);
        }
    }

    private static boolean containsFilter(List<Predicate<FluidStack>> list, Predicate<FluidStack> candidate) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).equals(candidate)) return true;
        }
        return false;
    }

    @Override
    protected void checkNeighbour(FluidPipeBlockEntity pipeTile, BlockPos pipePos, Direction faceToNeighbour,
                                  @Nullable BlockEntity neighbourTile) {
        if (neighbourTile == null || (pipePos.equals(sourcePipe) && (facingToHandler == null || faceToNeighbour == facingToHandler))) {
            return;
        }
        if (GTCapabilityHelper.hasTarget(neighbourTile, faceToNeighbour.getOpposite(), AEKeyTypes.FLUIDS, StorageAccess.INSERT)) {
            List<Predicate<FluidStack>> filters = new ArrayList<>(this.filters);
            List<Predicate<FluidStack>> moreFilters = nextFilters.get(faceToNeighbour);
            if (moreFilters != null && !moreFilters.isEmpty()) {
                addUniqueFilters(filters, moreFilters);
            }
            inventories.add(new FluidRoutePath(pipeTile, faceToNeighbour, getWalkedBlocks(), minProperties, filters));
        }
    }

    @Override
    protected boolean isValidPipe(FluidPipeBlockEntity currentPipe, FluidPipeBlockEntity neighbourPipe, BlockPos pipePos,
                                  Direction faceToNeighbour) {
        CoverBehavior thisCover = currentPipe.getCoverContainer().getCoverAtSide(faceToNeighbour);
        CoverBehavior neighbourCover = neighbourPipe.getCoverContainer().getCoverAtSide(faceToNeighbour.getOpposite());
        List<Predicate<FluidStack>> filters = new ArrayList<>();
        if (thisCover instanceof ShutterCover shutter) {
            filters.add(new ShutterFilter(shutter));
        } else if (thisCover instanceof FluidFilterCover fluidFilterCover &&
                fluidFilterCover.getFilterMode() != FilterMode.FILTER_INSERT) {
                    filters.add(fluidFilterCover.getFluidFilter());
                }
        if (neighbourCover instanceof ShutterCover shutter) {
            filters.add(new ShutterFilter(shutter));
        } else if (neighbourCover instanceof FluidFilterCover fluidFilterCover &&
                fluidFilterCover.getFilterMode() != FilterMode.FILTER_EXTRACT) {
                    filters.add(fluidFilterCover.getFluidFilter());
                }
        if (!filters.isEmpty()) {
            nextFilters.put(faceToNeighbour, filters);
        }
        return true;
    }

    private record ShutterFilter(ShutterCover shutter) implements Predicate<FluidStack> {

        @Override
        public boolean test(FluidStack stack) {
            return !shutter.isWorkingEnabled();
        }
    }

    private record RouteState(FluidPipeProperties properties, Predicate<FluidStack>[] filters) {

        boolean matches(FluidPipeProperties otherProperties, List<Predicate<FluidStack>> otherFilters) {
            if (!Objects.equals(properties, otherProperties) || filters.length != otherFilters.size()) return false;
            for (var filter : filters) {
                if (!containsFilter(otherFilters, filter)) return false;
            }
            return true;
        }
    }
}
