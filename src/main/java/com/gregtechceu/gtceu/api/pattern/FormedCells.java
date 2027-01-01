package com.gregtechceu.gtceu.api.pattern;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

import it.unimi.dsi.fastutil.longs.LongCollection;
import it.unimi.dsi.fastutil.longs.LongConsumer;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

public final class FormedCells {

    public static final FormedCells EMPTY = new FormedCells(0, 0, 0, 0, 0, 0, 0, 0, null, null);
    // 区块 Z 来自 BlockPos 的 26 位坐标，绝不会等于 Integer.MIN_VALUE。
    static final long NO_CHUNK = Long.MIN_VALUE;

    private final int minX, minY, minZ;
    private final int sizeX, sizeY, sizeZ;
    private final int bitsY, bitsZ;
    private final long[] bits;
    private final int[] packed;

    private FormedCells(int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ, int bitsY, int bitsZ, long[] bits, int[] packed) {
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.bitsY = bitsY;
        this.bitsZ = bitsZ;
        this.bits = bits;
        this.packed = packed;
    }

    @Nullable
    public static FormedCells of(LongCollection positions) {
        if (positions.isEmpty()) return EMPTY;
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (var it = positions.iterator(); it.hasNext();) {
            long pos = it.nextLong();
            int x = BlockPos.getX(pos), y = BlockPos.getY(pos), z = BlockPos.getZ(pos);
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
            maxZ = Math.max(maxZ, z);
        }
        int sizeX = maxX - minX + 1, sizeY = maxY - minY + 1, sizeZ = maxZ - minZ + 1;
        int bitsX = bitsFor(sizeX), bitsY = bitsFor(sizeY), bitsZ = bitsFor(sizeZ);
        long volume = (long) sizeX * sizeY * sizeZ;
        long bitsetWords = (volume + 63) >>> 6;
        boolean packable = bitsX + bitsY + bitsZ <= 31;
        if (volume <= Integer.MAX_VALUE && (!packable || bitsetWords * 2 <= positions.size())) {
            var words = new long[(int) bitsetWords];
            for (var it = positions.iterator(); it.hasNext();) {
                long pos = it.nextLong();
                long index = ((long) (BlockPos.getX(pos) - minX) * sizeY + (BlockPos.getY(pos) - minY)) * sizeZ + (BlockPos.getZ(pos) - minZ);
                words[(int) (index >>> 6)] |= 1L << index;
            }
            return new FormedCells(minX, minY, minZ, sizeX, sizeY, sizeZ, bitsY, bitsZ, words, null);
        }
        if (!packable) return null;
        var array = new int[positions.size()];
        int i = 0;
        for (var it = positions.iterator(); it.hasNext();) {
            long pos = it.nextLong();
            array[i++] = pack(BlockPos.getX(pos) - minX, BlockPos.getY(pos) - minY, BlockPos.getZ(pos) - minZ, bitsY, bitsZ);
        }
        Arrays.sort(array);
        return new FormedCells(minX, minY, minZ, sizeX, sizeY, sizeZ, bitsY, bitsZ, null, array);
    }

    private static int bitsFor(int size) {
        return size <= 1 ? 1 : 32 - Integer.numberOfLeadingZeros(size - 1);
    }

    private static int pack(int x, int y, int z, int bitsY, int bitsZ) {
        return (x << (bitsY + bitsZ)) | (y << bitsZ) | z;
    }

    public boolean contains(long pos) {
        if (sizeX == 0) return false;
        int x = BlockPos.getX(pos) - minX;
        int y = BlockPos.getY(pos) - minY;
        int z = BlockPos.getZ(pos) - minZ;
        if (x < 0 || y < 0 || z < 0 || x >= sizeX || y >= sizeY || z >= sizeZ) return false;
        if (bits != null) {
            long index = ((long) x * sizeY + y) * sizeZ + z;
            return (bits[(int) (index >>> 6)] & (1L << index)) != 0;
        }
        return Arrays.binarySearch(packed, pack(x, y, z, bitsY, bitsZ)) >= 0;
    }

    public void forEach(LongConsumer consumer) {
        if (sizeX == 0) return;
        if (bits != null) {
            for (int word = 0; word < bits.length; word++) {
                long value = bits[word];
                while (value != 0) {
                    int bit = Long.numberOfTrailingZeros(value);
                    value &= value - 1;
                    long index = ((long) word << 6) + bit;
                    int z = (int) (index % sizeZ);
                    long rest = index / sizeZ;
                    int y = (int) (rest % sizeY);
                    int x = (int) (rest / sizeY);
                    consumer.accept(BlockPos.asLong(x + minX, y + minY, z + minZ));
                }
            }
            return;
        }
        int maskY = (1 << bitsY) - 1, maskZ = (1 << bitsZ) - 1;
        for (int value : packed) {
            consumer.accept(BlockPos.asLong((value >>> (bitsY + bitsZ)) + minX, ((value >>> bitsZ) & maskY) + minY, (value & maskZ) + minZ));
        }
    }

    public int size() {
        if (sizeX == 0) return 0;
        if (packed != null) return packed.length;
        int count = 0;
        for (long word : bits) count += Long.bitCount(word);
        return count;
    }

    long singleChunk() {
        if (sizeX == 0 || (minX & 15) + sizeX > 16 || (minZ & 15) + sizeZ > 16) return NO_CHUNK;
        return ChunkPos.asLong(minX >> 4, minZ >> 4);
    }

    void forEachChunk(LongConsumer consumer) {
        if (sizeX == 0) return;
        if (packed != null) {
            int maskZ = (1 << bitsZ) - 1;
            long previous = NO_CHUNK;
            for (int value : packed) {
                int x = minX + (value >>> (bitsY + bitsZ));
                int z = minZ + (value & maskZ);
                long chunk = ChunkPos.asLong(x >> 4, z >> 4);
                if (chunk != previous) consumer.accept(chunk);
                previous = chunk;
            }
            return;
        }
        // 按区块检查位图，找到首个占用的格子即可。不能把空心结构的空白区块也登记进去。
        int x1 = (minX + sizeX - 1) >> 4, z1 = (minZ + sizeZ - 1) >> 4;
        for (int x = minX >> 4; x <= x1; x++) {
            for (int z = minZ >> 4; z <= z1; z++) {
                if (intersects((x << 4) - minX, (z << 4) - minZ)) consumer.accept(ChunkPos.asLong(x, z));
            }
        }
    }

    private boolean intersects(int x, int z) {
        int startZ = Math.max(0, z);
        int length = Math.min(sizeZ, z + 16) - startZ;
        long mask = (1L << length) - 1;
        int first = Math.max(0, x) * sizeY;
        int end = Math.min(sizeX, x + 16) * sizeY;
        for (int row = first; row < end; row++) {
            int index = row * sizeZ + startZ;
            int word = index >>> 6;
            int offset = index & 63;
            if ((bits[word] & (mask << offset)) != 0) return true;
            if (offset + length > 64 && (bits[word + 1] & (mask >>> (64 - offset))) != 0) return true;
        }
        return false;
    }

    public int getWidth() {
        return sizeX;
    }

    public int getHeight() {
        return sizeY;
    }

    public int getDepth() {
        return sizeZ;
    }
}
