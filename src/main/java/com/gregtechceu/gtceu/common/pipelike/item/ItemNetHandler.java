package com.gregtechceu.gtceu.common.pipelike.item;

import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.ICoverable;
import com.gregtechceu.gtceu.api.cover.CoverBehavior;
import com.gregtechceu.gtceu.api.cover.filter.ItemFilter;
import com.gregtechceu.gtceu.api.cover.filter.SimpleItemFilter;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.transfer.key.IKeyHandler;
import com.gregtechceu.gtceu.api.transfer.key.KeyInventory;
import com.gregtechceu.gtceu.api.transfer.key.Keys;
import com.gregtechceu.gtceu.common.blockentity.ItemPipeBlockEntity;
import com.gregtechceu.gtceu.common.cover.ConveyorCover;
import com.gregtechceu.gtceu.common.cover.ItemFilterCover;
import com.gregtechceu.gtceu.common.cover.RobotArmCover;
import com.gregtechceu.gtceu.common.cover.data.DistributionMode;
import com.gregtechceu.gtceu.common.cover.data.FilterMode;
import com.gregtechceu.gtceu.utils.FacingPos;

import net.minecraft.core.Direction;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AEKeyTypes;
import com.gto.fastcollection.fastutil.O2IOpenCacheHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Iterator;
import java.util.function.ToIntFunction;

public final class ItemNetHandler implements IKeyHandler<AEItemKey> {

    @Getter
    private ItemPipeNet net;
    private final ItemPipeBlockEntity pipe;
    @Getter
    private final Direction facing;
    private final O2IOpenCacheHashMap<FacingPos> simulatedTransfersGlobalRoundRobin = new O2IOpenCacheHashMap<>();
    private int simulatedTransfers = 0;
    private final KeyInventory<AEItemKey> testHandler = KeyInventory.items(1, Long.MAX_VALUE, false);
    private ItemRoutePath[] sortRoutes = new ItemRoutePath[0];
    private int[] sortScores = new int[0];

    public ItemNetHandler(ItemPipeNet net, ItemPipeBlockEntity pipe, Direction facing) {
        this.net = net;
        this.pipe = pipe;
        this.facing = facing;
    }

    public void updateNetwork(ItemPipeNet net) {
        this.net = net;
    }

    private void copyTransferred() {
        simulatedTransfers = pipe.getTransferredItems();
        simulatedTransfersGlobalRoundRobin.clear();
        simulatedTransfersGlobalRoundRobin.putAll(pipe.getTransferred());
    }

    @Override
    public long insert(AEItemKey key, long amount, boolean simulate) {
        return handleInsert(key, amount, simulate, false);
    }

    @Override
    public long insertBundle(AEItemKey key, long amount, boolean simulate) {
        return handleInsert(key, amount, simulate, true);
    }

    @Override
    public long stockFrom(IKeyHandler<AEItemKey> source, long maxAmount, ToIntFunction<AEItemKey> keepAmount) {
        if (maxAmount <= 0 || (!source.enumerateByKey() && source.isEmpty()) || !pipe.isWorkingEnabled()) return 0;
        pipe.checkNetwork();
        if (net == null || pipe.isInValid() || pipe.isBlocked(facing) || net.isTransferringItem()) {
            return 0;
        }
        net.setTransferringItem(true);
        try {
            CoverBehavior pipeCover = pipe.getCoverContainer().getCoverAtSide(facing);
            CoverBehavior tileCover = getCoverOnNeighbour(facing);
            // abort if there are two conveyors
            if (pipeCover instanceof ConveyorCover && tileCover instanceof ConveyorCover) return 0;

            var routes = net.getNetData(pipe.getPipeLongPos(), pipe.getPipePos(), facing, ItemRoutePathSet.FULL);
            if (routes.length == 0) return 0;
            long remaining = maxAmount;
            var level = net.getLevel();
            for (var routePath : routes) {
                if (remaining <= 0) break;
                if (shouldSkipRoute(routePath)) continue;
                long routeAllowed = checkTransferable(routePath.getProperties().getTransferRate(), remaining, false);
                if (routeAllowed <= 0) continue;

                IKeyHandler<AEItemKey> neighbourHandler = routePath.getHandler(level);
                if (neighbourHandler == null) continue;

                CoverBehavior destPipeCover = routePath.getTargetPipe().getCoverContainer().getCoverAtSide(routePath.getTargetFacing());
                IKeyHandler<AEItemKey> coverCheck = null;
                if (destPipeCover != null) {
                    var wrapped = destPipeCover.getItemHandlerCap(testHandler);
                    if (wrapped == null) continue;
                    if (wrapped != testHandler) coverCheck = wrapped;
                }
                ToIntFunction<AEItemKey> routeKeep;
                if (coverCheck == null && !routePath.hasFilters()) {
                    routeKeep = keepAmount;
                } else {
                    var finalCover = coverCheck;
                    routeKeep = key -> getRouteKeepAmount(key, finalCover, routePath, keepAmount);
                }
                long moved = neighbourHandler.stockFrom(source, routeAllowed, routeKeep);
                if (moved > 0) {
                    transfer(false, Keys.saturatedInt(moved));
                    remaining -= moved;
                }
            }
            return maxAmount - remaining;
        } finally {
            net.setTransferringItem(false);
        }
    }

