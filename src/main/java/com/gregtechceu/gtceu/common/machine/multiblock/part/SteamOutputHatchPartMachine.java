package com.gregtechceu.gtceu.common.machine.multiblock.part;

import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.capability.GTCapability;
import com.gregtechceu.gtceu.api.machine.multiblock.part.WorkableTieredIOPartMachine;
import com.gregtechceu.gtceu.api.machine.steam.SteamPressure;
import com.gregtechceu.gtceu.api.machine.steam.SteamTransfer;
import com.gregtechceu.gtceu.api.machine.trait.SteamContainer;
import com.gregtechceu.gtceu.api.misc.TickTimeMonitor;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.common.data.GTTickTimeMonitors;

import com.lowdragmc.lowdraglib.syncdata.ISubscription;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.Direction;

import com.gto.datasynclib.annotations.SaveToDisk;
import com.suried.gtoutils.schedule.Task;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import javax.annotation.ParametersAreNonnullByDefault;

/**
 * 多方块蒸汽输出仓：自带容器（容量是输入仓的 4 倍），把蒸汽按压力输出给相邻容器。
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class SteamOutputHatchPartMachine extends WorkableTieredIOPartMachine {

    public static final int OUTPUT_CAPACITY = 4 * SteamHatchPartMachine.INITIAL_TANK_CAPACITY;

    @Getter
    @SaveToDisk
    private final SteamContainer steamTank;
    @Nullable
    private ISubscription tankListener;
    private final TickTimeMonitor pumpMonitor = holder.monitorTick(GTTickTimeMonitors.STEAM, this::pump);
    @Nullable
    protected Task pumpSubs;

    public SteamOutputHatchPartMachine(MetaMachineBlockEntity holder) {
        super(holder, 0, IO.OUT);
        this.steamTank = new SteamContainer(this, OUTPUT_CAPACITY, 0, SteamPressure.MEDIUM.getNominalPressure(), IO.OUT);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        tankListener = steamTank.addChangedListener(this::updatePumpSubscription);
        updatePumpSubscription();
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (tankListener != null) {
            tankListener.unsubscribe();
            tankListener = null;
        }
        if (pumpSubs != null) {
            pumpSubs.cancel();
            pumpSubs = null;
        }
    }

    protected void updatePumpSubscription() {
        if (!steamTank.isEmpty()) {
            pumpSubs = subscribeServerTick(pumpSubs, pumpMonitor, 20);
        } else if (pumpSubs != null) {
            pumpSubs.cancel();
            pumpSubs = null;
        }
    }

    protected void pump() {
        if (isRemote()) return;
        if (steamTank.isEmpty()) {
            updatePumpSubscription();
            return;
        }
        SteamTransfer.pushAll(steamTank, this);
    }

    @Override
    public @Nullable <T> Object getGTCapability(Class<T> cap, Direction side) {
        if (cap == GTCapability.STEAM_CONTAINER) {
            return steamTank.hasCapability(side) ? steamTank : GTCapability.EMPTY;
        }
        return super.getGTCapability(cap, side);
    }
}
