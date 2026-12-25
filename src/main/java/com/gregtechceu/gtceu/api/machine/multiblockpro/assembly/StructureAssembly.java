package com.gregtechceu.gtceu.api.machine.multiblockpro.assembly;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.machine.multiblockpro.composition.StructureParameterKey;
import com.gregtechceu.gtceu.api.machine.multiblockpro.connection.StructureConnection;

import net.minecraft.core.BlockPos;

import com.gto.datasynclib.datastream.DataComponentKey;
import com.gto.datasynclib.datastream.DataComponentMap;
import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import it.unimi.dsi.fastutil.objects.Reference2IntMaps;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectMaps;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceSet;
import it.unimi.dsi.fastutil.objects.ReferenceSets;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 一次成型的全部结果：结构参数、尺寸、子机器与接口，以及匹配时记下的方块内容和部件；机器只从这里读成型信息。
 */
public final class StructureAssembly {

    public static final StructureAssembly EMPTY = new StructureAssembly(null, new Reference2IntOpenHashMap<>(), 0, 0, 0, 0, 0, List.of(), List.of(), List.of(), List.of(),
            new DataComponentMap(), ReferenceSets.emptySet());

    @Nullable
    private final StructureSelection selection;
    private final Reference2IntMap<StructureParameterKey> params;
    @Getter
    private final int optionalFormed;
    @Getter
    private final int optionalMissing;
    @Getter
    private final int width;
    @Getter
    private final int height;
    @Getter
    private final int depth;

    private final Reference2ObjectMap<StructureConnection, List<MetaMachine>> machines;
    private final Reference2ObjectMap<StructureConnection, List<BlockPos>> ports;
    private final DataComponentMap contents;
    private final ReferenceSet<IMultiPart> parts;

    public StructureAssembly(@Nullable StructureSelection selection, Reference2IntOpenHashMap<StructureParameterKey> params,
                             int optionalFormed, int optionalMissing, int width, int height, int depth,
                             List<StructureConnection> protocols, List<MetaMachine> machineList, List<StructureConnection> portProtocols, List<BlockPos> portList,
                             DataComponentMap contents, ReferenceSet<IMultiPart> parts) {
        this.selection = selection;
        this.params = params.isEmpty() ? Reference2IntMaps.emptyMap() : params.clone();
        this.optionalFormed = optionalFormed;
        this.optionalMissing = optionalMissing;
        this.width = width;
        this.height = height;
        this.depth = depth;
        this.machines = group(protocols, machineList);
        this.ports = group(portProtocols, portList);
        this.contents = contents;
        this.parts = parts;
    }

    @Nullable
    public StructureSelection selection() {
        return selection;
    }

    private static <T> Reference2ObjectMap<StructureConnection, List<T>> group(List<StructureConnection> protocols, List<T> values) {
        if (protocols.isEmpty()) return Reference2ObjectMaps.emptyMap();
        var lists = new Reference2ObjectOpenHashMap<StructureConnection, ArrayList<T>>();
        for (int i = 0; i < protocols.size(); i++) lists.computeIfAbsent(protocols.get(i), p -> new ArrayList<>()).add(values.get(i));
        var map = new Reference2ObjectOpenHashMap<StructureConnection, List<T>>(lists.size());
        for (var it = lists.reference2ObjectEntrySet().fastIterator(); it.hasNext();) {
            var entry = it.next();
            map.put(entry.getKey(), Collections.unmodifiableList(entry.getValue()));
        }
        return map;
    }

    public List<BlockPos> ports(StructureConnection protocol) {
        var list = ports.get(protocol);
        return list == null ? Collections.emptyList() : list;
    }

    public List<MetaMachine> machines(StructureConnection protocol) {
        var list = machines.get(protocol);
        return list == null ? Collections.emptyList() : list;
    }

    public int get(StructureParameterKey key) {
        return params.getInt(key);
    }

    public boolean has(StructureParameterKey key) {
        return params.getInt(key) > 0;
    }

    @Nullable
    public <T> T get(DataComponentKey<T> key) {
        return contents.getData(key);
    }

    public <T> T getOrDefault(DataComponentKey<T> key, T defaultValue) {
        return contents.getOrDefaultData(key, defaultValue);
    }

    public boolean contains(DataComponentKey<?> key) {
        return contents.containsKey(key);
    }

    public ReferenceSet<IMultiPart> getParts() {
        return parts;
    }

    @Override
    public String toString() {
        return "Assembly" + params + "+" + optionalFormed + "-" + optionalMissing;
    }
}
