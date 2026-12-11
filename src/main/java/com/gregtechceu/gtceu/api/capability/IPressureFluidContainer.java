package com.gregtechceu.gtceu.api.capability;

import appeng.api.stacks.AEFluidKey;
import org.jetbrains.annotations.Nullable;

/**
 * 压力流体容器：以「存储量 + 压力」表示的流体容器抽象，内容物用 {@link AEFluidKey}（支持 NBT）。
 */
public interface IPressureFluidContainer {

    /**
     * @return 内容物流体；空容器可以为 null
     */
    @Nullable
    AEFluidKey getFluidKey();

    /**
     * 设置内容物流体。蒸汽容器不允许更换，普通压力容器在空容器时可以更换。
     */
    void setFluidKey(@Nullable AEFluidKey key);

    /**
     * 直接设置内容物。
     *
     * @param pressure 压力，单位 kPa
     * @param amount   存储量，单位 mB
     */
    void setFluid(long pressure, long amount);

    /**
     * 以给定压力注入流体。
     *
     * @param pressure 注入压力，单位 kPa
     * @param amount   注入量，单位 mB
     * @param simulate 是否只模拟
     * @return 实际接受（或可接受）的量，单位 mB
     */
    long addFluid(long pressure, long amount, boolean simulate);

    /**
     * 抽出流体。
     *
     * @param pressure 调用方期望的压力
     * @param amount   抽取量，单位 mB
     * @param simulate 是否只模拟
     * @return 实际抽出（或可抽出）的量，单位 mB
     */
    long removeFluid(long pressure, long amount, boolean simulate);

    /**
     * @return 当前存储量，单位 mB
     */
    long getFluidStored();

    /**
     * @return 当前压力，单位 kPa；空容器为 0
     */
    long getPressure();

    /**
     * @return 容量，单位 mB
     */
    long getCapacity();

    /**
     * @return 可承受的最大压力，单位 kPa
     */
    default long getMaxPressure() {
        return Long.MAX_VALUE;
    }
}
