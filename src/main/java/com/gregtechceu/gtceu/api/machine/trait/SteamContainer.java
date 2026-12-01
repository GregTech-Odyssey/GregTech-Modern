package com.gregtechceu.gtceu.api.machine.trait;

import com.gregtechceu.gtceu.api.capability.ISteamContainer;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.steam.SteamPressure;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.utils.GTUtil;

import com.lowdragmc.lowdraglib.syncdata.ISubscription;

import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import appeng.api.stacks.AEFluidKey;
import com.gto.datasynclib.annotations.SaveToDisk;
import com.gto.datasynclib.annotations.SyncToClient;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * 机器上的蒸汽容器：注入按量加权平均，抽出后压力不变、抽空归零；注入压力超过额定值会爆炸。
 */
public class SteamContainer extends MachineTrait implements ICapabilityTrait, ISteamContainer {

    @SaveToDisk(defaultValue = "0")
    @SyncToClient
    private long amount;
    @SaveToDisk(defaultValue = "0")
    @SyncToClient
    private long pressure;

    private final long capacity;
    private final long minPressure;
    private final long maxPressure;
    @Nullable
    private final AEFluidKey fluidKey;
    private final IO capabilityIO;

    private final Predicate<@Nullable Direction> capabilityValidator = GTUtil.FAVORABLE;
    private final List<Runnable> changedListeners = new ArrayList<>();

    /** 压力倍率缓存：压力不变时避免重复查表/插值。 */
    private long cachedPressure = Long.MIN_VALUE;
    private double cachedEnergyPerMb;

    private boolean exploded;

    public SteamContainer(MetaMachine machine, long capacity, long maxPressure, IO capabilityIO) {
        this(machine, capacity, maxPressure, maxPressure, capabilityIO, AEFluidKey.of(GTMaterials.Steam.getFluid()));
    }

    public SteamContainer(MetaMachine machine, long capacity, long minPressure, long maxPressure, IO capabilityIO) {
        this(machine, capacity, minPressure, maxPressure, capabilityIO, AEFluidKey.of(GTMaterials.Steam.getFluid()));
    }

    public SteamContainer(MetaMachine machine, long capacity, long minPressure, long maxPressure, IO capabilityIO,
                          @Nullable AEFluidKey fluidKey) {
        super(machine);
        this.capacity = Math.max(0L, capacity);
        this.minPressure = Math.max(0L, minPressure);
        this.maxPressure = Math.max(1L, maxPressure);
        this.capabilityIO = capabilityIO;
        this.fluidKey = fluidKey;
    }

    //////////////////////////////////////
    // ********* Storage **********//
    //////////////////////////////////////

    @Override
    public void setFluid(long pressure, long amount) {
        long clampedAmount = Math.max(0L, Math.min(amount, capacity));
        long clampedPressure = clampedAmount <= 0 ? 0L : Math.max(1L, Math.min(pressure, maxPressure));
        if (this.amount == clampedAmount && this.pressure == clampedPressure) return;
        this.amount = clampedAmount;
        this.pressure = clampedPressure;
        onContentsChanged();
    }

    @Override
    public long addFluid(long pressure, long amountToAdd, boolean simulate) {
        if (amountToAdd <= 0 || capacity <= 0) return 0;
        if (pressure > maxPressure) {
            // 超压：直接炸掉，一点也收不下
            triggerOverpressure();
            return 0;
        }
        // 低于最低压力（如机器只能吃对应压力）直接拒收
        if (pressure < minPressure) return 0;
        long free = capacity - amount;
        long accepted = Math.min(amountToAdd, free);
        if (accepted <= 0) return 0;
        if (simulate) return accepted;
        long mixed = SteamPressure.mixPressure(amount, this.pressure, accepted, pressure);
        if (mixed > maxPressure) {
            triggerOverpressure();
            return 0;
        }
        this.amount += accepted;
        this.pressure = mixed;
        onContentsChanged();
        return accepted;
    }

    @Override
    public long removeFluid(long pressure, long amountToRemove, boolean simulate) {
        if (amountToRemove <= 0 || amount <= 0) return 0;
        // 只能按容器当前压力抽取，低压容器不能供出高压蒸汽
        if (pressure != this.pressure) return 0;
        long removed = Math.min(amount, amountToRemove);
        if (simulate) return removed;
        this.amount -= removed;
        if (this.amount <= 0) {
            this.amount = 0;
            this.pressure = 0;
        }
        onContentsChanged();
        return removed;
    }

    @Override
    public long getFluidStored() {
        return amount;
    }

    @Override
    public long getPressure() {
        return pressure;
    }

    @Override
    public long getCapacity() {
        return capacity;
    }

    @Override
    public long getMaxPressure() {
        return maxPressure;
    }

    /**
     * @return 最低可输入压力，单位 kPa
     */
    public long getMinPressure() {
        return minPressure;
    }

    @Override
    public @Nullable AEFluidKey getFluidKey() {
        return fluidKey;
    }

    @Override
    public void setFluidKey(@Nullable AEFluidKey key) {}

    /**
     * 当前压力下每 mB 流体携带的能量（EU/mB）。压力不变时走缓存。
     */
    public double getEnergyPerMb() {
        long pressure = this.pressure;
        if (pressure != cachedPressure) {
            cachedPressure = pressure;
            cachedEnergyPerMb = SteamPressure.energyPerMb(pressure);
        }
        return cachedEnergyPerMb;
    }

    @Override
    public long getSteamEnergy() {
        long stored = amount;
        return stored <= 0 ? 0 : (long) Math.ceil(stored * getEnergyPerMb());
    }

    /**
     * @return 还能装入多少，单位 mB
     */
    public long getFreeSpace() {
        return Math.max(0L, capacity - amount);
    }

    public boolean isEmpty() {
        return amount <= 0;
    }

    public boolean isFull() {
        return amount >= capacity;
    }

    //////////////////////////////////////
    // ********* Overpressure **********//
    //////////////////////////////////////

    /**
     * 压力超过容器额定值：移除方块并爆炸。
     */
    protected void triggerOverpressure() {
        if (isRemote() || exploded) return;
        exploded = true;
        var level = getLevel();
        var pos = getPos();
        level.removeBlock(pos, false);
        level.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 2.0F,
                ConfigHolder.INSTANCE.machines.doesExplosionDamagesTerrain ?
                        Level.ExplosionInteraction.BLOCK : Level.ExplosionInteraction.NONE);
    }

    //////////////////////////////////////
    // ********* Listeners **********//
    //////////////////////////////////////

    public ISubscription addChangedListener(Runnable listener) {
        changedListeners.add(listener);
        return () -> changedListeners.remove(listener);
    }

    protected void onContentsChanged() {
        if (isRemote()) return;
        machine.onChanged();
        for (Runnable listener : changedListeners) {
            listener.run();
        }
    }

    //////////////////////////////////////
    // ********* Capability **********//
    //////////////////////////////////////

    @Override
    public IO getCapabilityIO() {
        return capabilityIO;
    }

    @Override
    public Predicate<Direction> getCapabilityValidator() {
        return capabilityValidator;
    }

    /**
     * 只有能放下且压力不超限时才允许注入，供相邻传输使用。
     */
    public boolean canAccept(long inPressure) {
        return inPressure >= minPressure && inPressure <= maxPressure && getFreeSpace() > 0 && !machine.isRemoved();
    }

    /**
     * 爆炸会移除方块，工具判断用。
     */
    public boolean isExploded() {
        return exploded;
    }

    @Override
    public String toString() {
        return "SteamContainer[" + amount + " mB @" + pressure + " kPa, cap=" + capacity + "]";
    }
}
