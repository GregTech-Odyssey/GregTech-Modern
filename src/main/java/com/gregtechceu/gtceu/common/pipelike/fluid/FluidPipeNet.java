package com.gregtechceu.gtceu.common.pipelike.fluid;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidPipeProperties;
import com.gregtechceu.gtceu.api.pipenet.LevelPipeNet;
import com.gregtechceu.gtceu.api.pipenet.Node;
import com.gregtechceu.gtceu.api.pipenet.PipeNet;
import com.gregtechceu.gtceu.utils.FacingPos;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

import com.gto.fastcollection.LoopIterator;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.Comparator;
import java.util.LinkedHashMap;

public final class FluidPipeNet extends PipeNet<FluidPipeProperties> {

    private static final Routes EMPTY = new Routes(new FluidRoutePath[0]);
    private final Long2ObjectOpenHashMap<Routes[]> netData = new Long2ObjectOpenHashMap<>();

    static final class Routes {

        private static final Comparator<FluidRoutePath> BY_THROUGHPUT = Comparator.comparingInt((FluidRoutePath path) -> path.getProperties().getThroughput()).reversed();
        final LoopIterator<FluidRoutePath> paths;
        final FluidRoutePath[][] outlets;
        int next;

        Routes(FluidRoutePath[] paths) {
            this.paths = new LoopIterator<>(paths);
            if (paths.length <= 1) {
                outlets = paths.length == 0 ? new FluidRoutePath[0][] : new FluidRoutePath[][] { paths };
                return;
            }
            // 保留首次发现的出口顺序。等长支路只提供备选路径，不增加出口的轮询权重。
            var groups = LinkedHashMap.<FacingPos, ObjectArrayList<FluidRoutePath>>newLinkedHashMap(paths.length);
            for (var path : paths) {
                groups.computeIfAbsent(path.toFacingPos(), ignored -> new ObjectArrayList<>(1)).add(path);
            }
            outlets = new FluidRoutePath[groups.size()][];
            int i = 0;
            for (var group : groups.values()) {
                // 同一出口只接收一次，先尝试吞吐量较高的路径，避免小管道截断可传输量。
                if (group.size() > 1) group.sort(BY_THROUGHPUT);
                outlets[i++] = group.toArray(FluidRoutePath[]::new);
            }
        }
    }

    public FluidPipeNet(LevelPipeNet<FluidPipeProperties, ? extends PipeNet<FluidPipeProperties>> world) {
        super(world);
    }

    public LoopIterator<FluidRoutePath> getNetData(long pipePos, BlockPos pos, Direction facing) {
        return getRoutes(pipePos, pos, facing).paths;
    }

    Routes getRoutes(long pipePos, BlockPos pos, Direction facing) {
        int side = facing == null ? 6 : facing.ordinal();
        var routes = netData.get(pipePos);
        var data = routes == null ? null : routes[side];
        if (data == null) {
            var datas = FluidNetWalker.createNetData(this, pos, facing);
            if (datas == null) {
                // walker failed, don't cache so it tries again on next insertion
                return EMPTY;
            }
            data = new Routes(datas.toArray(new FluidRoutePath[0]));
            if (routes == null) {
                routes = new Routes[7];
                netData.put(pipePos, routes);
            }
            routes[side] = data;
        }
        return data;
    }

    @Override
    public void onNeighbourUpdate(BlockPos fromPos) {
        netData.clear();
    }

    @Override
    public void onPipeConnectionsUpdate() {
        netData.clear();
    }

    @Override
    protected void transferNodeData(Long2ObjectOpenHashMap<Node<FluidPipeProperties>> transferredNodes,
                                    PipeNet<FluidPipeProperties> parentNet) {
        super.transferNodeData(transferredNodes, parentNet);
        netData.clear();
        ((FluidPipeNet) parentNet).netData.clear();
    }

    @Override
    protected void writeNodeData(FluidPipeProperties nodeData, CompoundTag tagCompound) {
        tagCompound.putInt("throughput", nodeData.getThroughput());
        tagCompound.putInt("maxTemp", nodeData.getMaxTemp());
        tagCompound.putBoolean("gasProof", nodeData.isGasProof());
        tagCompound.putBoolean("cryoProof", nodeData.isCryoProof());
        tagCompound.putBoolean("plasmaProof", nodeData.isPlasmaProof());
    }

    @Override
    protected FluidPipeProperties readNodeData(CompoundTag tagCompound) {
        int throughput = tagCompound.getInt("throughput");
        // old save data only stored the throughput, fall back to the most permissive values
        int maxTemp = tagCompound.contains("maxTemp") ? tagCompound.getInt("maxTemp") : Integer.MAX_VALUE;
        boolean gasProof = !tagCompound.contains("gasProof") || tagCompound.getBoolean("gasProof");
        boolean cryoProof = tagCompound.getBoolean("cryoProof");
        boolean plasmaProof = tagCompound.getBoolean("plasmaProof");
        return new FluidPipeProperties(throughput, maxTemp, gasProof, cryoProof, plasmaProof);
    }
}
