package com.gregtechceu.gtceu.api.machine.steam;

import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.ISteamContainer;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.trait.ICapabilityTrait;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.utils.GTUtil;
import com.gregtechceu.gtceu.utils.cache.BlockEntityDirectionCache;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import appeng.api.stacks.AEFluidKey;
import org.jetbrains.annotations.Nullable;

/**
 * 相邻蒸汽容器之间的传输：压力高的一方向相邻容器推送，同压时按存量平衡。
 */
public final class SteamTransfer {

    @Nullable
    private static AEFluidKey exhaustKey;

    private SteamTransfer() {}

    @Nullable
    private static AEFluidKey exhaustKey() {
        var key = exhaustKey;
        if (key == null) exhaustKey = key = AEFluidKey.of(GTMaterials.ExhaustSteam.getFluid());
        return key;
    }

    /**
     * 向单个方向相邻的蒸汽容器推送蒸汽。
     */
    public static long push(ISteamContainer source, MetaMachine machine, Direction side) {
        if (source.getFluidStored() <= 0) return 0;
        if (source instanceof ICapabilityTrait trait && !trait.canCapOutput()) return 0;
        return pushSide(source, machine.holder.blockEntityDirectionCache, machine.getLevel(), machine.getPos(), side);
    }

    /**
     * 向指定方向相邻的蒸汽容器推送蒸汽。
     */
    public static long push(ISteamContainer source, MetaMachine machine, Direction... sides) {
        if (source.getFluidStored() <= 0) return 0;
        if (source instanceof ICapabilityTrait trait && !trait.canCapOutput()) return 0;
        var cache = machine.holder.blockEntityDirectionCache;
        var level = machine.getLevel();
        var pos = machine.getPos();
        long pushed = 0;
        for (int i = 0; i < sides.length; i++) {
            pushed += pushSide(source, cache, level, pos, sides[i]);
        }
        return pushed;
    }

    /**
     * 向六个方向相邻的蒸汽容器推送蒸汽。
     */
    public static long pushAll(ISteamContainer source, MetaMachine machine) {
        return push(source, machine, GTUtil.DIRECTIONS);
    }

    /**
     * 向除指定方向（以及可选的底面）以外的方向推送蒸汽。
     */
    public static long pushAllExcept(ISteamContainer source, MetaMachine machine, @Nullable Direction excluded, boolean skipDown) {
        if (source.getFluidStored() <= 0) return 0;
        if (source instanceof ICapabilityTrait trait && !trait.canCapOutput()) return 0;
        var cache = machine.holder.blockEntityDirectionCache;
        var level = machine.getLevel();
        var pos = machine.getPos();
        var directions = GTUtil.DIRECTIONS;
        long pushed = 0;
        for (int i = 0; i < directions.length; i++) {
            var side = directions[i];
            if (side == excluded || (skipDown && side == Direction.DOWN)) continue;
            pushed += pushSide(source, cache, level, pos, side);
        }
        return pushed;
    }

    private static long pushSide(ISteamContainer source, BlockEntityDirectionCache cache, Level level, BlockPos pos, Direction side) {
        var blockEntity = cache.getAdjacentBlockEntity(level, pos, side);
        if (blockEntity == null) return 0;
        // 每次都重新查找能力：超压/机器状态变化时旧引用可能已经失效；乏汽走独立能力类
        var target = source.getFluidKey() == exhaustKey() ?
                GTCapabilityHelper.getExhaustSteamContainer(blockEntity, side.getOpposite()) :
                GTCapabilityHelper.getSteamContainer(blockEntity, side.getOpposite());
        if (target == null || target == source) return 0;
        if (target instanceof ICapabilityTrait trait && !trait.canCapInput()) return 0;
        return transfer(source, target);
    }

    /**
     * 单次定向传输：只有同种流体、压力更高（或同压但存量更多）且对方还有空间时才流动。
     */
    public static long transfer(ISteamContainer from, ISteamContainer to) {
        if (from == to) return 0;
        if (from.getFluidKey() != to.getFluidKey()) return 0;
        long fromStored = from.getFluidStored();
        if (fromStored <= 0) return 0;
        long fromPressure = from.getPressure();
        long toPressure = to.getPressure();
        long toStored = to.getFluidStored();
        boolean flows = fromPressure > toPressure || (fromPressure == toPressure && fromStored > toStored);
        if (!flows) return 0;
        long amount = to.getCapacity() - toStored;
        if (amount <= 0) return 0;
        if (amount > fromStored) amount = fromStored;
        long accepted = to.addSteam(fromPressure, amount, from.getSteamEnergyPerMb(), false);
        if (accepted <= 0) return 0;
        return from.removeFluid(fromPressure, accepted, false);
    }
}