    private int getRouteKeepAmount(AEItemKey key, @Nullable IKeyHandler<AEItemKey> destPipeCoverHandler, ItemRoutePath routePath, ToIntFunction<AEItemKey> keepAmount) {
        int want = keepAmount.applyAsInt(key);
        if (want <= 0 || !routePath.matchesFilters(key)) return 0;
        if (destPipeCoverHandler != null) {
            testHandler.set(0, key, 1);
            boolean allowed = destPipeCoverHandler.extract(0, key, 1, true) > 0;
            testHandler.set(0, null, 0);
            if (!allowed) return 0;
        }
        return want;
    }

    private long handleInsert(AEItemKey key, long amount, boolean simulate, boolean atomic) {
        if (amount <= 0) return 0;
        // a paused pipe accepts nothing, no matter whether a machine or the net itself inserts
        if (!pipe.isWorkingEnabled()) return 0;
        pipe.checkNetwork();
        if (net == null || pipe.isInValid() || pipe.isBlocked(facing) || net.isTransferringItem()) {
            return 0;
        }
        net.setTransferringItem(true);
        try {
            if (simulate) copyTransferred();
            else if (atomic) simulatedTransfers = pipe.getTransferredItems();
            CoverBehavior pipeCover = pipe.getCoverContainer().getCoverAtSide(facing);
            CoverBehavior tileCover = getCoverOnNeighbour(facing);
            boolean pipeConveyor = pipeCover instanceof ConveyorCover;
            boolean tileConveyor = tileCover instanceof ConveyorCover;
            // abort if there are two conveyors
            if (pipeConveyor && tileConveyor) return 0;
            if (tileCover != null && !checkImportCover(tileCover, false, key)) return 0;
            if (!pipeConveyor && !tileConveyor) return insertOrdered(net.getNetData(pipe.getPipeLongPos(), pipe.getPipePos(), facing, ItemRoutePathSet.FULL), key, amount, simulate, atomic);
            ConveyorCover conveyor = (ConveyorCover) (pipeConveyor ? pipeCover : tileCover);
            if (conveyor.getIo() == (pipeConveyor ? IO.IN : IO.OUT)) {
                var mode = conveyor.getDistributionMode();
                if (mode == DistributionMode.ROUND_ROBIN_GLOBAL) {
                    return insertRoundRobin(net.getNetData(pipe.getPipeLongPos(), pipe.getPipePos(), facing, ItemRoutePathSet.FULL), key, amount, simulate, atomic);
                }
                if (mode == DistributionMode.ROUND_ROBIN_PRIO) {
                    return insertRoundRobinNoRestrictive(key, amount, simulate, atomic);
                }
            }
            return insertOrdered(net.getNetData(pipe.getPipeLongPos(), pipe.getPipePos(), facing, ItemRoutePathSet.FULL), key, amount, simulate, atomic);
        } finally {
            net.setTransferringItem(false);
        }
    }

    private boolean shouldSkipRoute(ItemRoutePath inv) {
        return pipe.autoTransfer && inv.getTargetPipe() == pipe && inv.getTargetFacing() != pipe.blockedSide;
    }

