package com.gregtechceu.gtceu.common.network.packets.prospecting;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.worldgen.GTOreDefinition;
import com.gregtechceu.gtceu.api.data.worldgen.bedrockfluid.BedrockFluidDefinition;
import com.gregtechceu.gtceu.api.data.worldgen.bedrockore.BedrockOreDefinition;
import com.gregtechceu.gtceu.api.data.worldgen.ores.GeneratedVeinMetadata;
import com.gregtechceu.gtceu.api.gui.misc.ProspectorMode;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.integration.map.ClientCacheManager;
import com.gregtechceu.gtceu.integration.map.cache.GridPos;
import com.gregtechceu.gtceu.integration.map.cache.client.GTClientCache;
import com.gregtechceu.gtceu.integration.map.team.TeamProspectingBatchCodec;

import com.lowdragmc.lowdraglib.networking.IHandlerContext;
import com.lowdragmc.lowdraglib.networking.IPacket;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import com.gto.datasynclib.util.ByteBufCodecExtends;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.jetbrains.annotations.Nullable;

/**
 * 队伍探矿共享的紧凑批次包，单包按维度与资源类型承载普通矿脉、基岩流体或基岩矿脉记录。
 * 客户端静默合入本地缓存，不触发逐条聊天提示且保留个人枯竭标记。
 */
public final class SPacketTeamProspectBatch implements IPacket {

    private ResourceLocation dimension;
    private byte type;
    @Nullable
    private ObjectArrayList<TeamProspectingBatchCodec.OreWireEntry> oreEntries;
    @Nullable
    private ObjectArrayList<TeamProspectingBatchCodec.BedrockWireEntry> bedrockEntries;

    public SPacketTeamProspectBatch() {}

    public static SPacketTeamProspectBatch ofOreVeins(ResourceLocation dimension,
                                                      ObjectArrayList<TeamProspectingBatchCodec.OreWireEntry> entries) {
        SPacketTeamProspectBatch packet = new SPacketTeamProspectBatch();
        packet.dimension = dimension;
        packet.type = TeamProspectingBatchCodec.TYPE_ORE_VEIN;
        packet.oreEntries = entries;
        return packet;
    }

    public static SPacketTeamProspectBatch ofBedrockFluids(ResourceLocation dimension,
                                                           ObjectArrayList<TeamProspectingBatchCodec.BedrockWireEntry> entries) {
        SPacketTeamProspectBatch packet = new SPacketTeamProspectBatch();
        packet.dimension = dimension;
        packet.type = TeamProspectingBatchCodec.TYPE_BEDROCK_FLUID;
        packet.bedrockEntries = entries;
        return packet;
    }

    public static SPacketTeamProspectBatch ofBedrockOres(ResourceLocation dimension,
                                                         ObjectArrayList<TeamProspectingBatchCodec.BedrockWireEntry> entries) {
        SPacketTeamProspectBatch packet = new SPacketTeamProspectBatch();
        packet.dimension = dimension;
        packet.type = TeamProspectingBatchCodec.TYPE_BEDROCK_ORE;
        packet.bedrockEntries = entries;
        return packet;
    }

    public ResourceLocation dimension() {
        return dimension;
    }

    public byte type() {
        return type;
    }

    @Nullable
    public ObjectArrayList<TeamProspectingBatchCodec.OreWireEntry> oreEntries() {
        return oreEntries;
    }

    @Nullable
    public ObjectArrayList<TeamProspectingBatchCodec.BedrockWireEntry> bedrockEntries() {
        return bedrockEntries;
    }

    public int entryCount() {
        if (type == TeamProspectingBatchCodec.TYPE_ORE_VEIN) {
            return oreEntries == null ? 0 : oreEntries.size();
        }
        return bedrockEntries == null ? 0 : bedrockEntries.size();
    }

    @Override
    public void encode(FriendlyByteBuf buf) {
        ByteBufCodecExtends.RESOURCE_LOCATION_CODEC.encode(buf, dimension);
        buf.writeByte(type);
        if (type == TeamProspectingBatchCodec.TYPE_ORE_VEIN) {
            int count = oreEntries == null ? 0 : oreEntries.size();
            buf.writeVarInt(count);
            for (int i = 0; i < count; i++) {
                TeamProspectingBatchCodec.writeOreEntry(buf, oreEntries.get(i));
            }
        } else {
            int count = bedrockEntries == null ? 0 : bedrockEntries.size();
            buf.writeVarInt(count);
            for (int i = 0; i < count; i++) {
                TeamProspectingBatchCodec.writeBedrockEntry(buf, bedrockEntries.get(i));
            }
        }
    }

