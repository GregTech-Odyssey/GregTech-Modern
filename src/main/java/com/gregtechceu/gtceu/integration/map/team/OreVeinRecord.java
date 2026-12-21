package com.gregtechceu.gtceu.integration.map.team;

import com.gregtechceu.gtceu.api.data.worldgen.ores.GeneratedVeinMetadata;
import com.gregtechceu.gtceu.api.registry.GTRegistries;

import net.minecraft.resources.ResourceLocation;

import org.jetbrains.annotations.Nullable;

/**
 * 队伍共享普通矿脉记录，与 {@link GeneratedVeinMetadata} 的身份字段一致，不含个人枯竭标记。
 */
public record OreVeinRecord(ResourceLocation id, long originChunk, long center, ResourceLocation definitionId) {

    @Nullable
    public static OreVeinRecord fromMetadata(GeneratedVeinMetadata vein) {
        if (!GTRegistries.ORE_VEINS.containsValue(vein.definition())) return null;
        ResourceLocation definitionId = GTRegistries.ORE_VEINS.getKey(vein.definition());
        return new OreVeinRecord(vein.id(), vein.originChunk().toLong(), vein.center().asLong(), definitionId);
    }
}
