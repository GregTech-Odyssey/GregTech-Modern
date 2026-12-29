package com.gregtechceu.gtceu.common.pipelike.fluid;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidPipeProperties;
import com.gregtechceu.gtceu.api.pipenet.LevelPipeNet;
import com.gregtechceu.gtceu.api.pipenet.Node;
import com.gregtechceu.gtceu.api.pipenet.PipeNet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

import com.gto.fastcollection.LoopIterator;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

public final class FluidPipeNet extends PipeNet<FluidPipeProperties> {

    private static final Routes EMPTY = new Routes(new FluidRoutePath[0]);
    private final Long2ObjectOpenHashMap<Routes[]> netData = new Long2ObjectOpenHashMap<>();

    static final class Routes {

        final LoopIterator<FluidRoutePath> paths;
        int next;

        Routes(FluidRoutePath[] paths) {
            this.paths = new LoopIterator<>(paths);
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
