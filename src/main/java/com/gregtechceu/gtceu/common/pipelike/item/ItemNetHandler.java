package com.gregtechceu.gtceu.common.pipelike.item;

import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.ICoverable;
import com.gregtechceu.gtceu.api.cover.CoverBehavior;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.transfer.forge.ForgeItemView;
import com.gregtechceu.gtceu.api.transfer.key.IKeyHandler;
import com.gregtechceu.gtceu.api.transfer.key.KeyInventory;
import com.gregtechceu.gtceu.api.transfer.key.KeyTransfer;
import com.gregtechceu.gtceu.api.transfer.key.Keys;
import com.gregtechceu.gtceu.common.blockentity.ItemPipeBlockEntity;
import com.gregtechceu.gtceu.common.cover.ConveyorCover;
import com.gregtechceu.gtceu.common.cover.ItemFilterCover;
import com.gregtechceu.gtceu.common.cover.RobotArmCover;
import com.gregtechceu.gtceu.common.cover.data.DistributionMode;
import com.gregtechceu.gtceu.common.cover.data.TransferMode;
import com.gregtechceu.gtceu.utils.FacingPos;

import net.minecraft.core.Direction;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraftforge.items.wrapper.InvWrapper;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKeySet;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AEKeyTypes;
import com.gto.fastcollection.fastutil.O2IOpenCacheHashMap;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

public final class ItemNetHandler implements IKeyHandler<AEItemKey>, KeyTransfer.Remainder<AEItemKey> {

    @Getter
    private ItemPipeNet net;
    private final ItemPipeBlockEntity pipe;
    @Getter
    private final Direction facing;
    private int simulatedTransfers;
    private long simulatedIdlePeriods;
    private KeyTransfer.Reservations simulatedInserts;
    private KeyTransfer.Reservations activeReservations;
    private KeyTransfer.Reservations providedReservations;
    private final KeyInventory<AEItemKey> testHandler = KeyInventory.items(1, Long.MAX_VALUE, false);
    private IKeyHandler<AEItemKey> stockSource;
    private int sourceSlot = -1;
    private KeyTransfer.Remainder<AEItemKey> remainder = this;
    private boolean transferFailed;
    private Object transferOrigin;
    private AEKeySet<AEItemKey> stockKeys;
    private StockLimit<AEItemKey> stockLimit;
    private ItemRoutePath[] sortRoutes;
    private long[] sortScores;
    private long[] quotaOrder;
    private int[] capacities;
    private int[] allocations;
    private Object[] probedStores;
    private O2IOpenCacheHashMap<FacingPos> outletIndices;

    public ItemNetHandler(ItemPipeNet net, ItemPipeBlockEntity pipe, Direction facing) {
        this.net = net;
        this.pipe = pipe;
        this.facing = facing;
    }

    public void updateNetwork(ItemPipeNet net) {
        this.net = net;
    }

    @Override
    public long insert(AEItemKey key, long amount, boolean simulate) {
        return handleInsert(key, amount, simulate, false, null, null, null);
    }

    @Override
    public long insertRouted(AEItemKey key, long amount, boolean simulate, boolean atomic, @Nullable Object origin, @Nullable KeyTransfer.Reservations reservations) {
        return handleInsert(key, amount, simulate, atomic, null, origin, reservations);
    }

    @Override
    public boolean routesTransfers() {
        return true;
    }

    @Override
    public long transferFrom(IKeyHandler<AEItemKey> source, int slot, AEItemKey key, long amount, boolean atomic, @Nullable Object origin, @Nullable KeyTransfer.Remainder<AEItemKey> remainder) {
        // 保留原始可提取量参与轮询，避免按模拟总量重新均分后拆散整批。
        return handleInsert(key, amount, false, atomic, null, origin == null ? KeyTransfer.storageIdentity(source) : origin, null, source, slot, remainder);
    }

    @Override
    public void recover(AEItemKey key, long amount) {
        // 目标在模拟后拒收，且来源只出不进。只在实际扣料后释放未能退回的部分。
        transferFailed = true;
        var pos = pipe.getPipePos();
        Containers.dropItemStack(pipe.getLevel(), pos.getX(), pos.getY(), pos.getZ(), key.toStack((int) amount));
    }

    @Override
    public boolean failed() {
        return transferFailed;
    }

