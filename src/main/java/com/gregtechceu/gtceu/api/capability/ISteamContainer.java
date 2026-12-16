package com.gregtechceu.gtceu.api.capability;

import com.gregtechceu.gtceu.api.machine.steam.SteamPressure;

/**
 * 蒸汽容器：压力流体容器的蒸汽实现，额外提供压力等级和能量换算。
 */
public interface ISteamContainer extends IPressureFluidContainer {

    /**
     * @return 当前压力对应的显示等级
     */
    default SteamPressure getSteamTier() {
        return SteamPressure.of(getPressure());
    }

    /**
     * @return the stored steam's energy per mB in EU/mB
     */
    default double getSteamEnergyPerMb() {
        return SteamPressure.energyPerMb(getPressure());
    }

    /**
     * Inserts steam with the supplied energy density so container transfers preserve mixed energy.
     *
     * @param pressure    input pressure in kPa
     * @param amount      input amount in mB
     * @param energyPerMb input energy density in EU/mB
     * @param simulate    whether to simulate without changing the container
     * @return the accepted amount in mB
     */
    default long addSteam(long pressure, long amount, double energyPerMb, boolean simulate) {
        return addFluid(pressure, amount, simulate);
    }

    /**
     * @return 当前存储蒸汽携带的能量，单位 EU
     */
    default long getSteamEnergy() {
        return getFluidKey() == null ? 0 : (long) Math.ceil(getFluidStored() * getSteamEnergyPerMb());
    }
}
