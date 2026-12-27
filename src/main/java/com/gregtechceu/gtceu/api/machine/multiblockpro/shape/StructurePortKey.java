package com.gregtechceu.gtceu.api.machine.multiblockpro.shape;

public final class StructurePortKey {

    public static final StructurePortKey IN = new StructurePortKey("in");
    public static final StructurePortKey OUT = new StructurePortKey("out");

    private final String name;

    private StructurePortKey(String name) {
        this.name = name;
    }

    public static StructurePortKey of(String name) {
        return new StructurePortKey(name);
    }

    public String getName() {
        return name;
    }

    @Override
    public String toString() {
        return name;
    }
}
