package com.gregtechceu.gtceu.common.pipelike.item;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.ItemPipeProperties;
import com.gregtechceu.gtceu.api.pipenet.LevelPipeNet;
import com.gregtechceu.gtceu.api.pipenet.Node;
import com.gregtechceu.gtceu.api.pipenet.PipeNet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

import com.gto.fastcollection.LoopIterator;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;

public final class ItemPipeNet extends PipeNet<ItemPipeProperties> {

    private static final ItemRoutePath[] EMPTY_ROUTES = new ItemRoutePath[0];
    private static final RouteSet EMPTY_ROUTE_SET = new RouteSet(new LoopIterator<>(EMPTY_ROUTES), EMPTY_ROUTES, EMPTY_ROUTES);

    // 按 (pipePos, entrySide) 缓存完整/非受限/受限三组路线，所有网络拓扑或邻居变更时整体清空
    private final Long2ObjectOpenHashMap<RouteSet[]> netData = new Long2ObjectOpenHashMap<>();
    // 防止外部包装型 IKeyHandler 回调形成递归传输
    @Getter
    @Setter
    private boolean transferringItem;

    public ItemPipeNet(LevelPipeNet<ItemPipeProperties, ? extends PipeNet<ItemPipeProperties>> world) {
        super(world);
    }

    public LoopIterator<ItemRoutePath> getNetData(long pipePos, BlockPos pos, @Nullable Direction facing) {
        return getRouteSet(pipePos, pos, facing).all;
    }

    public ItemRoutePath[] getNetData(long pipePos, BlockPos pos, @Nullable Direction facing, ItemRoutePathSet set) {
        var routes = getRouteSet(pipePos, pos, facing);
        return switch (set) {
            case FULL -> routes.all.array;
            case NONRESTRICTED -> routes.nonRestricted;
            case RESTRICTED -> routes.restricted;
        };
    }

    private RouteSet getRouteSet(long pipePos, BlockPos pos, @Nullable Direction facing) {
        int side = facing == null ? 6 : facing.ordinal();
        var bySide = netData.get(pipePos);
        var data = bySide == null ? null : bySide[side];
        if (data == null) {
            var datas = ItemNetWalker.createNetData(this, pos, facing);
            if (datas == null) {
                // walker failed, don't cache so it tries again on next insertion
                return EMPTY_ROUTE_SET;
            }
            datas.sort(Comparator.comparingInt(inv -> inv.getTargetPipe().isBlocked(inv.getTargetFacing()) ? 0 : inv.getProperties().getPriority()));
            data = RouteSet.of(datas.toArray(new ItemRoutePath[0]));
            if (bySide == null) {
                bySide = new RouteSet[7];
                netData.put(pipePos, bySide);
            }
            bySide[side] = data;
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
    protected void transferNodeData(Long2ObjectOpenHashMap<Node<ItemPipeProperties>> transferredNodes,
                                    PipeNet<ItemPipeProperties> parentNet) {
        super.transferNodeData(transferredNodes, parentNet);
        netData.clear();
        ((ItemPipeNet) parentNet).netData.clear();
    }

    @Override
    protected void writeNodeData(ItemPipeProperties nodeData, CompoundTag tagCompound) {
        tagCompound.putInt("Resistance", nodeData.getPriority());
        tagCompound.putFloat("Rate", nodeData.getTransferRate());
    }

    @Override
    protected ItemPipeProperties readNodeData(CompoundTag tagCompound) {
        return new ItemPipeProperties(tagCompound.getInt("Resistance"), tagCompound.getFloat("Rate"));
    }

    private record RouteSet(LoopIterator<ItemRoutePath> all, ItemRoutePath[] nonRestricted, ItemRoutePath[] restricted) {

        private static RouteSet of(ItemRoutePath[] all) {
            if (all.length == 0) return EMPTY_ROUTE_SET;
            int restrictedCount = 0;
            for (var route : all) {
                if (route.isRestrictive()) restrictedCount++;
            }
            var loop = new LoopIterator<>(all);
            if (restrictedCount == 0) return new RouteSet(loop, all, EMPTY_ROUTES);
            if (restrictedCount == all.length) return new RouteSet(loop, EMPTY_ROUTES, all);
            var nonRestricted = new ItemRoutePath[all.length - restrictedCount];
            var restricted = new ItemRoutePath[restrictedCount];
            int nr = 0;
            int r = 0;
            for (var route : all) {
                if (route.isRestrictive()) restricted[r++] = route;
                else nonRestricted[nr++] = route;
            }
            return new RouteSet(loop, nonRestricted, restricted);
        }
    }
}
