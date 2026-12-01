package com.gregtechceu.gtceu.common.machine.multiblock.part;

import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.capability.GTCapability;
import com.gregtechceu.gtceu.api.machine.feature.IAutoOutput;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.machine.steam.SteamPressure;
import com.gregtechceu.gtceu.api.machine.steam.SteamTransfer;
import com.gregtechceu.gtceu.api.machine.trait.KeyHandlerTrait;
import com.gregtechceu.gtceu.api.machine.trait.SteamContainer;
import com.gregtechceu.gtceu.api.misc.TickTimeMonitor;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.transfer.key.PressureFluidKeyHandler;
import com.gregtechceu.gtceu.common.data.GTTickTimeMonitors;
import com.gregtechceu.gtceu.common.machine.multiblock.steam.SteamTankMachine;

import com.lowdragmc.lowdraglib.syncdata.ISubscription;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;

import com.suried.gtoutils.schedule.Task;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import javax.annotation.ParametersAreNonnullByDefault;

/**
 * 蒸汽储罐阀门：流体蒸汽按 1:1 转成超低压蒸汽写入储罐，储罐蒸汽从阀门按压力输出。
 */
@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class SteamTankValvePartMachine extends MultiblockPartMachine implements IAutoOutput {

    /** 流体视图：包装储罐控制器里的蒸汽容器，不占额外流体仓。 */
    @Getter
    private final PressureFluidKeyHandler steamFluidHandler;

    @Nullable
    private SteamContainer steamTank;

    protected final TickTimeMonitor pumpMonitor = holder.monitorTick(GTTickTimeMonitors.STEAM, this::pump);
    @Nullable
    protected Task pumpSubs;
    @Nullable
    private ISubscription tankListener;

    public SteamTankValvePartMachine(MetaMachineBlockEntity holder, Object... args) {
        super(holder);
        this.steamFluidHandler = new PressureFluidKeyHandler(() -> this.steamTank, IO.IN, SteamPressure.ULTRA_LOW_PRESSURE);
        new KeyHandlerTrait<>(this, steamFluidHandler, IO.IN);
    }

    @Nullable
    public SteamContainer getSteamTank() {
        return steamTank;
    }

    @Override
    public boolean canShared() {
        return false;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        updatePumpSubscription();
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (pumpSubs != null) {
            pumpSubs.cancel();
            pumpSubs = null;
        }
        unsubscribeTank();
    }

    @Override
    public void addedToController(IMultiController controller) {
        super.addedToController(controller);
        if (controller instanceof SteamTankMachine tank) {
            steamTank = tank.getSteamTank();
            notifyNeighborsUpdate();
            unsubscribeTank();
            tankListener = steamTank.addChangedListener(this::updatePumpSubscription);
            updatePumpSubscription();
        }
    }

    @Override
    public void removedFromController(IMultiController controller) {
        super.removedFromController(controller);
        steamTank = null;
        unsubscribeTank();
        updatePumpSubscription();
    }

    private void unsubscribeTank() {
        if (tankListener != null) {
            tankListener.unsubscribe();
            tankListener = null;
        }
    }

    /**
     * 只有储罐里有蒸汽时才订阅每 tick 的输出逻辑。
     */
    protected void updatePumpSubscription() {
        if (steamTank != null && !steamTank.isEmpty()) {
            pumpSubs = subscribeServerTick(pumpSubs, pumpMonitor, 20);
        } else {
            if (pumpSubs != null) {
                pumpSubs.cancel();
                pumpSubs = null;
            }
        }
    }

    /**
     * 每 tick 把储罐里的蒸汽按压力推到相邻容器。
     */
    protected void pump() {
        if (isRemote()) return;
        if (steamTank == null || steamTank.isEmpty()) {
            updatePumpSubscription();
            return;
        }
        SteamTransfer.push(steamTank, this, getFrontFacing());
    }

    @Override
    public @Nullable <T> Object getGTCapability(Class<T> cap, Direction side) {
        if (cap == GTCapability.STEAM_CONTAINER) {
            return steamTank != null && steamTank.hasCapability(side) ? steamTank : GTCapability.EMPTY;
        }
        return super.getGTCapability(cap, side);
    }

    @Override
    public void onRotated(Direction oldFacing, Direction newFacing) {
        super.onRotated(oldFacing, newFacing);
    }

    @Override
    public void onNeighborChanged(Block block, BlockPos fromPos, boolean isMoving) {
        super.onNeighborChanged(block, fromPos, isMoving);
    }

    @Override
    public boolean isAutoOutputtingFluids(Direction side) {
        return false;
    }
}
