package com.gregtechceu.gtceu.common.pipelike.fluid;

import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.ICoverable;
import com.gregtechceu.gtceu.api.cover.CoverBehavior;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.transfer.key.IKeyHandler;
import com.gregtechceu.gtceu.api.transfer.key.KeyTransfer;
import com.gregtechceu.gtceu.api.transfer.key.Keys;
import com.gregtechceu.gtceu.common.blockentity.FluidPipeBlockEntity;
import com.gregtechceu.gtceu.common.cover.FluidFilterCover;
import com.gregtechceu.gtceu.common.cover.FluidRegulatorCover;
import com.gregtechceu.gtceu.common.cover.PumpCover;

import net.minecraft.core.Direction;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AEKeyTypes;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

public final class FluidNetHandler implements IKeyHandler<AEFluidKey> {

    @Getter
    private FluidPipeNet net;
    private final FluidPipeBlockEntity pipe;
    @Getter
    private final Direction facing;
    private int simulatedTransfers = 0;
    private KeyTransfer.Reservations simulatedInserts;

    public FluidNetHandler(FluidPipeNet net, FluidPipeBlockEntity pipe, Direction facing) {
        this.net = net;
        this.pipe = pipe;
        this.facing = facing;
    }

    public void updateNetwork(FluidPipeNet net) {
        this.net = net;
    }

    private void copyTransferred() {
        simulatedTransfers = pipe.getTransferredFluids();
    }

    public static boolean checkImportCover(CoverBehavior cover, boolean onPipe, AEFluidKey key) {
        return !(cover instanceof FluidFilterCover filter) || filter.test(onPipe ? IO.IN : IO.OUT, key.getReadOnlyStack());
    }

    public long fillFirst(AEFluidKey key, long amount, boolean simulate) {
        return fillFirst(key, amount, simulate, false, null, null);
    }

    private long fillFirst(AEFluidKey key, long amount, boolean simulate, boolean atomic, @Nullable Object origin, @Nullable KeyTransfer.Reservations reservations) {
        if (simulate && !atomic && reservations == null) {
            if (simulatedInserts == null) simulatedInserts = new KeyTransfer.Reservations();
            simulatedInserts.begin(amount);
            try {
                return fillRoutes(key, amount, true, false, origin, simulatedInserts);
            } finally {
                simulatedInserts.clear();
            }
        }
        return fillRoutes(key, amount, simulate, atomic, origin, reservations);
    }

    private long fillRoutes(AEFluidKey key, long amount, boolean simulate, boolean atomic, @Nullable Object origin, @Nullable KeyTransfer.Reservations reservations) {
        long total = 0;
        var data = net.getNetData(pipe.getPipeLongPos(), pipe.getPipePos(), facing);
        if (simulate) {
            for (var inv : data.array) {
                if (pipe.autoTransfer && inv.getTargetPipe() == pipe && inv.getTargetFacing() != pipe.blockedSide) continue;
                long fill = fill(inv, key, amount, simulate, false, atomic, origin, reservations);
                if (atomic && fill > 0) return fill;
                amount -= fill;
                total += fill;
                if (amount <= 0) break;
            }
        } else {
            for (var inv : data) {
                if (pipe.autoTransfer && inv.getTargetPipe() == pipe && inv.getTargetFacing() != pipe.blockedSide) continue;
                long fill = fill(inv, key, amount, simulate, false, atomic, origin, reservations);
                if (atomic && fill > 0) return fill;
                amount -= fill;
                total += fill;
                if (amount <= 0) break;
            }
        }
        return total;
    }

    public long fill(FluidRoutePath routePath, AEFluidKey key, long amount, boolean simulate, boolean ignoreLimit) {
        return fill(routePath, key, amount, simulate, ignoreLimit, false, null, null);
    }

    private long fill(FluidRoutePath routePath, AEFluidKey key, long amount, boolean simulate, boolean ignoreLimit,
                      boolean atomic, @Nullable Object origin, @Nullable KeyTransfer.Reservations reservations) {
        long allowed = ignoreLimit ? amount : checkTransferable(routePath.getProperties().getThroughput(), amount, simulate);
        if (allowed == 0 || (atomic && allowed < amount) || !routePath.matchesFilters(key)) return 0;
        var handler = routePath.getHandler(net.getLevel());
        if (handler == null) return 0;

        var pipeCover = routePath.getTargetPipe().getCoverContainer().getCoverAtSide(routePath.getTargetFacing());
        if (pipeCover instanceof FluidFilterCover filter && !filter.test(IO.OUT, key.getReadOnlyStack())) return 0;
        var regulator = getOutputRegulator(routePath, pipeCover);
        if (regulator != null) {
            switch (regulator.getTransferMode()) {
                case KEEP_EXACT -> {
                    int rate = regulator.getFilteredFluidAmount(Keys.displayFluid(key));
                    if (rate <= 0) return 0;
                    long missing = rate - countFluid(handler, key);
                    if (reservations != null) missing -= reservations.reserved(KeyTransfer.storageIdentity(handler));
                    allowed = Math.min(allowed, missing);
                    if (allowed <= 0 || (atomic && allowed < amount)) return 0;
                }
                case TRANSFER_EXACT -> {
                    int batch = regulator.getFilteredFluidAmount(Keys.displayFluid(key));
                    if (batch <= 0 || allowed < batch || (atomic && batch != amount)) return 0;
                    allowed = batch;
                    atomic = true;
                }
            }
        }

        // 整批只能落到一个出口，不能把同一储罐不同面的模拟余量相加。
        long moved = handler.insertRouted(key, allowed, simulate, atomic, origin, reservations);
        if (!ignoreLimit) transfer(simulate, Keys.saturatedInt(moved));
        return moved;
    }