    public static boolean checkImportCover(CoverBehavior cover, boolean onPipe, AEItemKey key) {
        if (cover == null) return true;
        if (cover instanceof ItemFilterCover filter) {
            return (filter.getFilterMode() != FilterMode.FILTER_BOTH && (filter.getFilterMode() != FilterMode.FILTER_INSERT || !onPipe) && (filter.getFilterMode() != FilterMode.FILTER_EXTRACT || onPipe)) || filter.getItemFilter().test(Keys.displayStack(key));
        }
        return true;
    }

    public long insertFirst(AEItemKey key, long amount, boolean simulate) {
        return insertOrdered(net.getNetData(pipe.getPipeLongPos(), pipe.getPipePos(), facing, ItemRoutePathSet.FULL), key, amount, simulate, false);
    }

    public long insertRoundRobin(AEItemKey key, long amount, boolean simulate, boolean global) {
        if (global) {
            return insertRoundRobin(net.getNetData(pipe.getPipeLongPos(), pipe.getPipePos(), facing, ItemRoutePathSet.FULL), key, amount, simulate, false);
        }
        return insertRoundRobinNoRestrictive(key, amount, simulate, false);
    }

    private long insertOrdered(ItemRoutePath[] routes, AEItemKey key, long amount, boolean simulate, boolean atomic) {
        if (routes.length == 0) return 0;
        if (atomic) return insertOrderedAtomic(routes, null, routes.length, key, amount, simulate, false);
        long left = amount;
        for (var inv : routes) {
            if (shouldSkipRoute(inv)) continue;
            left -= insert(inv, key, left, simulate);
            if (left <= 0) return amount;
        }
        return amount - left;
    }

    private long insertOrderedAtomic(ItemRoutePath[] routes, @Nullable int[] scores, int len, AEItemKey key, long amount, boolean simulate, boolean trackFairness) {
        for (int i = 0; i < len; i++) {
            var inv = routes[i];
            if (shouldSkipRoute(inv)) continue;
            // 探测失败会累计 simulatedTransfers，按路线回滚避免扣减后续候选路径吞吐
            int savedSim = simulatedTransfers;
            if (insert(inv, key, amount, true) != amount) {
                simulatedTransfers = savedSim;
                continue;
            }
            if (simulate) {
                if (trackFairness) transferTo(inv, true, Keys.saturatedInt(amount));
                return amount;
            }
            simulatedTransfers = savedSim;
            long ins = insert(inv, key, amount, false);
            if (trackFairness && ins > 0) {
                if (scores != null && scores[i] > 0) decrementBy(scores[i]);
                transferTo(inv, false, Keys.saturatedInt(ins));
            }
            return ins;
        }
        return 0;
    }

    private long insertRoundRobinNoRestrictive(AEItemKey key, long amount, boolean simulate, boolean atomic) {
        long pipeLongPos = pipe.getPipeLongPos();
        var pipePos = pipe.getPipePos();
        var nonRestricted = net.getNetData(pipeLongPos, pipePos, facing, ItemRoutePathSet.NONRESTRICTED);
        long inserted = nonRestricted.length == 0 ? 0 : insertRoundRobin(nonRestricted, key, amount, simulate, atomic);
        long remaining = amount - inserted;
        if (remaining > 0 && (!atomic || inserted == 0)) {
            var restricted = net.getNetData(pipeLongPos, pipePos, facing, ItemRoutePathSet.RESTRICTED);
            if (restricted.length > 0) {
                inserted += insertRoundRobin(restricted, key, remaining, simulate, atomic);
            }
        }
        return inserted;
    }

    private long insertRoundRobin(ItemRoutePath[] routes, AEItemKey key, long amount, boolean simulate, boolean atomic) {
        int len = routes.length;
        if (len == 0) return 0;
        if (atomic) {
            if (len == 1) return insertOrderedAtomic(routes, null, 1, key, amount, simulate, false);
            return insertRoundRobinAtomic(routes, len, key, amount, simulate);
        }
        if (len == 1) return shouldSkipRoute(routes[0]) ? 0 : insert(routes[0], key, amount, simulate);
        return insertToHandlersEnhanced(routes, key, amount, simulate);
    }

