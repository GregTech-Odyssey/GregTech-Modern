package com.gregtechceu.gtceu.api.machine.steam;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import org.jetbrains.annotations.NotNull;

/**
 * 蒸汽压力等级，仅用于显示；运算使用原始 kPa。区间按锅炉分档，能量倍率在边界间线性插值。
 */
public enum SteamPressure {

    ULTRA_LOW(0, 100, 0.5D, "ultra_low", ChatFormatting.GRAY),
    LOW(100, 1600, 2.0D, "low", ChatFormatting.GREEN),
    MEDIUM(1600, 4000, 8.0D, "medium", ChatFormatting.AQUA),
    HIGH(4000, 10000, 32.0D, "high", ChatFormatting.GOLD),
    ULTRA_HIGH(10000, 22060, 128.0D, "ultra_high", ChatFormatting.RED),
    SUPERCRITICAL(22060, Long.MAX_VALUE, 512.0D, "supercritical", ChatFormatting.LIGHT_PURPLE);

    /** 超低压的上界，也是所有单方块蒸汽机器的额定压力。 */
    public static final long ULTRA_LOW_PRESSURE = 100L;

    /**
     * 各档名义压力，按等级顺序排列。热路径（减压器）用它避免 {@code values()} 的数组拷贝。
     */
    public static final long[] NOMINAL_PRESSURES = { 100L, 1600L, 4000L, 10000L, 22060L, 30000L };

    private final long minPressure;
    private final long maxPressure;
    private final double energyAtUpperBound;
    private final String name;
    private final ChatFormatting color;

    SteamPressure(long minPressure, long maxPressure, double energyAtUpperBound, String name, ChatFormatting color) {
        this.minPressure = minPressure;
        this.maxPressure = maxPressure;
        this.energyAtUpperBound = energyAtUpperBound;
        this.name = name;
        this.color = color;
    }

    /**
     * @return 该等级的下界（含）
     */
    public long getMinPressure() {
        return minPressure;
    }

    /**
     * @return 该等级的上界（不含，最高一级为 {@link Long#MAX_VALUE}）
     */
    public long getMaxPressure() {
        return maxPressure;
    }

    /**
     * 该等级的名义压力，用于锅炉/标签显示。超低压取上界 100 kPa，超临界取 30 MPa。
     *
     * @return 名义压力，单位 kPa
     */
    public long getNominalPressure() {
        return switch (this) {
            case ULTRA_LOW -> ULTRA_LOW_PRESSURE;
            case LOW -> 1600L;
            case MEDIUM -> 4000L;
            case HIGH -> 10000L;
            case ULTRA_HIGH -> 22060L;
            case SUPERCRITICAL -> 30000L;
        };
    }

    /**
     * 上一个等级；超低压返回自身。
     *
     * @return 低压一档的等级
     */
    public @NotNull SteamPressure previous() {
        return this == ULTRA_LOW ? this : values()[ordinal() - 1];
    }

    /**
     * 下一个等级；超临界返回自身。
     *
     * @return 高压一档的等级
     */
    public @NotNull SteamPressure next() {
        return this == SUPERCRITICAL ? this : values()[ordinal() + 1];
    }

    public ChatFormatting getColor() {
        return color;
    }

    public @NotNull MutableComponent getDisplayName() {
        return Component.translatable("gtceu.steam_pressure." + name).withStyle(color);
    }

    /**
     * 根据压力值取显示等级。
     *
     * @param pressure 压力，单位 kPa
     * @return 对应等级
     */
    public static @NotNull SteamPressure of(long pressure) {
        if (pressure <= ULTRA_LOW.maxPressure) return ULTRA_LOW;
        if (pressure <= LOW.maxPressure) return LOW;
        if (pressure <= MEDIUM.maxPressure) return MEDIUM;
        if (pressure <= HIGH.maxPressure) return HIGH;
        if (pressure <= ULTRA_HIGH.maxPressure) return ULTRA_HIGH;
        return SUPERCRITICAL;
    }

    /**
     * 单位蒸汽携带的能量（EU/mB），在等级边界之间线性插值。
     *
     * @param pressure 压力，单位 kPa
     * @return EU/mB
     */
    public static double energyPerMb(long pressure) {
        if (pressure <= ULTRA_LOW_PRESSURE) return ULTRA_LOW.energyAtUpperBound;
        if (pressure < LOW.maxPressure) {
            return lerp(ULTRA_LOW.energyAtUpperBound, LOW.energyAtUpperBound,
                    (double) (pressure - ULTRA_LOW.maxPressure) / (LOW.maxPressure - ULTRA_LOW.maxPressure));
        }
        if (pressure < MEDIUM.maxPressure) {
            return lerp(LOW.energyAtUpperBound, MEDIUM.energyAtUpperBound,
                    (double) (pressure - LOW.maxPressure) / (MEDIUM.maxPressure - LOW.maxPressure));
        }
        if (pressure < HIGH.maxPressure) {
            return lerp(MEDIUM.energyAtUpperBound, HIGH.energyAtUpperBound,
                    (double) (pressure - MEDIUM.maxPressure) / (HIGH.maxPressure - MEDIUM.maxPressure));
        }
        if (pressure < ULTRA_HIGH.maxPressure) {
            return lerp(HIGH.energyAtUpperBound, ULTRA_HIGH.energyAtUpperBound,
                    (double) (pressure - HIGH.maxPressure) / (ULTRA_HIGH.maxPressure - HIGH.maxPressure));
        }
        // 跨过临界点后直接按超临界倍率计算
        return SUPERCRITICAL.energyAtUpperBound;
    }

    /**
     * 计算给定蒸汽量与压力下携带的能量。
     *
     * @param steam    蒸汽量，单位 mB
     * @param pressure 压力，单位 kPa
     * @return 能量，单位 EU
     */
    public static long energyOf(long steam, long pressure) {
        if (steam <= 0 || pressure <= 0) return 0;
        return (long) Math.ceil(steam * energyPerMb(pressure));
    }

    /**
     * 计算携带指定能量所需的蒸汽量（向上取整）。
     *
     * @param energy   能量，单位 EU
     * @param pressure 压力，单位 kPa
     * @return 蒸汽量，单位 mB
     */
    public static long steamForEnergy(long energy, long pressure) {
        if (energy <= 0) return 0;
        double ratio = energyPerMb(Math.max(pressure, 1L));
        return Math.max(1L, (long) Math.ceil(energy / ratio));
    }

    /**
     * 压力区间内的总量守恒混合：按注入量加权平均。
     *
     * @param storedSteam    已有的蒸汽量
     * @param storedPressure 已有的压力
     * @param addedSteam     新注入的蒸汽量
     * @param addedPressure  新注入的压力
     * @return 混合后的压力；总量为 0 时返回 0
     */
    public static long mixPressure(long storedSteam, long storedPressure, long addedSteam, long addedPressure) {
        long total = storedSteam + addedSteam;
        if (total <= 0) return 0;
        if (storedSteam <= 0) return Math.max(1L, addedPressure);
        if (addedSteam <= 0) return Math.max(1L, storedPressure);
        double mixed = ((double) storedSteam * storedPressure + (double) addedSteam * addedPressure) / total;
        return Math.max(1L, Math.round(mixed));
    }

    private static double lerp(double from, double to, double t) {
        return from + (to - from) * Math.max(0.0D, Math.min(1.0D, t));
    }
}
