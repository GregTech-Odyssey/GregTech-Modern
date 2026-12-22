package com.gregtechceu.gtceu.integration.map.team;

import com.gregtechceu.gtceu.api.gui.misc.ProspectorMode;

import net.minecraft.resources.ResourceLocation;

import org.jetbrains.annotations.Nullable;

/**
 * 队伍共享基岩资源记录（基岩流体或基岩矿脉），保存定义标识、产量、剩余百分比与服务端观测时间。
 */
public record BedrockRecord(ResourceLocation definitionId, int yield, int left, long observedAt) {

    public boolean sameValue(BedrockRecord other) {
        return yield == other.yield && left == other.left && definitionId.equals(other.definitionId);
    }

    @Nullable
    public static BedrockRecord fromFluidInfo(@Nullable ProspectorMode.FluidInfo info) {
        if (info == null || info.vein() == null) return null;
        return new BedrockRecord(info.vein(), info.yield(), info.left(), info.observedAt());
    }

    @Nullable
    public static BedrockRecord fromOreInfos(@Nullable ProspectorMode.OreInfo[] infos) {
        if (infos == null || infos.length == 0) return null;
        ProspectorMode.OreInfo first = infos[0];
        if (first == null || first.vein() == null) return null;
        return new BedrockRecord(first.vein(), first.yield(), first.left(), first.observedAt());
    }
}