    private long insertRoundRobinAtomic(ItemRoutePath[] routes, int len, AEItemKey key, long amount, boolean simulate) {
        if (sortRoutes.length < len) {
            sortRoutes = new ItemRoutePath[len];
            sortScores = new int[len];
        }
        var buf = sortRoutes;
        var scores = sortScores;
        // 稳定插入排序按已传输总量升序排列，平票时保留原管道路由优先级顺序
        for (int i = 0; i < len; i++) {
            var route = routes[i];
            int score = didTransferTo(route, simulate);
            int j = i;
            while (j > 0 && scores[j - 1] > score) {
                buf[j] = buf[j - 1];
                scores[j] = scores[j - 1];
                j--;
            }
            buf[j] = route;
            scores[j] = score;
        }
        try {
            return insertOrderedAtomic(buf, scores, len, key, amount, simulate, true);
        } finally {
            Arrays.fill(buf, 0, len, null);
        }
    }

    private long insertToHandlersEnhanced(ItemRoutePath[] array, AEItemKey key, long total, boolean simulate) {
        var transferred = new ObjectArrayList<EnhancedRoundRobinData>(array.length);
        var steps = new IntArrayList(array.length);
        int min = Integer.MAX_VALUE;
        int count = Keys.saturatedInt(total);
        // find inventories that are not full and get the amount that was inserted in total
        for (var inv : array) {
            if (shouldSkipRoute(inv)) continue;
            int ins = (int) insert(inv, key, count, true, true);
            if (ins <= 0) continue;
            int didTransfer = didTransferTo(inv, simulate);
            EnhancedRoundRobinData data = new EnhancedRoundRobinData(inv, ins, didTransfer);
            transferred.add(data);
            min = Math.min(min, didTransfer);
            if (!steps.contains(didTransfer)) {
                steps.add(didTransfer);
            }
        }
        if (transferred.isEmpty() || steps.isEmpty()) return 0;
        if (!simulate && min > 0 && min < Integer.MAX_VALUE) {
            decrementBy(min);
        }
        if (transferred.size() == 1) {
            var only = transferred.getFirst();
            int ins = (int) insert(only.routePath, key, Math.min(count, only.maxInsertable), simulate);
            if (ins > 0) transferTo(only.routePath, simulate, ins);
            return ins;
        }
        transferred.sort(Comparator.comparingInt(data -> data.transferred));
        steps.sort(Integer::compare);
        if (transferred.getFirst().transferred != steps.getInt(0)) {
            return 0;
        }
        int amount = count;
        int c = amount / transferred.size();
        int m = amount % transferred.size();
        var transferredCopy = new ObjectArrayList<>(transferred);
        int nextStep = steps.removeInt(0);
        // equally distribute items over all inventories
        // it takes into account how much was inserted in total
        // f.e. if inv1 has 2 inserted and inv2 has 6 inserted, it will first try to insert 4 into inv1 so that both
        // have 6 and then it will distribute the rest equally
        outer:
        while (amount > 0 && !transferredCopy.isEmpty()) {
            Iterator<EnhancedRoundRobinData> iterator = transferredCopy.listIterator(0);
            while (iterator.hasNext()) {
                EnhancedRoundRobinData data = iterator.next();
                if (nextStep >= 0 && data.transferred >= nextStep) break;
                int toInsert;
                if (nextStep <= 0) {
                    if (amount <= m) {
                        // break outer;
                        toInsert = 1;
                    } else {
                        toInsert = Math.min(c, amount);
                    }
                } else {
                    toInsert = Math.min(amount, nextStep - data.transferred);
                }
                if (data.toTransfer + toInsert >= data.maxInsertable) {
                    data.toTransfer = data.maxInsertable;
                    iterator.remove();
                } else {
                    data.toTransfer += toInsert;
                }
                data.transferred += toInsert;
                if ((amount -= toInsert) == 0) {
                    break outer;
                }
            }
            for (EnhancedRoundRobinData data : transferredCopy) {
                if (data.transferred < nextStep) continue outer;
            }
            if (steps.isEmpty()) {
                if (nextStep >= 0) {
                    c = amount / transferredCopy.size();
                    m = amount % transferredCopy.size();
                    nextStep = -1;
                }
            } else {
                nextStep = steps.removeInt(0);
            }
        }
        long inserted = 0;
        // finally actually insert the item
        for (EnhancedRoundRobinData data : transferred) {
            if (data.toTransfer <= 0) continue;
            int ins = (int) insert(data.routePath, key, data.toTransfer, simulate);
            inserted += ins;
            if (ins > 0) transferTo(data.routePath, simulate, ins);
        }
        return inserted;
    }

