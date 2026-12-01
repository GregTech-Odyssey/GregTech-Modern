package com.gregtechceu.gtceu.api.machine.steam;

import com.gregtechceu.gtceu.api.machine.feature.IDummyEnergyMachine;
import com.gregtechceu.gtceu.api.machine.trait.SteamContainer;

/**
 * 把 {@link SteamContainer} 包装成能量容器，压力低于额定值时无法取能。
 */
public class SteamEnergyContainer extends IDummyEnergyMachine.DummyContainer {

    private final SteamContainer steam;
    private final double conversionRate;
    private final long minPressure;

    public SteamEnergyContainer(SteamContainer steam, double conversionRate, long minPressure) {
        super(0);
        this.steam = steam;
        this.conversionRate = conversionRate;
        this.minPressure = minPressure;
    }

    public SteamContainer getSteamContainer() {
        return steam;
    }

    public long getFluidStored() {
        return steam.getFluidStored();
    }

    public long getCapacity() {
        return steam.getCapacity();
    }

    public long getMinPressure() {
        return minPressure;
    }

    public boolean hasEnoughPressure() {
        long pressure = steam.getPressure();
        return pressure > 0 && pressure >= minPressure;
    }

    @Override
    public long changeEnergy(long differenceAmount) {
        if (differenceAmount >= 0) {
            // 蒸汽机器只消耗能量，不接受外部供能
            return 0;
        }
        long eu = -differenceAmount;
        long pressure = steam.getPressure();
        if (pressure <= 0 || pressure < minPressure) return 0;
        double ratio = steam.getEnergyPerMb();
        if (ratio <= 0) return 0;
        long needed = Math.max(1L, (long) Math.ceil(eu * conversionRate / ratio));
        if (steam.getFluidStored() < needed) return 0;
        if (steam.removeFluid(pressure, needed, true) < needed) return 0;
        steam.removeFluid(pressure, needed, false);
        return -eu;
    }

    @Override
    public long getEnergyStored() {
        long pressure = steam.getPressure();
        if (pressure <= 0) return 0;
        return (long) (steam.getFluidStored() * steam.getEnergyPerMb() / conversionRate);
    }

    @Override
    public long getEnergyCapacity() {
        long pressure = Math.max(steam.getPressure(), minPressure);
        return (long) (steam.getCapacity() * SteamPressure.energyPerMb(pressure) / conversionRate);
    }

    /**
     * 给定能量换算成该压力下的蒸汽消耗量（向上取整）。
     */
    public long steamForEu(long eu, long pressure) {
        if (eu <= 0 || pressure <= 0) return 0;
        double ratio = SteamPressure.energyPerMb(pressure);
        if (ratio <= 0) return Long.MAX_VALUE;
        return Math.max(1L, (long) Math.ceil(eu * conversionRate / ratio));
    }
}
