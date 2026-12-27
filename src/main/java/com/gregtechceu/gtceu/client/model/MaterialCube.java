package com.gregtechceu.gtceu.client.model;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.block.MaterialBlock;
import com.gregtechceu.gtceu.api.block.OreBlock;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconType;
import com.gregtechceu.gtceu.data.pack.GTDynamicResourcePack;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.models.model.DelegatedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.util.GsonHelper;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.blaze3d.platform.NativeImage;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.IntUnaryOperator;

final class MaterialCube {

    private static final Object2ObjectOpenHashMap<ResourceLocation, ResourceLocation> ORIGINALS = new Object2ObjectOpenHashMap<>();

    private MaterialCube() {}

    // Alpha on a metal highlight is paint coverage, not transmission through the cube.
    static void reload(ResourceManager manager, FullFaceCtm.Atlas atlas) {
        // The dynamic pack survives F3+T. Restore only our own replacements.
        ORIGINALS.forEach((id, parent) -> GTDynamicResourcePack.addBlockModel(id, new DelegatedModel(parent)));
        ORIGINALS.clear();
        var templates = new Object2ObjectOpenHashMap<ResourceLocation, List<MaterialLayer>>();
        var images = new Object2ObjectOpenHashMap<ResourceLocation, Layer>();
        var sharedModels = new Object2ObjectOpenHashMap<ResourceLocation, JsonObject>();
        int count = 0;
        for (var block : BuiltInRegistries.BLOCK) {
            if (!(block instanceof MaterialBlock material) || block instanceof OreBlock) continue;
            if (preserveTransparency(material)) continue;
            var id = BuiltInRegistries.BLOCK.getKey(block).withPrefix("block/");
            var source = atlas.pack().getResource(PackType.CLIENT_RESOURCES, GTDynamicResourcePack.getModelLocation(id));
            if (source == null) continue;
            ResourceLocation parent;
            try (var reader = new InputStreamReader(source.get(), StandardCharsets.UTF_8)) {
                var delegate = GsonHelper.parse(reader);
                if (delegate.size() != 1 || !GsonHelper.isStringValue(delegate, "parent")) continue;
                parent = ResourceLocation.tryParse(delegate.get("parent").getAsString());
                if (parent == null) continue;
            } catch (IOException | JsonParseException e) {
                GTCEu.LOGGER.warn("Could not read material model {}", id, e);
                continue;
            }
            try {
                var layers = templates.get(parent);
                if (layers == null) {
                    layers = MaterialLayer.read(manager, parent);
                    templates.put(parent, layers);
                }
                if (layers.isEmpty()) continue;
                int[] colors = colors(layers, material.material::getLayerARGB);
                if (colors == null) continue;
                // Shared tints stay live in both block and item models.
                boolean shared = colors.length == 0;
                var key = shared ? parent : id;
                var sprite = GTCEu.id("block/full_ctm/material/" + key.getNamespace() + "/" + key.getPath());
                var model = shared ? sharedModels.get(parent) : null;
                if (model == null) {
                    model = compose(manager, atlas, sprite, layers, colors, images);
                    if (model == null) continue;
                    if (shared) sharedModels.put(parent, model);
                }
                ORIGINALS.put(id, parent);
                var baked = model;
                GTDynamicResourcePack.addBlockModel(id, () -> baked);
                count++;
            } catch (IOException | JsonParseException e) {
                GTCEu.LOGGER.warn("Could not compose material cube {}", id, e);
            }
        }
        GTCEu.LOGGER.info("Prepared {} solid or cutout material models", count);
    }

    private static boolean preserveTransparency(MaterialBlock block) {
        // Some ceramic blanks use a glass icon set but the solid raw ore model.
        if (block.isGlass && block.tagPrefix.materialIconType() != MaterialIconType.rawOreBlock) return true;
        var icon = block.material.getMaterialIconSet();
        var renderType = icon.renderType();
        if (renderType == null) renderType = block.tagPrefix.blockProperties().renderType();
        if (renderType != null && renderType.get().get() == RenderType.translucent()) return true;
        // GTO's translucent icon sets animate alpha through 255. One sample at reload is insufficient.
        for (var set = icon; set != null; set = set.parentIconset) {
            if (set.name.equals("translucent") || set.name.endsWith("_translucent")) return true;
        }
        return false;
    }

    @Nullable
    static int[] colors(List<MaterialLayer> layers, IntUnaryOperator color) {
        var colors = new int[layers.size()];
        boolean shared = true;
        for (int i = 0; i < colors.length; i++) {
            int tint = layers.get(i).tint();
            colors[i] = tint < 0 ? -1 : color.applyAsInt(tint);
            // Explicit transparency is distinct from the opacity of a highlight texture.
            if (colors[i] >>> 24 != 255) return null;
            if (tint < 0 || colors[i] != colors[0]) shared = false;
        }
        return shared ? new int[0] : colors;
    }