    public long insert(ItemRoutePath handler, AEItemKey key, long amount, boolean simulate) {
        return insert(handler, key, amount, simulate, false);
    }

    public long insert(ItemRoutePath routePath, AEItemKey key, long amount, boolean simulate, boolean ignoreLimit) {
        if (amount <= 0) return 0;
        long allowed = ignoreLimit ? amount : checkTransferable(routePath.getProperties().getTransferRate(), amount, simulate);
        if (allowed == 0 || !routePath.matchesFilters(key)) {
            return 0;
        }
        CoverBehavior pipeCover = routePath.getTargetPipe().getCoverContainer().getCoverAtSide(routePath.getTargetFacing());
        CoverBehavior tileCover = getCoverOnNeighbour(routePath.getTargetFacing());
        if (pipeCover != null) {
            testHandler.set(0, key, amount);
            var itemHandler = pipeCover.getItemHandlerCap(testHandler);
            if (itemHandler == null || (itemHandler != testHandler && (allowed = itemHandler.extract(0, key, allowed, true)) <= 0)) {
                testHandler.set(0, null, 0);
                return 0;
            }
            testHandler.set(0, null, 0);
        }
        IKeyHandler<AEItemKey> neighbourHandler = routePath.getHandler(net.getLevel());
        if (neighbourHandler == null) return 0;
        if (pipeCover instanceof RobotArmCover robotArm && robotArm.getIo() == IO.OUT) {
            return insertOverRobotArm(neighbourHandler, robotArm, key, amount, simulate, allowed, ignoreLimit);
        }
        if (tileCover instanceof RobotArmCover robotArm && robotArm.getIo() == IO.IN) {
            return insertOverRobotArm(neighbourHandler, robotArm, key, amount, simulate, allowed, ignoreLimit);
        }
        return insert(neighbourHandler, key, amount, simulate, allowed, ignoreLimit);
    }

    private long insert(IKeyHandler<AEItemKey> handler, AEItemKey key, long amount, boolean simulate, long allowed, boolean ignoreLimit) {
        long ins = handler.insert(key, Math.min(allowed, amount), simulate);
        if (!ignoreLimit) transfer(simulate, Keys.saturatedInt(ins));
        return ins;
    }

    @Nullable
    public CoverBehavior getCoverOnNeighbour(Direction handlerFacing) {
        ICoverable coverable = GTCapabilityHelper.getCoverable(pipe.getNeighborBlockEntity(handlerFacing), handlerFacing.getOpposite());
        if (coverable == null) return null;
        return coverable.getCoverAtSide(handlerFacing.getOpposite());
    }

    public long insertOverRobotArm(IKeyHandler<AEItemKey> handler, RobotArmCover arm, AEItemKey key, long amount, boolean simulate, long allowed, boolean ignoreLimit) {
        int rate = arm.getFilterHandler().getFilter().testItemCount(Keys.displayStack(key));
        long count;
        switch (arm.getTransferMode()) {
            case TRANSFER_ANY:
                return insert(handler, key, amount, simulate, allowed, ignoreLimit);
            case KEEP_EXACT:
                if (arm.getFilterHandler().getFilter().supportsAmounts()) {
                    count = rate - countStack(handler, key, arm);
                } else {
                    count = rate;
                }
                if (count <= 0) return 0;
                count = Math.min(allowed, Math.min(amount, count));
                return insert(handler, key, amount, simulate, count, ignoreLimit);
            case TRANSFER_EXACT:
                long max = allowed + arm.getBuffer();
                count = Math.min(max, Math.min(rate, amount));
                if (count < rate) {
                    arm.buffer(Keys.saturatedInt(allowed));
                    return 0;
                } else {
                    arm.clearBuffer();
                }
                if (insert(handler, key, amount, true, count, ignoreLimit) != count) {
                    return 0;
                }
                return insert(handler, key, amount, simulate, count, ignoreLimit);
        }
        return 0;
    }

