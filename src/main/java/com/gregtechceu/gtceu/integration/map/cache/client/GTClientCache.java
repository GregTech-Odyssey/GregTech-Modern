package com.gregtechceu.gtceu.integration.map.cache.client;

import com.gregtechceu.gtceu.api.data.worldgen.ores.GeneratedVeinMetadata;
import com.gregtechceu.gtceu.api.gui.misc.ProspectorMode;
import com.gregtechceu.gtceu.integration.map.GenericMapRenderer;
import com.gregtechceu.gtceu.integration.map.GroupingMapRenderer;
import com.gregtechceu.gtceu.integration.map.cache.DimensionCache;
import com.gregtechceu.gtceu.integration.map.cache.GridCache;
import com.gregtechceu.gtceu.integration.map.cache.WorldCache;
import com.gregtechceu.gtceu.integration.map.cache.bedrockore.BedrockOreCache;
import com.gregtechceu.gtceu.integration.map.cache.fluid.FluidCache;
import com.gregtechceu.gtceu.integration.map.layer.builtin.OreRenderLayer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.Collection;

public class GTClientCache extends WorldCache implements IClientCache {

    public static final GTClientCache instance = new GTClientCache();

    private final FluidCache fluids = new FluidCache();
    private final BedrockOreCache bedrockOres = new BedrockOreCache();

    public void notifyNewVeins(GeneratedVeinMetadata... veins) {
        if (veins.length == 0) return;

        LocalPlayer player = Minecraft.getInstance().player;

        if (player == null) return;

        for (var vein : veins) {
            var name = OreRenderLayer.getName(vein);
            var material = OreRenderLayer.getMaterial(vein);

            if (material != null) {
                var center = vein.center();
                name.setStyle(name.getStyle().withColor(material.getMaterialRGB()).withHoverEvent(new HoverEvent(
                        HoverEvent.Action.SHOW_TEXT,
                        Component.literal("(%d, %d, %d)".formatted(center.getX(), center.getY(), center.getZ())))));
            }
            player.sendSystemMessage(Component.translatable("message.gtceu.new_veins.name", name));
        }
    }

    public void addFluid(ResourceKey<Level> dim, int chunkX, int chunkZ, ProspectorMode.FluidInfo fluid) {
        fluids.addFluid(dim, chunkX, chunkZ, fluid);
    }

    public void addBedrockOre(ResourceKey<Level> dim, int chunkX, int chunkZ, ProspectorMode.OreInfo[] ores) {
        bedrockOres.addBedrockOre(dim, chunkX, chunkZ, ores);
    }

    @Override
    public boolean addVein(ResourceKey<Level> dim, int gridX, int gridZ, GeneratedVeinMetadata vein) {
        return addVein(dim, gridX, gridZ, vein, true);
    }

    /** 静默合入队友共享或历史补发的普通矿脉：不发逐条聊天通知，保留已有本地条目的个人枯竭标记。 */
    public boolean addVeinSilent(ResourceKey<Level> dim, int gridX, int gridZ, GeneratedVeinMetadata vein) {
        return addVein(dim, gridX, gridZ, vein, false);
    }

    private boolean addVein(ResourceKey<Level> dim, int gridX, int gridZ, GeneratedVeinMetadata vein, boolean notify) {
        boolean added = super.addVein(dim, gridX, gridZ, vein);
        GenericMapRenderer renderer = GroupingMapRenderer.getInstance();
        if (renderer != null && (added || notify)) {
            renderer.addMarker(OreRenderLayer.getName(vein).getString(), dim, vein, OreRenderLayer.getId(vein));
        }
        if (added && notify) {
            notifyNewVeins(vein);
        }
        return added;
    }

    @Override
    public Collection<ResourceKey<Level>> getExistingDimensions(String prefix) {
        return cache.keySet();
    }

    @Override
    public CompoundTag saveDimFile(String prefix, ResourceKey<Level> dim) {
        if (!cache.containsKey(dim)) return null;
        return cache.get(dim).toNBT(true);
    }

    @Override
    public CompoundTag saveSingleFile(String name) {
        if (name.equals("fluids")) {
            return fluids.toNbt();
        } else if (name.equals("bedrock_ore_veins")) {
            return bedrockOres.toNbt();
        }
        return null;
    }

    @Override
    public void readDimFile(String prefix, ResourceKey<Level> dim, CompoundTag data) {
        if (!cache.containsKey(dim)) {
            cache.put(dim, new DimensionCache());
        }
        cache.get(dim).fromNBT(data, true);

        // FIXME janky hack mate
        GenericMapRenderer renderer = GroupingMapRenderer.getInstance();
        if (renderer != null) {
            for (GridCache grid : cache.get(dim).getCache().values()) {
                for (GeneratedVeinMetadata vein : grid.getVeins()) {
                    renderer.addMarker(OreRenderLayer.getName(vein).getString(), dim, vein, OreRenderLayer.getId(vein));
                }
            }
        }
    }

    @Override
    public void readSingleFile(String name, CompoundTag data) {
        // 同一世界回档后，只清除晚于当前游戏时间的观测时间，保留矿脉标记并允许队伍历史补发覆盖。
        long gameTime = Minecraft.getInstance().level.getGameTime();
        var entries = data.getList(name, Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.getCompound(i);
            if (entry.getLong("observedAt") > gameTime) entry.remove("observedAt");
        }
        if (name.equals("fluids")) {
            fluids.fromNbt(data);
        } else if (name.equals("bedrock_ore_veins")) {
            bedrockOres.fromNbt(data);
        }
    }

    @Override
    public void setupCacheFiles() {
        addDimFiles();
        addSingleFile("fluids");
        addSingleFile("bedrock_ore_veins");
    }

    @Override
    public void clear() {
        super.clear();
        fluids.clear();
        bedrockOres.clear();
    }
}
