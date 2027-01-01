package com.gregtechceu.gtceu.common.pipelike.laser;

import com.gregtechceu.gtceu.api.pipenet.Node;
import com.gregtechceu.gtceu.api.pipenet.PipeNet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.jetbrains.annotations.Nullable;

public final class LaserPipeNet extends PipeNet<LaserPipeProperties> {

    private final Long2ObjectOpenHashMap<LaserRoutePath[]> netData = new Long2ObjectOpenHashMap<>();

    public LaserPipeNet(LevelLaserPipeNet world) {
        super(world);
    }

    @Nullable
    public LaserRoutePath getNetData(long pipePos, BlockPos pos, Direction facing) {
        int side = facing == null ? 6 : facing.ordinal();
        var routes = netData.get(pipePos);
        var data = routes == null ? null : routes[side];
        if (data == null) {
            data = LaserNetWalker.createNetData(this, pos, facing);
            if (data == null) {
                // walker failed, don't cache, so it tries again on next insertion
                return null;
            }
            if (routes == null) {
                routes = new LaserRoutePath[7];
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
        if (!netData.isEmpty()) netData.clear();
    }

    @Override
    protected void transferNodeData(Long2ObjectOpenHashMap<Node<LaserPipeProperties>> transferredNodes,
                                    PipeNet<LaserPipeProperties> parentNet) {
        super.transferNodeData(transferredNodes, parentNet);
        if (!netData.isEmpty()) netData.clear();
        var parent = (LaserPipeNet) parentNet;
        if (!parent.netData.isEmpty()) parent.netData.clear();
    }

    @Override
    protected void writeNodeData(LaserPipeProperties laserPipeProperties, CompoundTag compoundTag) {}

    @Override
    protected LaserPipeProperties readNodeData(CompoundTag tagCompound) {
        return LaserPipeProperties.INSTANCE;
    }
}
