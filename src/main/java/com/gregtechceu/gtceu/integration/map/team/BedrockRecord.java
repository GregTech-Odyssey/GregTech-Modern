package com.gregtechceu.gtceu.integration.map.team;

import com.gregtechceu.gtceu.api.gui.misc.ProspectorMode;

import net.minecraft.resources.ResourceLocation;

import org.jetbrains.annotations.Nullable;

/**
 * 队伍共享基岩资源记录（基岩流体或基岩矿脉），仅保存定义标识与已公开的产量/剩余百分比。
 */
public record BedrockRecord(ResourceLocation definitionId, int yield, int left) {

    @Nullable
    public static BedrockRecord fromFluidInfo(@Nullable ProspectorMode.FluidInfo info) {
        if (info == null || info.vein() == null) return null;
        return new BedrockRecord(info.vein(), info.yield(), info.left());
    }

    @Nullable
    public static BedrockRecord fromOreInfos(@Nullable ProspectorMode.OreInfo[] infos) {
        if (infos == null || infos.length == 0) return null;
        ProspectorMode.OreInfo first = infos[0];
        if (first == null || first.vein() == null) return null;
        return new BedrockRecord(first.vein(), first.yield(), first.left());
    }
}
