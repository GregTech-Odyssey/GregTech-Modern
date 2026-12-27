package com.gregtechceu.gtceu.client.model;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.data.pack.GTDynamicPackContents;
import com.gregtechceu.gtceu.data.pack.GTDynamicResourcePack;

import com.lowdragmc.lowdraglib.client.model.ModelFactory;
import com.lowdragmc.lowdraglib.client.model.custommodel.Connections;
import com.lowdragmc.lowdraglib.client.model.custommodel.LDLMetadataSection;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceMetadata;

import com.mojang.blaze3d.platform.NativeImage;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Stitch LDLib's four corners before atlas upload, keeping a continuous UV domain per face. */
public final class FullFaceCtm {

    static final LDLMetadataSection.Serializer METADATA = new LDLMetadataSection.Serializer();
    // LDLib quadrant order: lower left, lower right, upper right, upper left.
    private static final int[] CORNERS = { 2, 3, 1, 0 };
    private static final int[] KEYS = keys();

    public record Atlas(GTDynamicPackContents sprites, GTDynamicPackContents companions, GTDynamicResourcePack pack,
                        Object2ObjectOpenHashMap<ResourceLocation, ResourceMetadata> metadata) {

        public Resource resource(ResourceLocation id, IoSupplier<InputStream> source) {
            var meta = metadata.get(id);
            return meta == null ? new Resource(pack, source) : new Resource(pack, source, () -> meta);
        }
    }

    private static volatile Map<ResourceLocation, Tiles> tiles = Map.of();
    private static volatile Atlas atlas;

    @Nullable
    public static Atlas atlas() {
        return atlas;
    }

    private record Tiles(boolean emissive, Int2ObjectOpenHashMap<ResourceLocation> names) {}

    private FullFaceCtm() {}

    static int key(int[] corners) {
        return corners[0] | corners[1] << 5 | corners[2] << 10 | corners[3] << 15;
    }

    // Four cardinal edges followed by their four diagonal neighbours. Only 47 distinct faces.
    static int[] keys() {
        var result = new IntOpenHashSet();
        int[] corners = new int[4];
        for (int mask = 0; mask < 256; mask++) {
            for (int q = 0; q < 4; q++) {
                int pos = CORNERS[q];
                int offset = pos / 2 * 4 + pos % 2;
                boolean vertical = (mask & (1 << (pos / 2))) != 0;
                boolean horizontal = (mask & (4 << (pos % 2))) != 0;
                boolean diagonal = (mask & (16 << q)) != 0;
                if (!vertical && !horizontal) corners[q] = 16 + pos;
                else if (vertical && horizontal && diagonal) corners[q] = offset;
                else corners[q] = offset + (vertical ? 2 : 0) + (horizontal ? 8 : 0);
            }
            result.add(key(corners));
        }
        return result.toIntArray();
    }

    private static boolean candidate(ResourceLocation file) {
        String path = file.getPath();
        if (!path.endsWith(".png") || path.endsWith("_s.png") || path.endsWith("_n.png") || path.contains("glass")) return false;
        return file.getNamespace().equals(GTCEu.MOD_ID) && (path.startsWith("textures/block/lamps/") ||
                path.startsWith("textures/block/casings/")) ||
                file.getNamespace().equals("gtocore") && path.startsWith("textures/block/coil/");
    }

    public static void reload(ResourceManager manager) {
        var sprites = new GTDynamicPackContents();
        var companions = new GTDynamicPackContents();
        var table = new Object2ObjectOpenHashMap<ResourceLocation, Tiles>();
        var inputs = manager.listResources("textures/block", FullFaceCtm::candidate);
        for (var entry : inputs.entrySet()) {
            ResourceLocation file = entry.getKey();
            try {
                var meta = entry.getValue().metadata().getSection(METADATA).orElse(null);
                if (meta == null || meta.connection == null) continue;
                var sheet = meta.connection.withPrefix("textures/").withSuffix(".png");
                var sprite = file.withPath(path -> path.substring(9, path.length() - 4));
                var names = new Int2ObjectOpenHashMap<ResourceLocation>(KEYS.length);
                String prefix = "block/full_ctm/" + sprite.getNamespace() + "/" + sprite.getPath() + "/";
                for (int k : KEYS) names.put(k, GTCEu.id(prefix + k));
                if (!compose(manager, file, sheet, names, sprites, "")) continue;
                table.put(sprite, new Tiles(meta.emissive, names));
                compose(manager, file, sheet, names, companions, "_n");
                compose(manager, file, sheet, names, companions, "_s");
            } catch (IOException e) {
                GTCEu.LOGGER.warn("Could not compose CTM sprites for {}", file, e);
            }
        }
        var next = new Atlas(sprites, companions, new GTDynamicResourcePack("GT Full Face", List.of()), new Object2ObjectOpenHashMap<>());
        MaterialCube.reload(manager, next);
        atlas = next;
        tiles = table;
        GTCEu.LOGGER.info("Prepared full-face CTM for {} sprites ({} variants each)", table.size(), KEYS.length);
    }

