package com.gregtechceu.gtceu.integration.map.team;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;

import com.gto.datasynclib.util.ByteBufCodecExtends;
import io.netty.buffer.ByteBufUtil;
import org.jetbrains.annotations.Nullable;

/**
 * 队伍探矿同步包的紧凑流式编解码与精确字节估算工具。
 */
public final class TeamProspectingBatchCodec {

    public static final byte TYPE_ORE_VEIN = 0;
    public static final byte TYPE_BEDROCK_FLUID = 1;
    public static final byte TYPE_BEDROCK_ORE = 2;
    public static final int MAX_ENTRIES_PER_PACKET = 2048;

    private TeamProspectingBatchCodec() {}

    public record OreWireEntry(int defId, long originChunk, long center, @Nullable ResourceLocation customId) {}

    public record BedrockWireEntry(long chunkPos, int defId, int yield, int left, long observedAt) {}

    public static void writeZigZagVarInt(FriendlyByteBuf buf, int value) {
        buf.writeVarInt((value << 1) ^ (value >> 31));
    }

    public static int readZigZagVarInt(FriendlyByteBuf buf) {
        int raw = buf.readVarInt();
        return (raw >>> 1) ^ -(raw & 1);
    }

    public static int varIntSize(int value) {
        int v = value;
        int bytes = 1;
        while ((v & ~0x7F) != 0) {
            bytes++;
            v >>>= 7;
        }
        return bytes;
    }

    public static int zigZagVarIntSize(int value) {
        return varIntSize((value << 1) ^ (value >> 31));
    }

    public static int utfSize(String value) {
        int utfBytes = ByteBufUtil.utf8Bytes(value);
        return varIntSize(utfBytes) + utfBytes;
    }

    public static int resourceLocationSize(ResourceLocation location) {
        return utfSize(location.getNamespace()) + utfSize(location.getPath());
    }

    /** 批次包头字节数：维度 RL + 资源类型 1B + 条目数 VarInt（按最大 5B 预留）。 */
    public static int headerSize(ResourceLocation dimension) {
        return resourceLocationSize(dimension) + 1 + 5;
    }

    public static int oreEntrySize(OreWireEntry entry) {
        int cx = BlockPos.getX(entry.center());
        int cy = BlockPos.getY(entry.center());
        int cz = BlockPos.getZ(entry.center());
        int dx = ChunkPos.getX(entry.originChunk()) - (cx >> 4);
        int dz = ChunkPos.getZ(entry.originChunk()) - (cz >> 4);
        int size = varIntSize(entry.defId()) + zigZagVarIntSize(cx) + zigZagVarIntSize(cy) + zigZagVarIntSize(cz) + zigZagVarIntSize(dx) + zigZagVarIntSize(dz) + 1;
        if (entry.customId() != null) {
            size += resourceLocationSize(entry.customId());
        }
        return size;
    }

    public static int bedrockEntrySize(BedrockWireEntry entry) {
        return zigZagVarIntSize(ChunkPos.getX(entry.chunkPos())) + zigZagVarIntSize(ChunkPos.getZ(entry.chunkPos())) + varIntSize(entry.defId()) + varIntSize(entry.yield()) + varIntSize(entry.left()) + Long.BYTES;
    }

    public static void writeOreEntry(FriendlyByteBuf buf, OreWireEntry entry) {
        buf.writeVarInt(entry.defId());
        int cx = BlockPos.getX(entry.center());
        int cy = BlockPos.getY(entry.center());
        int cz = BlockPos.getZ(entry.center());
        writeZigZagVarInt(buf, cx);
        writeZigZagVarInt(buf, cy);
        writeZigZagVarInt(buf, cz);
        writeZigZagVarInt(buf, ChunkPos.getX(entry.originChunk()) - (cx >> 4));
        writeZigZagVarInt(buf, ChunkPos.getZ(entry.originChunk()) - (cz >> 4));
        if (entry.customId() != null) {
            buf.writeBoolean(true);
            ByteBufCodecExtends.RESOURCE_LOCATION_CODEC.encode(buf, entry.customId());
        } else {
            buf.writeBoolean(false);
        }
    }

    public static OreWireEntry readOreEntry(FriendlyByteBuf buf) {
        int defId = buf.readVarInt();
        int cx = readZigZagVarInt(buf);
        int cy = readZigZagVarInt(buf);
        int cz = readZigZagVarInt(buf);
        int ox = readZigZagVarInt(buf) + (cx >> 4);
        int oz = readZigZagVarInt(buf) + (cz >> 4);
        ResourceLocation customId = buf.readBoolean() ? ByteBufCodecExtends.RESOURCE_LOCATION_CODEC.decode(buf) : null;
        return new OreWireEntry(defId, ChunkPos.asLong(ox, oz), BlockPos.asLong(cx, cy, cz), customId);
    }

    public static void writeBedrockEntry(FriendlyByteBuf buf, BedrockWireEntry entry) {
        writeZigZagVarInt(buf, ChunkPos.getX(entry.chunkPos()));
        writeZigZagVarInt(buf, ChunkPos.getZ(entry.chunkPos()));
        buf.writeVarInt(entry.defId());
        buf.writeVarInt(entry.yield());
        buf.writeVarInt(entry.left());
        buf.writeLong(entry.observedAt());
    }

    public static BedrockWireEntry readBedrockEntry(FriendlyByteBuf buf) {
        int chunkX = readZigZagVarInt(buf);
        int chunkZ = readZigZagVarInt(buf);
        int defId = buf.readVarInt();
        int yield = buf.readVarInt();
        int left = buf.readVarInt();
        return new BedrockWireEntry(ChunkPos.asLong(chunkX, chunkZ), defId, yield, left, buf.readLong());
    }
}