    @Override
    public long stockFrom(IKeyHandler<AEItemKey> source, long maxAmount, StockLimit<AEItemKey> limit) {
        if (maxAmount <= 0 || !pipe.isWorkingEnabled() || (!source.enumerateByKey() && source.isEmpty())) return 0;
        pipe.checkNetwork();
        if (net == null || pipe.isInValid() || (facing != null && pipe.isBlocked(facing)) || net.isTransferringItem()) return 0;

        var network = net;
        network.setTransferringItem(true);
        try {
            var pipeCover = facing == null ? null : pipe.getCoverContainer().getCoverAtSide(facing);
            var tileCover = getCoverOnNeighbour(facing);
            if (pipeCover instanceof ConveyorCover && tileCover instanceof ConveyorCover) return 0;
            var mode = distributionMode(pipeCover, tileCover);
            stockSource = source;
            transferOrigin = KeyTransfer.storageIdentity(source);
            stockLimit = limit;
            var pos = pipe.getPipePos();
            long id = pipe.getPipeLongPos();
            if (mode != DistributionMode.ROUND_ROBIN_PRIO) {
                return stockRoutes(network.getNetData(id, pos, facing, ItemRoutePathSet.FULL), tileCover, mode, maxAmount);
            }
            // 所有物品先尝试普通路线，剩下的额度才允许交给加固管道。
            long moved = stockRoutes(network.getNetData(id, pos, facing, ItemRoutePathSet.NONRESTRICTED), tileCover, mode, maxAmount);
            if (moved < maxAmount) {
                moved += stockRoutes(network.getNetData(id, pos, facing, ItemRoutePathSet.RESTRICTED), tileCover, mode, maxAmount - moved);
            }
            return moved;
        } finally {
            stockSource = null;
            transferFailed = false;
            transferOrigin = null;
            if (stockKeys != null) stockKeys.clear();
            stockLimit = null;
            network.setTransferringItem(false);
        }
    }

    private long stockRoutes(ItemRoutePath[] routes, @Nullable CoverBehavior tileCover, DistributionMode mode, long amount) {
        if (routes.length == 0) return 0;
        long left = amount;
        if (stockSource.enumerateByKey()) {
            for (var entry : stockSource.getAvailableStacks()) {
                if (entry.getLongValue() <= 0 || !(entry.getKey() instanceof AEItemKey key)) continue;
                left -= stockKey(routes, tileCover, mode, key, left);
                if (left == 0) break;
            }
        } else {
            // stockKey 按键从所有可提取槽合计。每组只处理一次，同键跨槽不能重复触发出口整批。
            if (stockKeys == null) stockKeys = new AEKeySet<>(4);
            var seen = stockKeys;
            seen.clear();
            int size = stockSource.size();
            for (int i = 0; i < size && left > 0; i++) {
                if (stockSource.amountAt(i) <= 0) continue;
                var key = stockSource.keyAt(i);
                if (seen.add(key)) left -= stockKey(routes, tileCover, mode, key, left);
            }
        }
        return amount - left;
    }

    private long stockKey(ItemRoutePath[] routes, @Nullable CoverBehavior tileCover, DistributionMode mode, AEItemKey key, long amount) {
        if (!checkImportCover(tileCover, false, key)) return 0;
        // 按键合并多个来源槽，用实际可提取量轮询。探测只检查目标，落到具体出口后才从来源扣料。
        long available = stockSource.extract(key, amount, true);
        if (available <= 0) return 0;
        return mode == DistributionMode.INSERT_FIRST ? insertOrdered(routes, key, available, false, false) :
                insertRoundRobin(routes, key, available, false, false);
    }

    private static DistributionMode distributionMode(@Nullable CoverBehavior pipeCover, @Nullable CoverBehavior tileCover) {
        if (pipeCover instanceof ConveyorCover conveyor && conveyor.getIo() == IO.IN) return conveyor.getDistributionMode();
        if (tileCover instanceof ConveyorCover conveyor && conveyor.getIo() == IO.OUT) return conveyor.getDistributionMode();
        return DistributionMode.INSERT_FIRST;
    }

    private long handleInsert(AEItemKey key, long amount, boolean simulate, boolean atomic, @Nullable DistributionMode mode, @Nullable Object origin, @Nullable KeyTransfer.Reservations reservations) {
        return handleInsert(key, amount, simulate, atomic, mode, origin, reservations, null, -1, null);
    }

