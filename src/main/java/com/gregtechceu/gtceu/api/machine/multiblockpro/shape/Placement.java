package com.gregtechceu.gtceu.api.machine.multiblockpro.shape;

import net.minecraft.core.BlockPos;

import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;

public final class Placement {

    private static final Orientation.PlacementFactory<CompiledPiece, Placement> FACTORY = Placement::new;

    @Getter
    private final CompiledPiece piece;
    final int rot;
    final int ox;
    final int oy;
    final int oz;
    int wx, wy, wz;
    int e0x, e0y, e0z;
    int e1x, e1y, e1z;
    int e2x, e2y, e2z;
    @Getter
    @Setter
    private int tested;
    @Getter
    private final int minX, minY, minZ, maxX, maxY, maxZ;

    Placement(CompiledPiece piece, int rot, int ox, int oy, int oz) {
        this.piece = piece;
        this.rot = rot;
        this.ox = ox;
        this.oy = oy;
        this.oz = oz;
        int[] m = Orientation.ROT[rot];
        int[] b = piece.bounds;
        int ax = m[0] * b[0] + m[1] * b[1] + m[2] * b[2], bx = m[0] * b[3] + m[1] * b[4] + m[2] * b[5];
        int ay = m[3] * b[0] + m[4] * b[1] + m[5] * b[2], by = m[3] * b[3] + m[4] * b[4] + m[5] * b[5];
        int az = m[6] * b[0] + m[7] * b[1] + m[8] * b[2], bz = m[6] * b[3] + m[7] * b[4] + m[8] * b[5];
        this.minX = ox + Math.min(ax, bx);
        this.maxX = ox + Math.max(ax, bx);
        this.minY = oy + Math.min(ay, by);
        this.maxY = oy + Math.max(ay, by);
        this.minZ = oz + Math.min(az, bz);
        this.maxZ = oz + Math.max(az, bz);
    }

    public boolean intersects(Placement other) {
        return minX <= other.maxX && maxX >= other.minX && minY <= other.maxY && maxY >= other.minY && minZ <= other.maxZ && maxZ >= other.minZ;
    }

    public static Placement root(CompiledPiece root) {
        int c = root.controller;
        return new Placement(root, 0, -root.x(c), -root.y(c), -root.z(c));
    }

    @Nullable
    public Placement attach(StructureShape.Port hostPort, CompiledPiece child, StructureShape.Port childPort) {
        return Orientation.attach(rot, ox, oy, oz, hostPort, child, childPort, FACTORY);
    }

    public int relX(int cell) {
        int[] m = Orientation.ROT[rot];
        return ox + m[0] * piece.x(cell) + m[1] * piece.y(cell) + m[2] * piece.z(cell);
    }

    public int relY(int cell) {
        int[] m = Orientation.ROT[rot];
        return oy + m[3] * piece.x(cell) + m[4] * piece.y(cell) + m[5] * piece.z(cell);
    }

    public int relZ(int cell) {
        int[] m = Orientation.ROT[rot];
        return oz + m[6] * piece.x(cell) + m[7] * piece.y(cell) + m[8] * piece.z(cell);
    }

    public void toWorld(Orientation.Basis basis, int cx, int cy, int cz) {
        int[] w = basis.matrix;
        int[] m = Orientation.ROT[rot];
        wx = cx + ox * w[0] + oy * w[3] + oz * w[6];
        wy = cy + ox * w[1] + oy * w[4] + oz * w[7];
        wz = cz + ox * w[2] + oy * w[5] + oz * w[8];
        e0x = m[0] * w[0] + m[3] * w[3] + m[6] * w[6];
        e0y = m[0] * w[1] + m[3] * w[4] + m[6] * w[7];
        e0z = m[0] * w[2] + m[3] * w[5] + m[6] * w[8];
        e1x = m[1] * w[0] + m[4] * w[3] + m[7] * w[6];
        e1y = m[1] * w[1] + m[4] * w[4] + m[7] * w[7];
        e1z = m[1] * w[2] + m[4] * w[5] + m[7] * w[8];
        e2x = m[2] * w[0] + m[5] * w[3] + m[8] * w[6];
        e2y = m[2] * w[1] + m[5] * w[4] + m[8] * w[7];
        e2z = m[2] * w[2] + m[5] * w[5] + m[8] * w[8];
    }

    public BlockPos worldPos(int x, int y, int z) {
        return new BlockPos(wx + x * e0x + y * e1x + z * e2x, wy + x * e0y + y * e1y + z * e2y, wz + x * e0z + y * e1z + z * e2z);
    }

    public int worldX(int cell) {
        return wx + piece.x(cell) * e0x + piece.y(cell) * e1x + piece.z(cell) * e2x;
    }

    public int worldY(int cell) {
        return wy + piece.x(cell) * e0y + piece.y(cell) * e1y + piece.z(cell) * e2y;
    }

    public int worldZ(int cell) {
        return wz + piece.x(cell) * e0z + piece.y(cell) * e1z + piece.z(cell) * e2z;
    }
}
