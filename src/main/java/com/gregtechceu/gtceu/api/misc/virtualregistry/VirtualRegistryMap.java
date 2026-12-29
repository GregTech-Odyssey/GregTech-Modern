package com.gregtechceu.gtceu.api.misc.virtualregistry;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.util.INBTSerializable;

import com.gto.fastcollection.fastutil.OpenCacheHashSet;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class VirtualRegistryMap implements INBTSerializable<CompoundTag> {

    private final Map<EntryTypes<?>, Map<String, VirtualEntry>> registryMap = new ConcurrentHashMap<>();

    public VirtualRegistryMap() {}

    public VirtualRegistryMap(CompoundTag tag) {
        deserializeNBT(tag);
    }

    @SuppressWarnings("unchecked")
    public @Nullable <T extends VirtualEntry> T getEntry(EntryTypes<T> type, String name) {
        return (T) registryMap.getOrDefault(type, Collections.emptyMap()).get(name);
    }

    public void addEntry(String name, VirtualEntry entry) {
        registryMap.computeIfAbsent(entry.getType(), k -> new ConcurrentHashMap<>()).put(name, entry);
    }

    public boolean contains(EntryTypes<?> type, String name) {
        return registryMap.containsKey(type) && registryMap.get(type).containsKey(name);
    }

    String resolveChannelName(EntryTypes<?> type, String prefix, String color) {
        var entries = registryMap.get(type);
        var name = prefix + color;
        if (entries != null && entries.containsKey(name)) return name;

        var canonical = prefix + color.toUpperCase(Locale.ROOT);
        if (entries == null || entries.containsKey(canonical)) return canonical;

        // 仅在绑定时查找旧存档的混合大小写键。多个旧频道可能各有库存，保留原键并按固定顺序选取。
        String match = null;
        for (var key : entries.keySet()) {
            if (key.startsWith(prefix) && key.equalsIgnoreCase(canonical) && (match == null || key.compareTo(match) < 0)) {
                match = key;
            }
        }
        return match == null ? canonical : match;
    }

    public void deleteEntry(EntryTypes<?> type, String name) {
        Map<String, VirtualEntry> entries = registryMap.get(type);
        if (entries != null) {
            entries.remove(name);
            if (entries.isEmpty()) {
                registryMap.remove(type);
            }
        }
    }

    public void clear() {
        registryMap.clear();
    }

    public Set<String> getEntryNames(EntryTypes<?> type) {
        return new OpenCacheHashSet<>(registryMap.getOrDefault(type, Collections.emptyMap()).keySet());
    }

    @Override
    public @NotNull CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        for (Map.Entry<EntryTypes<?>, Map<String, VirtualEntry>> entry : registryMap.entrySet()) {
            CompoundTag entriesTag = new CompoundTag();
            for (Map.Entry<String, VirtualEntry> subEntry : entry.getValue().entrySet()) {
                entriesTag.put(subEntry.getKey(), subEntry.getValue().serializeNBT());
            }
            tag.put(entry.getKey().toString(), entriesTag);
        }
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        for (String entryTypeString : nbt.getAllKeys()) {
            EntryTypes<?> type = entryTypeString.contains(":") ?
                    EntryTypes.fromLocation(ResourceLocation.tryParse(entryTypeString)) :
                    EntryTypes.fromString(entryTypeString);

            if (type == null) continue;

            CompoundTag virtualEntries = nbt.getCompound(entryTypeString);
            for (String name : virtualEntries.getAllKeys()) {
                CompoundTag entryTag = virtualEntries.getCompound(name);
                addEntry(name, type.createInstance(entryTag));
            }
        }
    }
}