    private long handleInsert(AEItemKey key, long amount, boolean simulate, boolean atomic, @Nullable DistributionMode mode, @Nullable Object origin, @Nullable KeyTransfer.Reservations reservations, @Nullable IKeyHandler<AEItemKey> source, int slot, @Nullable KeyTransfer.Remainder<AEItemKey> remainder) {
        if (amount <= 0) return 0;
        // a paused pipe accepts nothing, no matter whether a machine or the net itself inserts
        if (!pipe.isWorkingEnabled()) return 0;
        pipe.checkNetwork();
        if (net == null || pipe.isInValid() || (facing != null && pipe.isBlocked(facing)) || net.isTransferringItem()) {
            return 0;
        }
        var network = net;
        network.setTransferringItem(true);
        try {
            if (source != null && slot >= 0) {
                amount = source.extract(slot, key, amount, true);
                if (amount <= 0) return 0;
            }
            stockSource = source;
            sourceSlot = slot;
            this.remainder = remainder == null ? this : remainder;
            transferOrigin = origin;
            activeReservations = reservations;
            providedReservations = reservations;
            if (simulate) {
                simulatedTransfers = pipe.getProjectedTransferredItems();
                simulatedIdlePeriods = pipe.getProjectedIdlePeriods();
                if (!atomic && activeReservations == null) {
                    if (simulatedInserts == null) simulatedInserts = new KeyTransfer.Reservations();
                    simulatedInserts.begin(amount);
                    activeReservations = simulatedInserts;
                }
            }
            CoverBehavior pipeCover = facing == null ? null : pipe.getCoverContainer().getCoverAtSide(facing);
            CoverBehavior tileCover = getCoverOnNeighbour(facing);
            if (pipeCover instanceof ConveyorCover && tileCover instanceof ConveyorCover) return 0;
            if (!checkImportCover(tileCover, false, key)) return 0;
            if (mode == null) mode = distributionMode(pipeCover, tileCover);
            if (mode == DistributionMode.ROUND_ROBIN_PRIO) return insertRoundRobinNoRestrictive(key, amount, simulate, atomic);
            var routes = network.getNetData(pipe.getPipeLongPos(), pipe.getPipePos(), facing, ItemRoutePathSet.FULL);
            if (mode == DistributionMode.ROUND_ROBIN_GLOBAL) return insertRoundRobin(routes, key, amount, simulate, atomic);
            return insertOrdered(routes, key, amount, simulate, atomic);
        } finally {
            stockSource = null;
            sourceSlot = -1;
            this.remainder = this;
            transferFailed = false;
            transferOrigin = null;
            if (simulate && simulatedInserts != null) simulatedInserts.clear();
            activeReservations = null;
            providedReservations = null;
            network.setTransferringItem(false);
        }
    }

    private boolean shouldSkipRoute(ItemRoutePath inv) {
        return pipe.autoTransfer && inv.getTargetPipe() == pipe && inv.getTargetFacing() != pipe.blockedSide;
    }

    public static boolean checkImportCover(CoverBehavior cover, boolean onPipe, AEItemKey key) {
        return !(cover instanceof ItemFilterCover filter) || filter.test(onPipe ? IO.IN : IO.OUT, key.getReadOnlyStack());
    }

    public long insertFirst(AEItemKey key, long amount, boolean simulate) {
        return handleInsert(key, amount, simulate, false, DistributionMode.INSERT_FIRST, null, null);
    }

    public long insertRoundRobin(AEItemKey key, long amount, boolean simulate, boolean global) {
        return handleInsert(key, amount, simulate, false, global ? DistributionMode.ROUND_ROBIN_GLOBAL : DistributionMode.ROUND_ROBIN_PRIO, null, null);
    }

    private long insertOrdered(ItemRoutePath[] routes, AEItemKey key, long amount, boolean simulate, boolean atomic) {
        if (routes.length == 0) return 0;
        if (atomic) return insertOrderedAtomic(routes, null, key, amount, simulate);
        long left = amount;
        for (var inv : routes) {
            if (shouldSkipRoute(inv)) continue;
            left -= insert(inv, key, left, simulate);
            if (left <= 0) return amount;
        }
        return amount - left;
    }