    @Override
    public void decode(FriendlyByteBuf buf) {
        dimension = ByteBufCodecExtends.RESOURCE_LOCATION_CODEC.decode(buf);
        type = buf.readByte();
        int count = buf.readVarInt();
        if (count < 0 || count > TeamProspectingBatchCodec.MAX_ENTRIES_PER_PACKET) {
            throw new IllegalArgumentException("Invalid team prospecting batch entry count: " + count);
        }
        switch (type) {
            case TeamProspectingBatchCodec.TYPE_ORE_VEIN -> {
                oreEntries = new ObjectArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    oreEntries.add(TeamProspectingBatchCodec.readOreEntry(buf));
                }
            }
            case TeamProspectingBatchCodec.TYPE_BEDROCK_FLUID, TeamProspectingBatchCodec.TYPE_BEDROCK_ORE -> {
                bedrockEntries = new ObjectArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    bedrockEntries.add(TeamProspectingBatchCodec.readBedrockEntry(buf));
                }
            }
            default -> throw new IllegalArgumentException("Unknown team prospecting batch resource type: " + type);
        }
    }

    @Override
    public void execute(IHandlerContext handler) {
        if (!handler.isClient() || !ClientCacheManager.isInitialized() || dimension == null) return;
        ResourceKey<Level> dimKey = ResourceKey.create(Registries.DIMENSION, dimension);
        switch (type) {
            case TeamProspectingBatchCodec.TYPE_ORE_VEIN -> applyOreVeins(dimKey);
            case TeamProspectingBatchCodec.TYPE_BEDROCK_FLUID -> applyBedrockFluids(dimKey);
            case TeamProspectingBatchCodec.TYPE_BEDROCK_ORE -> applyBedrockOres(dimKey);
            default -> GTCEu.LOGGER.warn("Ignoring team prospecting batch with unknown resource type {}", type);
        }
    }

    private void applyOreVeins(ResourceKey<Level> dimKey) {
        if (oreEntries == null || oreEntries.isEmpty()) return;
        int maxId = GTRegistries.ORE_VEINS.values().size();
        for (int i = 0; i < oreEntries.size(); i++) {
            var entry = oreEntries.get(i);
            int defId = entry.defId();
            if (defId < 0 || defId >= maxId) {
                GTCEu.LOGGER.warn("Skipping team ore vein entry with out-of-range definition id {}", defId);
                continue;
            }
            GTOreDefinition definition = GTRegistries.ORE_VEINS.get(defId);
            if (definition == null) continue;
            ResourceLocation defKey = GTRegistries.ORE_VEINS.getKey(definition);
            ResourceLocation veinId = entry.customId() != null ? entry.customId() : defKey;
            BlockPos center = BlockPos.of(entry.center());
            var metadata = new GeneratedVeinMetadata(veinId, new ChunkPos(entry.originChunk()), center, definition, false);
            GTClientCache.instance.addVeinSilent(dimKey, GridPos.blockToGridCoords(center.getX()), GridPos.blockToGridCoords(center.getZ()), metadata);
        }
    }

    private void applyBedrockFluids(ResourceKey<Level> dimKey) {
        if (bedrockEntries == null || bedrockEntries.isEmpty()) return;
        int maxId = GTRegistries.BEDROCK_FLUID_DEFINITIONS.values().size();
        for (int i = 0; i < bedrockEntries.size(); i++) {
            var entry = bedrockEntries.get(i);
            int defId = entry.defId();
            if (defId < 0 || defId >= maxId) {
                GTCEu.LOGGER.warn("Skipping team bedrock fluid entry with out-of-range definition id {}", defId);
                continue;
            }
            BedrockFluidDefinition definition = GTRegistries.BEDROCK_FLUID_DEFINITIONS.get(defId);
            if (definition == null) continue;
            ResourceLocation defKey = GTRegistries.BEDROCK_FLUID_DEFINITIONS.getKey(definition);
            var info = new ProspectorMode.FluidInfo(definition.fluid(), entry.yield(), entry.left(), defKey, entry.observedAt());
            GTClientCache.instance.addFluid(dimKey, ChunkPos.getX(entry.chunkPos()), ChunkPos.getZ(entry.chunkPos()), info);
        }
    }

    private void applyBedrockOres(ResourceKey<Level> dimKey) {
        if (bedrockEntries == null || bedrockEntries.isEmpty()) return;
        int maxId = GTRegistries.BEDROCK_ORE_DEFINITIONS.values().size();
        for (int i = 0; i < bedrockEntries.size(); i++) {
            var entry = bedrockEntries.get(i);
            int defId = entry.defId();
            if (defId < 0 || defId >= maxId) {
                GTCEu.LOGGER.warn("Skipping team bedrock ore entry with out-of-range definition id {}", defId);
                continue;
            }
            BedrockOreDefinition definition = GTRegistries.BEDROCK_ORE_DEFINITIONS.get(defId);
            if (definition == null) continue;
            ResourceLocation defKey = GTRegistries.BEDROCK_ORE_DEFINITIONS.getKey(definition);
            var ores = ProspectorMode.OreInfo.entriesOf(definition, defKey, entry.yield(), entry.left(), entry.observedAt());
            if (ores.length > 0) {
                GTClientCache.instance.addBedrockOre(dimKey, ChunkPos.getX(entry.chunkPos()), ChunkPos.getZ(entry.chunkPos()), ores);
            }
        }
    }
}
