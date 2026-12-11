package com.gregtechceu.gtceu.common.machine.multiblock.generator;

import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IWorkableMultiPart;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.machine.steam.SteamPressure;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableInventory;
import com.gregtechceu.gtceu.api.machine.trait.SteamContainer;
import com.gregtechceu.gtceu.api.misc.TickTimeMonitor;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTTickTimeMonitors;
import com.gregtechceu.gtceu.common.machine.multiblock.part.SteamHatchPartMachine;

import com.lowdragmc.lowdraglib.syncdata.ISubscription;

import net.minecraft.MethodsReturnNonnullByDefault;

import appeng.api.stacks.AEFluidKey;
import com.gto.datasynclib.annotations.SaveToDisk;
import com.suried.gtoutils.schedule.Task;
import org.jetbrains.annotations.Nullable;

import javax.annotation.ParametersAreNonnullByDefault;

/**
 * 大型蒸汽涡轮：把蒸汽仓里的蒸汽按压力折算成等能量蒸汽，供原有流体涡轮配方使用。
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class LargeSteamTurbineMachine extends LargeTurbineMachine {

    private static final int BUFFER_CAPACITY = 64000;

    @SaveToDisk
    private final NotifiableInventory<AEFluidKey> steamBuffer;

    @Nullable
    private SteamContainer steamTank;
    @Nullable
    protected Task fillSubs;
    @Nullable
    private ISubscription tankListener;
    @Nullable
    private ISubscription bufferListener;

    private final TickTimeMonitor fillMonitor = holder.monitorTick(GTTickTimeMonitors.STEAM, this::fillBuffer);

    public LargeSteamTurbineMachine(MetaMachineBlockEntity holder, int tier) {
        super(holder, tier);
        this.steamBuffer = NotifiableInventory.fluids(this, 1, BUFFER_CAPACITY, IO.IN, IO.NONE)
                .setFilter(key -> key instanceof AEFluidKey fluid && fluid.getFluid() == GTMaterials.Steam.getFluid());
    }

    @Override
    public void onLoad() {
        super.onLoad();
        bufferListener = steamBuffer.addChangedListener(this::updateFillSubscription);
    }

    @Override
    public void onStructureFormed() {
        super.onStructureFormed();
        steamTank = null;
        for (var part : getParts(IWorkableMultiPart.class)) {
            if (!PartAbility.STEAM.isApplicable(part.self().getDefinition().get())) continue;
            if (part.self() instanceof SteamHatchPartMachine hatch) {
                steamTank = hatch.getSteamTank();
                break;
            }
        }
        var tank = steamTank;
        if (tank != null) {
            tankListener = tank.addChangedListener(this::updateFillSubscription);
        }
        updateFillSubscription();
    }

    @Override
    public void onStructureInvalid() {
        super.onStructureInvalid();
        steamTank = null;
        unsubscribeTank();
        if (fillSubs != null) {
            fillSubs.cancel();
            fillSubs = null;
        }
    }

    @Override
    public void onUnload() {
        super.onUnload();
        unsubscribeTank();
        if (bufferListener != null) {
            bufferListener.unsubscribe();
            bufferListener = null;
        }
        if (fillSubs != null) {
            fillSubs.cancel();
            fillSubs = null;
        }
    }

    private void unsubscribeTank() {
        if (tankListener != null) {
            tankListener.unsubscribe();
            tankListener = null;
        }
    }

    protected void updateFillSubscription() {
        long free = steamBuffer.storage.slotLimit(0) - steamBuffer.storage.amountAt(0);
        if (steamTank != null && !steamTank.isEmpty() && free > 0) {
            fillSubs = subscribeServerTick(fillSubs, fillMonitor, 10);
        } else if (fillSubs != null) {
            fillSubs.cancel();
            fillSubs = null;
        }
    }

    protected void fillBuffer() {
        if (isRemote()) return;
        var tank = steamTank;
        if (tank == null || tank.isEmpty()) {
            updateFillSubscription();
            return;
        }
        var storage = steamBuffer.storage;
        long free = storage.slotLimit(0) - storage.amountAt(0);
        if (free <= 0) {
            updateFillSubscription();
            return;
        }
        long pressure = tank.getPressure();
        // 按能量折算成超低压蒸汽的量，让原来的流体配方按能量消耗
        double factor = SteamPressure.energyPerMb(pressure) /
                SteamPressure.energyPerMb(SteamPressure.ULTRA_LOW_PRESSURE);
        long bufferAmount = (long) Math.min(free, 640L * factor);
        long containerAmount = (long) Math.floor(bufferAmount / factor);
        if (containerAmount <= 0) return;
        bufferAmount = (long) Math.ceil(containerAmount * factor);
        if (bufferAmount > free) {
            bufferAmount = free;
            containerAmount = (long) Math.floor(bufferAmount / factor);
            if (containerAmount <= 0) return;
        }
        var key = storage.keyAt(0);
        if (key == null) key = AEFluidKey.of(GTMaterials.Steam.getFluid());
        if (storage.insert(key, bufferAmount, true) < bufferAmount) return;
        storage.insert(key, bufferAmount, false);
        tank.removeFluid(pressure, containerAmount, false);
    }
}
