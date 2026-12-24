package com.gregtechceu.gtceu.api.machine.multiblockpro.shape;

import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;

import net.minecraft.core.Direction;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class Orientation {

    static final int UP = RelativeDirection.UP.ordinal();
    static final int DOWN = RelativeDirection.DOWN.ordinal();
    static final int LEFT = RelativeDirection.LEFT.ordinal();
    static final int RIGHT = RelativeDirection.RIGHT.ordinal();
    static final int FRONT = RelativeDirection.FRONT.ordinal();
    static final int BACK = RelativeDirection.BACK.ordinal();

    static final int[][] VEC = new int[6][];
    static final int[] OPPOSITE = new int[6];
    static final int[][] ROT;
    static final int[][] ROT_DIR;

    private static final byte[] ALIGN = new byte[6 * 6 * 6 * 6];
    private static final Basis[] WORLD = new Basis[6 * 6 * 2];

    static {
        VEC[UP] = new int[] { 0, 1, 0 };
        VEC[DOWN] = new int[] { 0, -1, 0 };
        VEC[LEFT] = new int[] { -1, 0, 0 };
        VEC[RIGHT] = new int[] { 1, 0, 0 };
        VEC[FRONT] = new int[] { 0, 0, -1 };
        VEC[BACK] = new int[] { 0, 0, 1 };
        for (var dir : RelativeDirection.values()) {
            OPPOSITE[dir.ordinal()] = dir.getOpposite().ordinal();
        }
        List<int[]> rotations = new ArrayList<>(24);
        rotations.add(new int[] { 1, 0, 0, 0, 1, 0, 0, 0, 1 });
        int[][] permutations = { { 0, 1, 2 }, { 0, 2, 1 }, { 1, 0, 2 }, { 1, 2, 0 }, { 2, 0, 1 }, { 2, 1, 0 } };
        int[] parities = { 1, -1, -1, 1, 1, -1 };
        for (int p = 0; p < permutations.length; p++) {
            for (int signs = 0; signs < 8; signs++) {
                int[] m = new int[9];
                int product = parities[p];
                for (int row = 0; row < 3; row++) {
                    int sign = (signs >> row & 1) == 0 ? 1 : -1;
                    m[row * 3 + permutations[p][row]] = sign;
                    product *= sign;
                }
                if (product == 1 && !Arrays.equals(m, rotations.getFirst())) rotations.add(m);
            }
        }
        ROT = rotations.toArray(int[][]::new);
        ROT_DIR = new int[ROT.length][6];
        Arrays.fill(ALIGN, (byte) -1);
        for (int r = 0; r < ROT.length; r++) {
            for (int d = 0; d < 6; d++) {
                ROT_DIR[r][d] = dirOf(apply(ROT[r], VEC[d]));
            }
        }
        for (int r = ROT.length - 1; r >= 0; r--) {
            for (int facing = 0; facing < 6; facing++) {
                for (int up = 0; up < 6; up++) {
                    if (up == facing || up == OPPOSITE[facing]) continue;
                    ALIGN[index(facing, up, ROT_DIR[r][facing], ROT_DIR[r][up])] = (byte) r;
                }
            }
        }
        for (var facing : Direction.values()) {
            for (var up : Direction.values()) {
                for (int flip = 0; flip < 2; flip++) {
                    WORLD[(facing.ordinal() * 6 + up.ordinal()) * 2 + flip] = new Basis(basis(facing, up, flip == 1));
                }
            }
        }
    }

    private Orientation() {}

    private static int index(int facing, int up, int targetFacing, int targetUp) {
        return ((facing * 6 + up) * 6 + targetFacing) * 6 + targetUp;
    }

    private static int[] apply(int[] m, int[] v) {
        return new int[] {
                m[0] * v[0] + m[1] * v[1] + m[2] * v[2],
                m[3] * v[0] + m[4] * v[1] + m[5] * v[2],
                m[6] * v[0] + m[7] * v[1] + m[8] * v[2] };
    }

    private static int dirOf(int[] v) {
        for (int d = 0; d < 6; d++) {
            if (Arrays.equals(VEC[d], v)) return d;
        }
        throw new IllegalStateException();
    }

    static int align(int facing, int up, int targetFacing, int targetUp) {
        return ALIGN[index(facing, up, targetFacing, targetUp)];
    }

    @FunctionalInterface
    public interface PlacementFactory<P, T> {

        T create(P piece, int rotation, int x, int y, int z);
    }

    @Nullable
    public static <P, T> T attach(int rotation, int x, int y, int z, StructureShape.Port hostPort,
                                  P child, StructureShape.Port childPort, PlacementFactory<P, T> factory) {
        int[] directions = ROT_DIR[rotation];
        int facing = directions[hostPort.facing()];
        int childRotation = align(childPort.facing(), childPort.up(), OPPOSITE[facing], directions[hostPort.up()]);
        if (childRotation < 0) return null;

        int[] host = ROT[rotation];
        int[] step = VEC[facing];
        int[] target = ROT[childRotation];
        return factory.create(child, childRotation,
                x + portOffset(host, 0, hostPort) + step[0] - portOffset(target, 0, childPort),
                y + portOffset(host, 3, hostPort) + step[1] - portOffset(target, 3, childPort),
                z + portOffset(host, 6, hostPort) + step[2] - portOffset(target, 6, childPort));
    }

    private static int portOffset(int[] rotation, int row, StructureShape.Port port) {
        return rotation[row] * port.x() + rotation[row + 1] * port.y() + rotation[row + 2] * port.z();
    }

    static int upFor(int facing) {
        return facing == UP || facing == DOWN ? FRONT : UP;
    }

    public static Basis world(Direction facing, Direction up, boolean flip) {
        return WORLD[(facing.ordinal() * 6 + up.ordinal()) * 2 + (flip ? 1 : 0)];
    }

    public static int vector(int direction, int axis) {
        return VEC[direction][axis];
    }

    public static int rotate(int rotation, int axis, int x, int y, int z) {
        var matrix = ROT[rotation];
        int row = axis * 3;
        return matrix[row] * x + matrix[row + 1] * y + matrix[row + 2] * z;
    }

    public static final class Basis {

        final int[] matrix;

        private Basis(int[] matrix) {
            this.matrix = matrix;
        }

        public int coefficient(int index) {
            return matrix[index];
        }
    }

    private static int[] basis(Direction facing, Direction up, boolean flip) {
        int[] basis = new int[9];
        unit(RelativeDirection.RIGHT, facing, up, flip, basis, 0);
        unit(RelativeDirection.UP, facing, up, flip, basis, 3);
        unit(RelativeDirection.BACK, facing, up, flip, basis, 6);
        assert consistent(basis, facing, up, flip);
        return basis;
    }

    private static void unit(RelativeDirection dir, Direction facing, Direction up, boolean flip, int[] out, int offset) {
        int[] c1 = new int[3];
        int ordinal = facing.ordinal();
        boolean down = ordinal == 0;
        if (down || ordinal == 1) {
            axis(dir.getActualOrdinal(down ? up.ordinal() : up.getOpposite().ordinal()), c1);
            int xOffset = up.getStepX();
            int tmp;
            if (xOffset == 0) {
                tmp = c1[2];
                int zOffset = up.getStepZ();
                c1[2] = zOffset > 0 ? c1[1] : -c1[1];
                c1[1] = zOffset > 0 ? -tmp : tmp;
            } else {
                tmp = c1[0];
                c1[0] = xOffset > 0 ? c1[1] : -c1[1];
                c1[1] = xOffset > 0 ? -tmp : tmp;
            }
            if (flip) {
                if (up == Direction.NORTH || up == Direction.SOUTH) {
                    c1[0] = -c1[0];
                } else {
                    c1[2] = -c1[2];
                }
            }
        } else {
            axis(dir.getActualOrdinal(ordinal), c1);
            boolean east = up == Direction.EAST;
            if (east || up == Direction.WEST) {
                var side = east ? facing.getClockWise() : facing.getClockWise().getOpposite();
                int xOffset = side.getStepX();
                int tmp;
                if (xOffset == 0) {
                    tmp = c1[2];
                    int zOffset = side.getStepZ();
                    c1[2] = zOffset > 0 ? -c1[1] : c1[1];
                    c1[1] = zOffset > 0 ? tmp : -tmp;
                } else {
                    tmp = c1[0];
                    c1[0] = xOffset > 0 ? -c1[1] : c1[1];
                    c1[1] = xOffset > 0 ? tmp : -tmp;
                }
            } else if (up == Direction.SOUTH) {
                c1[1] = -c1[1];
                if (facing.getStepX() == 0) {
                    c1[0] = -c1[0];
                } else {
                    c1[2] = -c1[2];
                }
            }
            if (flip) {
                if (up == Direction.NORTH || up == Direction.SOUTH) {
                    if (ordinal == 2 || ordinal == 3) {
                        c1[0] = -c1[0];
                    } else {
                        c1[2] = -c1[2];
                    }
                } else {
                    c1[1] = -c1[1];
                }
            }
        }
        System.arraycopy(c1, 0, out, offset, 3);
    }

    private static void axis(int worldOrdinal, int[] c1) {
        switch (worldOrdinal) {
            case 1 -> c1[1] = 1;
            case 0 -> c1[1] = -1;
            case 4 -> c1[0] = -1;
            case 5 -> c1[0] = 1;
            case 2 -> c1[2] = -1;
            case 3 -> c1[2] = 1;
        }
    }

    private static boolean consistent(int[] basis, Direction facing, Direction up, boolean flip) {
        int[] check = new int[9];
        unit(RelativeDirection.LEFT, facing, up, flip, check, 0);
        unit(RelativeDirection.DOWN, facing, up, flip, check, 3);
        unit(RelativeDirection.FRONT, facing, up, flip, check, 6);
        for (int i = 0; i < 9; i++) {
            if (check[i] != -basis[i]) return false;
        }
        return true;
    }
}