    public static long countStack(IKeyHandler<AEItemKey> handler, AEItemKey key, RobotArmCover arm) {
        if (arm == null) return 0;
        long count = 0;
        ItemFilter filter = arm.getFilterHandler().getFilter();
        boolean ignoreNBT = filter instanceof SimpleItemFilter simple && simple.isIgnoreNbt();
        int size = handler.size();
        for (int i = 0; i < size; i++) {
            long stored = handler.amountAt(i);
            if (stored <= 0) continue;
            AEItemKey slot = handler.keyAt(i);
            if (ignoreNBT && slot.getItem() != key.getItem()) continue;
            else if (slot != key) continue;
            if (filter.test(Keys.displayStack(slot))) {
                count += stored;
            }
        }
        return count;
    }

    private int checkTransferable(float rate, long amount, boolean simulate) {
        int max = (int) ((rate * 64) + 0.5);
        if (simulate) return (int) Math.max(0, Math.min(max - simulatedTransfers, amount));
        else return (int) Math.max(0, Math.min(max - pipe.getTransferredItems(), amount));
    }

    private void transfer(boolean simulate, int amount) {
        if (simulate) simulatedTransfers += amount;
        else pipe.addTransferredItems(amount);
    }

    @Override
    public AEKeyType keyType() {
        return AEKeyTypes.ITEMS;
    }

    @Override
    public int size() {
        return 1;
    }

    @Override
    public @Nullable AEItemKey keyAt(int slot) {
        return null;
    }

    @Override
    public long amountAt(int slot) {
        return 0;
    }

    @Override
    public long slotLimit(int slot) {
        return 64;
    }

    @Override
    public long insert(int slot, AEItemKey key, long amount, boolean simulate) {
        return insert(key, amount, simulate);
    }

    @Override
    public long extract(int slot, AEItemKey key, long amount, boolean simulate) {
        return 0;
    }

    @Override
    public long extract(AEItemKey key, long amount, boolean simulate) {
        return 0;
    }

    @Override
    public long spaceFor(int slot, AEItemKey key) {
        return 64;
    }

    @Override
    public long count(AEItemKey key) {
        return 0;
    }

    @Override
    public boolean isEmpty() {
        return true;
    }

    @Override
    public int operationTime() {
        var time = 0;
        var data = net.getNetData(pipe.getPipeLongPos(), pipe.getPipePos(), null);
        for (var inv : data.array) {
            var neighbourHandler = inv.getHandler(net.getLevel());
            if (neighbourHandler == null) {
                time++;
            } else {
                time += neighbourHandler.operationTime();
            }
        }
        return time;
    }

    @Override
    public boolean isDirectKey() {
        return true;
    }

    private void transferTo(ItemRoutePath handler, boolean simulate, int amount) {
        if (simulate) {
            simulatedTransfersGlobalRoundRobin.addTo(handler.toFacingPos(), amount);
        } else {
            pipe.getTransferred().addTo(handler.toFacingPos(), amount);
        }
    }

    private int didTransferTo(ItemRoutePath handler, boolean simulate) {
        if (simulate) {
            return simulatedTransfersGlobalRoundRobin.getOrDefault(handler.toFacingPos(), 0);
        } else {
            return pipe.getTransferred().getOrDefault(handler.toFacingPos(), 0);
        }
    }

    private void decrementBy(int amount) {
        for (ObjectIterator<Object2IntMap.Entry<FacingPos>> it = pipe.getTransferred().object2IntEntrySet().fastIterator(); it.hasNext();) {
            var entry = it.next();
            int next = entry.getIntValue() - amount;
            if (next <= 0) it.remove();
            else entry.setValue(next);
        }
    }

    private static class EnhancedRoundRobinData {

        private final ItemRoutePath routePath;
        private final int maxInsertable;
        private int transferred;
        private int toTransfer = 0;

        private EnhancedRoundRobinData(ItemRoutePath routePath, int maxInsertable, int transferred) {
            this.maxInsertable = maxInsertable;
            this.transferred = transferred;
            this.routePath = routePath;
        }
    }
}