    @Nullable
    private FluidRegulatorCover getOutputRegulator(FluidRoutePath routePath, @Nullable CoverBehavior pipeCover) {
        var target = routePath.getTargetPipe();
        var side = routePath.getTargetFacing();
        if (pipeCover instanceof FluidRegulatorCover regulator && regulator.getIo() == IO.OUT) return regulator;
        if (getCoverOnPipeNeighbour(target, side) instanceof FluidRegulatorCover regulator && regulator.getIo() == IO.IN) return regulator;
        return null;
    }

    @Nullable
    public CoverBehavior getCoverOnNeighbour(Direction handlerFacing) {
        ICoverable coverable = GTCapabilityHelper.getCoverable(pipe.getNeighborBlockEntity(handlerFacing), handlerFacing.getOpposite());
        if (coverable == null) return null;
        return coverable.getCoverAtSide(handlerFacing.getOpposite());
    }

    @Nullable
    private CoverBehavior getCoverOnPipeNeighbour(FluidPipeBlockEntity targetPipe, Direction targetFacing) {
        ICoverable coverable = GTCapabilityHelper.getCoverable(targetPipe.getNeighborBlockEntity(targetFacing), targetFacing.getOpposite());
        if (coverable == null) return null;
        return coverable.getCoverAtSide(targetFacing.getOpposite());
    }

    public static long countFluid(IKeyHandler<AEFluidKey> handler, AEFluidKey key) {
        long count = 0;
        int size = handler.size();
        for (int i = 0; i < size; i++) {
            long stored = handler.amountAt(i);
            if (stored > 0 && handler.keyAt(i) == key) {
                count += stored;
            }
        }
        return count;
    }

    private int checkTransferable(int rate, long amount, boolean simulate) {
        int max = rate * 20;
        if (simulate) return (int) Math.max(0, Math.min(max - simulatedTransfers, amount));
        else return (int) Math.max(0, Math.min(max - pipe.getTransferredFluids(), amount));
    }

    private void transfer(boolean simulate, int amount) {
        if (simulate) simulatedTransfers += amount;
        else pipe.addTransferredFluids(amount);
    }

    @Override
    public AEKeyType keyType() {
        return AEKeyTypes.FLUIDS;
    }

    @Override
    public int size() {
        return 1;
    }

    @Override
    public @Nullable AEFluidKey keyAt(int slot) {
        return null;
    }

    @Override
    public long amountAt(int slot) {
        return 0;
    }

    @Override
    public long slotLimit(int slot) {
        return Integer.MAX_VALUE;
    }

    @Override
    public long spaceFor(int slot, AEFluidKey key) {
        return Integer.MAX_VALUE;
    }

    @Override
    public long count(AEFluidKey key) {
        return 0;
    }

    @Override
    public boolean isEmpty() {
        return true;
    }

    @Override
    public long insert(int slot, AEFluidKey key, long amount, boolean simulate) {
        return insert(key, amount, simulate);
    }

    @Override
    public long insert(AEFluidKey key, long amount, boolean simulate) {
        return insertRouted(key, amount, simulate, false, null, null);
    }

    @Override
    public long insertRouted(AEFluidKey key, long amount, boolean simulate, boolean atomic, @Nullable Object origin, @Nullable KeyTransfer.Reservations reservations) {
        if (amount <= 0) return 0;
        // a paused pipe accepts nothing, no matter whether a machine or the net itself inserts
        if (!pipe.isWorkingEnabled()) return 0;
        pipe.checkNetwork();
        if (net == null || pipe.isInValid() || pipe.isBlocked(facing)) {
            return 0;
        }
        copyTransferred();
        CoverBehavior pipeCover = pipe.getCoverContainer().getCoverAtSide(facing);
        CoverBehavior tileCover = getCoverOnNeighbour(facing);
        boolean pipePump = pipeCover instanceof PumpCover;
        boolean tilePump = tileCover instanceof PumpCover;
        // abort if there are two pump
        if (pipePump && tilePump) return 0;
        if (tileCover != null && !checkImportCover(tileCover, false, key)) return 0;
        if (!pipe.getNodeData().canTransfer(key)) return 0;
        return fillFirst(key, amount, simulate, atomic, origin, reservations);
    }

    @Override
    public long extract(int slot, AEFluidKey key, long amount, boolean simulate) {
        return 0;
    }

    @Override
    public long extract(AEFluidKey key, long amount, boolean simulate) {
        return 0;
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
}