    private long insertOrderedAtomic(ItemRoutePath[] routes, long @Nullable [] order, AEItemKey key, long amount, boolean simulate) {
        for (int i = 0; i < routes.length; i++) {
            var inv = routes[order == null ? i : (int) order[i]];
            if (shouldSkipRoute(inv)) continue;
            long ins = insert(inv, key, amount, simulate, false, true);
            if (ins <= 0) continue;
            if (order != null && !simulate) {
                int score = (int) (order[i] >>> 32);
                if (score > 0) decrementBy(routes, score);
                transferTo(inv, Keys.saturatedInt(ins));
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
        if (len == 1) return shouldSkipRoute(routes[0]) ? 0 : insert(routes[0], key, amount, simulate, false, atomic);
        ensureRouteCapacity(len);
        try {
            return atomic ? insertRoundRobinAtomic(routes, len, key, amount, simulate) : insertToHandlersEnhanced(routes, key, amount, simulate);
        } finally {
            outletIndices.clear();
        }
    }

    private long insertRoundRobinAtomic(ItemRoutePath[] routes, int len, AEItemKey key, long amount, boolean simulate) {
        var order = sortScores;
        // 高 32 位为已传输量，低 32 位为原路由序号。同分时保留原路由优先级。
        for (int i = 0; i < len; i++) order[i] = ((long) didTransferTo(routes[i]) << 32) | i;
        Arrays.sort(order, 0, len);
        return insertOrderedAtomic(routes, order, key, amount, simulate);
    }

    private void ensureRouteCapacity(int len) {
        if (sortRoutes == null || sortRoutes.length < len) {
            sortRoutes = new ItemRoutePath[len];
            sortScores = new long[len];
            quotaOrder = new long[len];
            capacities = new int[len];
            allocations = new int[len];
            probedStores = new Object[len];
            outletIndices = new O2IOpenCacheHashMap<>(len);
        }
    }

    private long insertToHandlersEnhanced(ItemRoutePath[] array, AEItemKey key, long total, boolean simulate) {
        if (!simulate) {
            simulatedTransfers = pipe.getProjectedTransferredItems();
            simulatedIdlePeriods = pipe.getProjectedIdlePeriods();
        }
        var routes = sortRoutes;
        var scores = sortScores;
        var caps = capacities;
        var amounts = allocations;
        int n = 0;
        try {
            int max = 0;
            int min = Integer.MAX_VALUE;
            int requested = Keys.saturatedInt(total);
            for (var inv : array) {
                if (shouldSkipRoute(inv)) continue;
                int rate = maxPerPeriod(inv);
                if (rate <= simulatedTransfers) continue;
                // 同一出口只分一份。按当前键试过过滤器后，优先保留额度更高的可用支路。
                var pos = inv.toFacingPos();
                int index = outletIndices.getInt(pos) - 1;
                if (index >= 0 && maxPerPeriod(routes[index]) >= rate) continue;
                int ins = (int) insert(inv, key, requested, true, false, false, n);
                if (ins <= 0) continue;
                if (index >= 0) {
                    routes[index] = inv;
                    caps[index] = ins;
                    probedStores[index] = probedStores[n];
                    probedStores[n] = null;
                    continue;
                }
                outletIndices.put(pos, n + 1);
                int score = didTransferTo(inv);
                routes[n] = inv;
                caps[n] = ins;
                scores[n++] = score;
                min = Math.min(min, score);
                max = Math.max(max, score);
            }
            if (n == 0) return 0;
            if (!simulate && min > 0) decrementBy(array, min);
            if (n == 1) {
                int ins = insertShare(0, key, caps[0], simulate);
                if (!simulate && ins > 0) transferTo(routes[0], ins);
                return ins;
            }
            // 每个速度档和更慢的出口共用该档额度。先约束慢路的总份额，再加入快路一起均分。
            var order = quotaOrder;
            boolean ordered = true;
            for (int i = 0; i < n; i++) {
                int limit = Math.max(maxPerPeriod(routes[i]) - simulatedTransfers, caps[i]);
                order[i] = ((long) Math.min(requested, limit) << 32) | i;
                if (i > 0 && order[i] < order[i - 1]) ordered = false;
                amounts[i] = caps[i];
            }
            if (!ordered) Arrays.sort(order, 0, n);
            long planned = 0;
            for (int j = 0; j < n; j++) {
                planned += amounts[(int) order[j]];
                int limit = (int) (order[j] >>> 32);
                if (j + 1 < n && limit == (int) (order[j + 1] >>> 32)) continue;
                if (planned > limit) {
                    limitShares(j + 1, limit, min, max);
                    planned = limit;
                }
            }
            int inserted = 0;
            for (int j = 0; j < n; j++) {
                int i = (int) order[j];
                if (amounts[i] <= 0) continue;
                int ins = insertShare(i, key, amounts[i], simulate);
                amounts[i] = ins;
                inserted += ins;
                if (!simulate && ins > 0) transferTo(routes[i], ins);
            }
            // 共享限速或整批要求可能使某一路送不满。余量先交给同组仍能接收的路线。
            int left = requested - inserted;
            if (left == 0) return inserted;
            // 均分后不够一批的出口会拒收。按本次实收后的累计量重排，否则总是第一个出口拿到整批。
            int pending = 0;
            int used = simulate ? simulatedTransfers : pipe.getTransferredItems();
            for (int i = 0; i < n; i++) {
                if (amounts[i] < caps[i] && maxPerPeriod(routes[i]) > used) scores[pending++] = ((scores[i] + amounts[i]) << 32) | i;
            }
            Arrays.sort(scores, 0, pending);
            for (int j = 0; left > 0 && j < pending; j++) {
                int i = (int) scores[j];
                int extra = Math.min(left, caps[i] - amounts[i]);
                int ins = insertShare(i, key, extra, simulate);
                if (ins <= 0) continue;
                if (!simulate) transferTo(routes[i], ins);
                inserted += ins;
                left -= ins;
            }
            return inserted;
        } finally {
            Arrays.fill(routes, 0, n, null);
            Arrays.fill(probedStores, 0, n, null);
        }
    }

    // 找到当前速度档能共同达到的最高累计传输量。原始容量留给未凑齐整批时的重试。
    private void limitShares(int n, int count, int min, int max) {
        long low = min;
        long high = (long) max + count;
        int remaining = count;
        while (low < high) {
            long mid = (low + high + 1) >>> 1;
            long needed = 0;
            for (int j = 0; j < n; j++) {
                int i = (int) quotaOrder[j];
                if (mid > sortScores[i]) needed += Math.min(mid - sortScores[i], allocations[i]);
                if (needed > count) break;
            }
            if (needed <= count) {
                low = mid;
                remaining = count - (int) needed;
            } else {
                high = mid - 1;
            }
        }
        for (int j = 0; j < n; j++) {
            int i = (int) quotaOrder[j];
            int amount = Math.clamp(low - sortScores[i], 0, allocations[i]);
            if (remaining > 0 && amount < allocations[i] && sortScores[i] + amount == low) {
                amount++;
                remaining--;
            }
            allocations[i] = amount;
        }
    }

    private int insertShare(int i, AEItemKey key, int amount, boolean simulate) {
        var route = sortRoutes[i];
        if (!simulate || probedStores[i] == null) return (int) insert(route, key, amount, simulate);
        // 额度按分配顺序消耗。同一库存的其他面和前一组路线可能已经占用了部分容量。
        int remaining = maxPerPeriod(route) - simulatedTransfers;
        if (remaining <= 0) return 0;
        int moved = Math.min(amount, remaining);
        if (!activeReservations.reserveFirst(probedStores[i], moved)) return (int) insert(route, key, amount, true);
        simulatedTransfers += moved;
        simulatedIdlePeriods = 0;
        return moved;
    }

    private static int maxPerPeriod(ItemRoutePath route) {
        return (int) (route.getProperties().getTransferRate() * 64 + 0.5);
    }

    public long insert(ItemRoutePath handler, AEItemKey key, long amount, boolean simulate) {
        return insert(handler, key, amount, simulate, false);
    }

    public long insert(ItemRoutePath routePath, AEItemKey key, long amount, boolean simulate, boolean ignoreLimit) {
        return insert(routePath, key, amount, simulate, ignoreLimit, false);
    }

    private long insert(ItemRoutePath routePath, AEItemKey key, long amount, boolean simulate, boolean ignoreLimit, boolean atomic) {
        return insert(routePath, key, amount, simulate, ignoreLimit, atomic, -1);
    }

    private long insert(ItemRoutePath routePath, AEItemKey key, long amount, boolean simulate, boolean ignoreLimit, boolean atomic, int probe) {
        if (amount <= 0) return 0;
        int maxPerPeriod = ignoreLimit ? 0 : maxPerPeriod(routePath);
        int remaining = ignoreLimit ? 0 : maxPerPeriod - (simulate ? simulatedTransfers : pipe.getTransferredItems());
        if ((!ignoreLimit && remaining <= 0) || !routePath.matchesFilters(key)) return 0;
        CoverBehavior pipeCover = routePath.getTargetPipe().getCoverContainer().getCoverAtSide(routePath.getTargetFacing());
        var arm = getOutputArm(routePath, pipeCover);
        // 仅整批可借用完整空闲周期。先保留覆盖板、补货缺口与容量限制，再按最终批量检查额度。
        boolean exact = atomic || (arm != null && arm.getTransferMode() == TransferMode.TRANSFER_EXACT);
        long allowed = ignoreLimit || exact ? amount : Math.min(amount, remaining);
        if (pipeCover != null) {
            testHandler.set(0, key, amount);
            try {
                var itemHandler = pipeCover.getItemHandlerCap(testHandler);
                if (itemHandler == null || (itemHandler != testHandler && (allowed = itemHandler.extract(0, key, allowed, true)) <= 0)) return 0;
            } finally {
                testHandler.set(0, null, 0);
            }
        }
        IKeyHandler<AEItemKey> neighbourHandler = routePath.getHandler(net.getLevel());
        if (neighbourHandler == null) return 0;
        if (stockLimit != null) {
            if (KeyTransfer.storageIdentity(neighbourHandler) == transferOrigin) return 0;
            allowed = Math.min(allowed, stockLimit.missing(neighbourHandler, key));
            if (allowed <= 0) return 0;
        }
        // 探测按本周期额度限量，但不能占用库存或消耗额度。整批可用空闲周期补足。
        int charge = probe >= 0 ? 0 : maxPerPeriod;
        long inserted = arm == null ? insert(neighbourHandler, key, amount, simulate, allowed, charge, atomic, probe >= 0 ? null : providedReservations) :
                insertOverRobotArm(neighbourHandler, arm, key, amount, simulate, allowed, charge, atomic);
        if (probe >= 0 && inserted > remaining && !ItemPipeBlockEntity.hasExactQuota(simulatedTransfers, simulatedIdlePeriods, maxPerPeriod, (int) inserted)) return 0;
        // 只复用本轮无出口规则、可按任意较小数量插入的直接库存。自定义处理器仍按实际份额模拟。
        if (probe >= 0 && inserted > 0 && arm == null && pipeCover == null && !routePath.hasFilters()) {
            if (neighbourHandler instanceof KeyInventory<?>) {
                probedStores[probe] = neighbourHandler;
            } else if (neighbourHandler instanceof ForgeItemView view && view.getHandler().getClass() == InvWrapper.class) {
                var store = ((InvWrapper) view.getHandler()).getInv();
                var type = store.getClass();
                if (type == BarrelBlockEntity.class || type == ChestBlockEntity.class || type == SimpleContainer.class) probedStores[probe] = store;
            }
        }
        return inserted;
    }

    @Nullable
    private static RobotArmCover getOutputArm(ItemRoutePath route, @Nullable CoverBehavior pipeCover) {
        if (pipeCover instanceof RobotArmCover arm && arm.getIo() == IO.OUT) return arm;
        var tileCover = getCoverOnNeighbour(route.getTargetPipe(), route.getTargetFacing());
        return tileCover instanceof RobotArmCover arm && arm.getIo() == IO.IN ? arm : null;
    }

    private long insert(IKeyHandler<AEItemKey> handler, AEItemKey key, long amount, boolean simulate, long allowed, int maxPerPeriod, boolean atomic) {
        return insert(handler, key, amount, simulate, allowed, maxPerPeriod, atomic, maxPerPeriod > 0 ? providedReservations : null);
    }

    private long insert(IKeyHandler<AEItemKey> handler, AEItemKey key, long amount, boolean simulate, long allowed, int maxPerPeriod, boolean atomic, @Nullable KeyTransfer.Reservations reservations) {
        if (atomic) {
            if (allowed < amount || amount > Integer.MAX_VALUE) return 0;
            if (maxPerPeriod > 0 && !(simulate ? ItemPipeBlockEntity.hasExactQuota(simulatedTransfers, simulatedIdlePeriods, maxPerPeriod, (int) amount) :
                    pipe.canTransferExact(maxPerPeriod, (int) amount)))
                return 0;
        }
        long n = Math.min(allowed, amount);
        long ins;
        if (!simulate && stockSource != null) {
            ins = handler.transferFrom(stockSource, sourceSlot, key, n, atomic, transferOrigin, remainder);
        } else if (atomic || transferOrigin != null || providedReservations != null || (simulate && maxPerPeriod > 0)) {
            // 轮询探测只查容量，实际模拟分配才在各子仓预留。出口机械臂也可能把普通分配转换成整批。
            reservations = reservations != null ? reservations : simulate && maxPerPeriod > 0 ? simulatedInserts : null;
            ins = handler.insertRouted(key, n, simulate, atomic, transferOrigin, reservations);
        } else {
            ins = handler.insert(key, n, simulate);
        }
        if (ins > 0 && maxPerPeriod > 0) {
            int moved = (int) ins;
            if (simulate) {
                simulatedTransfers = atomic ? ItemPipeBlockEntity.settleExactTransferred(simulatedTransfers, moved, maxPerPeriod) : simulatedTransfers + moved;
                simulatedIdlePeriods = 0;
            } else if (atomic) {
                pipe.addTransferredItemsExact(moved, maxPerPeriod);
            } else {
                pipe.addTransferredItems(moved);
            }
        }
        return ins;
    }

    @Nullable
    public CoverBehavior getCoverOnNeighbour(Direction handlerFacing) {
        return handlerFacing == null ? null : getCoverOnNeighbour(pipe, handlerFacing);
    }

    @Nullable
    private static CoverBehavior getCoverOnNeighbour(ItemPipeBlockEntity target, Direction handlerFacing) {
        ICoverable coverable = GTCapabilityHelper.getCoverable(target.getNeighborBlockEntity(handlerFacing), handlerFacing.getOpposite());
        if (coverable == null) return null;
        return coverable.getCoverAtSide(handlerFacing.getOpposite());
    }

    public long insertOverRobotArm(IKeyHandler<AEItemKey> handler, RobotArmCover arm, AEItemKey key, long amount, boolean simulate, long allowed, boolean ignoreLimit) {
        return insertOverRobotArm(handler, arm, key, amount, simulate, allowed, ignoreLimit ? 0 : Keys.saturatedInt(allowed), false);
    }

    private long insertOverRobotArm(IKeyHandler<AEItemKey> handler, RobotArmCover arm, AEItemKey key, long amount, boolean simulate, long allowed, int maxPerPeriod, boolean atomic) {
        switch (arm.getTransferMode()) {
            case TRANSFER_ANY:
                return insert(handler, key, amount, simulate, allowed, maxPerPeriod, atomic);
            case KEEP_EXACT:
                long missing = arm.missing(handler, key);
                if (simulate && maxPerPeriod > 0 && activeReservations != null) missing -= activeReservations.reserved(KeyTransfer.storageIdentity(handler));
                if (missing <= 0) return 0;
                return insert(handler, key, amount, simulate, Math.min(allowed, missing), maxPerPeriod, atomic);
            case TRANSFER_EXACT:
                int rate = arm.getFilteredItemAmount(key);
                if (rate <= 0 || amount < rate || allowed < rate || (atomic && rate != amount)) return 0;
                return insert(handler, key, rate, simulate, allowed, maxPerPeriod, true);
        }
        return 0;
    }

    public static long countStack(IKeyHandler<AEItemKey> handler, AEItemKey key, RobotArmCover arm) {
        return arm == null ? 0 : arm.countStored(handler, key);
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

    private void transferTo(ItemRoutePath handler, int amount) {
        pipe.getTransferred().addTo(handler.toFacingPos(), amount);
    }

    private int didTransferTo(ItemRoutePath handler) {
        return pipe.getTransferred().getOrDefault(handler.toFacingPos(), 0);
    }

    // 仅归一化当前轮询组，不能清除另一组的历史，否则溢出流量会反复选中同一出口。
    private void decrementBy(ItemRoutePath[] routes, int amount) {
        var counts = pipe.getTransferred();
        for (var route : routes) {
            var pos = route.toFacingPos();
            if (outletIndices.put(pos, -1) == -1) continue;
            int current = counts.getInt(pos);
            if (current > amount) counts.put(pos, current - amount);
            else if (current > 0) counts.removeInt(pos);
        }
    }
}
