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
     * @return 当前存储蒸汽携带的能量，单位 EU
     */
    default long getSteamEnergy() {
        return getFluidKey() == null ? 0 : SteamPressure.energyOf(getFluidStored(), getPressure());
    }
}
