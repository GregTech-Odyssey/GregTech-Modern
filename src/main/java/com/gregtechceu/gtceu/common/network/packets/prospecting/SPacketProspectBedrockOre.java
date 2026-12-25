package com.gregtechceu.gtceu.common.network.packets.prospecting;

import com.gregtechceu.gtceu.api.gui.misc.ProspectorMode;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.integration.map.cache.client.GTClientCache;

import com.lowdragmc.lowdraglib.networking.IHandlerContext;

import net.minecraft.network.FriendlyByteBuf;

public class SPacketProspectBedrockOre extends SPacketProspect<ProspectorMode.OreInfo> {

    public SPacketProspectBedrockOre() {
        super();
    }

    @Override
    public void encodeData(FriendlyByteBuf buf, ProspectorMode.OreInfo data) {
        ProspectorMode.BEDROCK_ORE.serialize(data, buf);
    }

    @Override
    public ProspectorMode.OreInfo decodeData(FriendlyByteBuf buf) {
        return ProspectorMode.BEDROCK_ORE.deserialize(buf);
    }

    @Override
    public void execute(IHandlerContext handler) {
        data.rowMap().forEach((level, ores) -> ores.forEach((blockPos, ore) -> {
            if (ore == null) return;
            var definition = ore.vein() == null ? null : GTRegistries.BEDROCK_ORE_DEFINITIONS.get(ore.vein());
            ProspectorMode.OreInfo[] entries = definition != null ? ProspectorMode.OreInfo.entriesOf(definition, ore.vein(), ore.yield(), ore.left(), ore.observedAt()) : new ProspectorMode.OreInfo[] { ore };
            GTClientCache.instance.addBedrockOre(level, blockPos.getX() >> 4, blockPos.getZ() >> 4, entries);
        }));
    }
}