    private record Layer(int size, int[] pixels, @Nullable ResourceMetadata animation) {}

    @Nullable
    private static JsonObject compose(ResourceManager manager, FullFaceCtm.Atlas atlas, ResourceLocation sprite,
                                      List<MaterialLayer> layers, int[] colors, Object2ObjectOpenHashMap<ResourceLocation, Layer> images) throws IOException {
        // Keep the original model when layers require independent UVs, alpha or animation.
        var sources = new Layer[layers.size()];
        int size = 0;
        int height = 0;
        ResourceMetadata animation = null;
        for (int i = 0; i < sources.length; i++) {
            var id = layers.get(i).texture();
            var layer = images.get(id);
            if (layer == null) {
                layer = read(manager, id);
                if (layer == null) return null;
                images.put(id, layer);
            }
            if (i == 0) size = height = layer.size;
            if (layer.size != size) return null;
            // Only one timeline can drive a baked sprite. Repeat static layers for every frame.
            if (layer.animation != null) {
                if (animation != null) return null;
                animation = layer.animation;
                height = layer.pixels.length / size;
            }
            sources[i] = layer;
        }

        var file = sprite.withPrefix("textures/").withSuffix(".png");
        boolean cutout = false;
        try (var image = new NativeImage(size, height, false)) {
            for (int i = 0; i < size * height; i++) {
                int base = sources[0].pixels[i % sources[0].pixels.length];
                int alpha = base >>> 24;
                if (alpha != 255 && alpha != 0) return null;
                if (alpha == 0) cutout = true;
                int result = blend(0, base, colors.length == 0 ? -1 : colors[0]);
                for (int j = 1; j < sources.length; j++) {
                    var pixels = sources[j].pixels;
                    int overlay = pixels[i % pixels.length];
                    if (alpha == 0 && overlay >>> 24 != 0) return null;
                    result = blend(result, overlay, colors.length == 0 ? -1 : colors[j]);
                }
                image.setPixelRGBA(i % size, i / size, alpha == 0 ? 0 : result);
            }
            atlas.sprites().addToData(file, image.asByteArray());
        }
        if (animation != null) atlas.metadata().put(file, animation);
        for (String suffix : List.of("_n.png", "_s.png")) {
            var map = manager.getResource(layers.get(0).texture().withPrefix("textures/").withSuffix(suffix)).orElse(null);
            if (map == null) continue;
            var channel = sprite.withPrefix("textures/").withSuffix(suffix);
            atlas.companions().addToData(channel, map::open);
            atlas.metadata().put(channel, map.metadata());
        }
        var model = new JsonObject();
        model.addProperty("parent", colors.length == 0 ? "gtceu:block/cube/tinted/all_0" : "minecraft:block/cube_all");
        model.addProperty("render_type", cutout ? "cutout" : "solid");
        var textures = new JsonObject();
        textures.addProperty("all", sprite.toString());
        model.add("textures", textures);
        return model;
    }

    @Nullable
    private static Layer read(ResourceManager manager, ResourceLocation sprite) throws IOException {
        var file = manager.getResource(sprite.withPrefix("textures/").withSuffix(".png")).orElse(null);
        if (file == null || file.metadata().getSection(FullFaceCtm.METADATA).isPresent()) return null;
        var animation = file.metadata().getSection(AnimationMetadataSection.SERIALIZER).orElse(null);
        try (var stream = file.open(); var image = NativeImage.read(stream)) {
            int size = image.getWidth();
            int height = image.getHeight();
            if (size > 64 || height % size != 0 || height > 64 * size) return null;
            if (animation == null && height != size) return null;
            if (animation != null) {
                var frame = animation.calculateFrameSize(size, height);
                if (frame.width() != size || frame.height() != size) return null;
            }
            var pixels = new int[size * height];
            for (int i = 0; i < pixels.length; i++) pixels[i] = image.getPixelRGBA(i % size, i / size);
            return new Layer(size, pixels, animation == null ? null : file.metadata());
        }
    }

    private static int blend(int base, int source, int tint) {
        int alpha = source >>> 24;
        int result = 0xff000000;
        // NativeImage is ABGR, material tints are ARGB.
        for (int shift = 0; shift <= 16; shift += 8) {
            int color = ((source >>> shift & 255) * (tint >>> (16 - shift) & 255) + 127) / 255;
            result |= ((color * alpha + (base >>> shift & 255) * (255 - alpha) + 127) / 255) << shift;
        }
        return result;
    }
}