    private static boolean compose(ResourceManager manager, ResourceLocation file, ResourceLocation sheet,
                                   Int2ObjectOpenHashMap<ResourceLocation> names, GTDynamicPackContents output,
                                   String suffix) throws IOException {
        Resource base = manager.getResource(channel(file, suffix)).orElse(null);
        Resource connected = manager.getResource(channel(sheet, suffix)).orElse(null);
        if (base == null || connected == null || base.metadata().getSection(AnimationMetadataSection.SERIALIZER).isPresent() ||
                connected.metadata().getSection(AnimationMetadataSection.SERIALIZER).isPresent())
            return false;
        try (var a = base.open();
                var b = connected.open();
                var plain = NativeImage.read(a);
                var ctm = NativeImage.read(b)) {
            int size = plain.getWidth();
            // Bound atlas growth for HD packs and retain LDLib for nonstandard sheets.
            if (size > 64 || (size & 1) != 0 || plain.getHeight() != size ||
                    ctm.getWidth() != 2 * size || ctm.getHeight() != 2 * size)
                return false;
            int half = size / 2;
            try (var target = new NativeImage(size, size, false)) {
                for (int k : KEYS) {
                    for (int q = 0; q < 4; q++) {
                        int source = (k >> (5 * q)) & 31;
                        int columns = source < 16 ? 4 : 2;
                        int index = source & 15;
                        int dest = CORNERS[q];
                        (source < 16 ? ctm : plain).copyRect(target, index % columns * half, index / columns * half,
                                dest % 2 * half, dest / 2 * half, half, half, false, false);
                    }
                    output.addToData(names.get(k).withPrefix("textures/").withSuffix(suffix + ".png"), target.asByteArray());
                }
            }
        }
        return true;
    }

    private static ResourceLocation channel(ResourceLocation file, String suffix) {
        return suffix.isEmpty() ? file : file.withPath(path -> path.substring(0, path.length() - 4) + suffix + ".png");
    }

    @Nullable
    public static List<BakedQuad> bake(Connections connections, List<BakedQuad> quads) {
        var table = tiles;
        int k = key(connections.getSubmapIndices());
        List<BakedQuad> result = null;
        for (int i = 0; i < quads.size(); i++) {
            var quad = quads.get(i);
            var original = quad.getSprite();
            var variants = table.get(original.contents().name());
            if (variants == null) return null;
            var id = variants.names.get(k);
            if (id == null) return null;
            var sprite = ModelFactory.getBlockSprite(id);
            if (sprite == null || !sprite.contents().name().equals(id)) return null;
            int[] vertices = quad.getVertices().clone();
            int stride = vertices.length / 4;
            for (int v = 0; v < vertices.length; v += stride) {
                vertices[v + 4] = Float.floatToRawIntBits(sprite.getU(original.getUOffset(Float.intBitsToFloat(vertices[v + 4]))));
                vertices[v + 5] = Float.floatToRawIntBits(sprite.getV(original.getVOffset(Float.intBitsToFloat(vertices[v + 5]))));
                if (variants.emissive) vertices[v + 6] = LightTexture.FULL_BRIGHT;
            }
            if (result == null) result = new ArrayList<>(quads.size());
            result.add(new BakedQuad(vertices, quad.getTintIndex(), quad.getDirection(), sprite, quad.isShade(), quad.hasAmbientOcclusion()));
        }
        return result;
    }
}
