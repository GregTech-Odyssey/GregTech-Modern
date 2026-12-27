package com.gregtechceu.gtceu.api.machine.multiblockpro.composition;

import java.util.Arrays;

public final class StructureSize {

    private final StructureParameterKey[] keys;
    private final int[] values;

    public StructureSize(StructureParameterKey[] keys, int[] values) {
        this.keys = keys;
        this.values = values;
    }

    public int get(StructureParameterKey key) {
        for (int i = 0; i < keys.length; i++) {
            if (keys[i] == key) return values[i];
        }
        throw new IllegalArgumentException("not measured: " + key);
    }

    public int size() {
        return keys.length;
    }

    public StructureParameterKey key(int index) {
        return keys[index];
    }

    public int value(int index) {
        return values[index];
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof StructureSize other && Arrays.equals(values, other.values);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(values);
    }

    @Override
    public String toString() {
        var sb = new StringBuilder("Size{");
        for (int i = 0; i < keys.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(keys[i]).append('=').append(values[i]);
        }
        return sb.append('}').toString();
    }
}
