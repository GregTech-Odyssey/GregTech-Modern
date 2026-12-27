package com.gregtechceu.gtceu.api.machine.multiblockpro.assembly;

import net.minecraft.core.Direction;

import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

public final class StructureSelection {

    private final Object schema;
    private final int[] values;
    private final Direction front;
    private final Direction up;
    private final boolean flip;

    public StructureSelection(Object schema, int[] values, int size, Direction front, Direction up, boolean flip) {
        this.schema = schema;
        this.values = Arrays.copyOf(values, size);
        this.front = front;
        this.up = up;
        this.flip = flip;
    }

    public boolean belongsTo(Object schema, int size) {
        return this.schema == schema && values.length == size;
    }

    public int[] values() {
        return values.clone();
    }

    public Direction front() {
        return front;
    }

    public Direction up() {
        return up;
    }

    public boolean flip() {
        return flip;
    }

    public boolean samePlacement(@Nullable StructureSelection other) {
        return other != null && schema == other.schema && front == other.front && up == other.up && flip == other.flip &&
                Arrays.equals(values, other.values);
    }
}
