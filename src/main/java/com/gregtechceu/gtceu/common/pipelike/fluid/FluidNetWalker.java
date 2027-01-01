package com.gregtechceu.gtceu.common.pipelike.fluid;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.cover.CoverBehavior;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidPipeProperties;
import com.gregtechceu.gtceu.api.pipenet.PipeNetWalker;
import com.gregtechceu.gtceu.api.pipenet.RouteFilter;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.common.blockentity.FluidPipeBlockEntity;
import com.gregtechceu.gtceu.common.cover.FluidFilterCover;
import com.gregtechceu.gtceu.common.cover.ShutterCover;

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
import java.util.function.Predicate;

public final class FluidNetWalker extends PipeNetWalker<FluidPipeBlockEntity, FluidPipeProperties, FluidPipeNet> {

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
    private RouteFilter<FluidStack> filters;
    private final EnumMap<Direction, Predicate<FluidStack>> nextFilters = new EnumMap<>(Direction.class);
    private Reference2ObjectOpenHashMap<FluidPipeBlockEntity, RouteState> visitedStates;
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
        walker.filters = filters;
        walker.facingToHandler = facingToHandler;
        walker.sourcePipe = sourcePipe;
        var condition = nextFilters.get(facingToNextPos);
        if (condition != null) walker.nextFilters.put(facingToNextPos, condition);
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
        // 相同属性的等长支路只扩展一次，过滤器在传输时按任一可达路径匹配
        return advanceAndRecordState(pipeTile);
    }

    private boolean advanceAndRecordState(FluidPipeBlockEntity pipeTile) {
        // 直行时只有一个出口，分叉时子 walker 只复制自己一侧的条件。
        filters = new RouteFilter<>(filters, nextFilters.isEmpty() ? null : nextFilters.values().iterator().next());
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
        var visited = ((FluidNetWalker) root).visitedStates;
        var first = visited.get(pipeTile);
        for (var state = first; state != null; state = state.next) {
            if (state.properties.equals(minProperties)) {
                state.filters.addAlternative(filters);
                return false;
            }
        }
        visited.put(pipeTile, new RouteState(minProperties, filters, first));
        return true;
    }

    @Override
    protected void checkNeighbour(FluidPipeBlockEntity pipeTile, BlockPos pipePos, Direction faceToNeighbour,
                                  @Nullable BlockEntity neighbourTile) {
        if (neighbourTile == null || (pipePos.equals(sourcePipe) && (facingToHandler == null || faceToNeighbour == facingToHandler))) {
            return;
        }
        if (GTCapabilityHelper.hasTarget(neighbourTile, faceToNeighbour.getOpposite(), AEKeyTypes.FLUIDS, StorageAccess.INSERT)) {
            inventories.add(new FluidRoutePath(pipeTile, faceToNeighbour, getWalkedBlocks(), minProperties, filters.asFilters()));
        }
    }

    private record CoverFilter(FluidFilterCover cover, IO io) implements Predicate<FluidStack> {

        @Override
        public boolean test(FluidStack stack) {
            return cover.test(io, stack);
        }
    }

    @Override
    protected boolean isValidPipe(FluidPipeBlockEntity currentPipe, FluidPipeBlockEntity neighbourPipe, BlockPos pipePos,
                                  Direction faceToNeighbour) {
        CoverBehavior thisCover = currentPipe.getCoverContainer().getCoverAtSide(faceToNeighbour);
        CoverBehavior neighbourCover = neighbourPipe.getCoverContainer().getCoverAtSide(faceToNeighbour.getOpposite());
        var out = condition(thisCover, IO.OUT);
        var in = condition(neighbourCover, IO.IN);
        if (out != null || in != null) nextFilters.put(faceToNeighbour, out == null ? in : in == null ? out : out.and(in));
        return true;
    }

    @Nullable
    private static Predicate<FluidStack> condition(@Nullable CoverBehavior cover, IO io) {
        if (cover instanceof ShutterCover shutter) return new ShutterFilter(shutter);
        return cover instanceof FluidFilterCover filter ? new CoverFilter(filter, io) : null;
    }

    private record ShutterFilter(ShutterCover shutter) implements Predicate<FluidStack> {

        @Override
        public boolean test(FluidStack stack) {
            return !shutter.isWorkingEnabled();
        }
    }

    private record RouteState(FluidPipeProperties properties, RouteFilter<FluidStack> filters, RouteState next) {}
}
