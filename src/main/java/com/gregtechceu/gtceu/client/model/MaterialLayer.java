package com.gregtechceu.gtceu.client.model;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.util.GsonHelper;

import com.google.gson.JsonObject;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Only flatten coincident, uniformly textured cube faces. Custom models keep their original loader. */
record MaterialLayer(ResourceLocation texture, int tint) {

    private static final Set<String> MODEL_KEYS = Set.of("parent", "textures", "elements", "render_type");
    private static final Set<String> ELEMENT_KEYS = Set.of("from", "to", "faces", "shade");
    private static final Set<String> FACE_KEYS = Set.of("texture", "cullface", "tintindex", "uv");
    private static final List<String> SIDES = List.of("up", "down", "east", "west", "north", "south");

    static List<MaterialLayer> read(ResourceProvider resources, ResourceLocation id) throws IOException {
        var textures = new Object2ObjectOpenHashMap<String, String>();
        String renderType = null;
        JsonObject geometry = null;
        // Walk child first so aliases in the parent resolve against the child's palette.
        for (int depth = 0; depth < 16; depth++) {
            var file = resources.getResource(id.withPrefix("models/").withSuffix(".json")).orElse(null);
            if (file == null) return List.of();
            JsonObject model;
            try (var reader = file.openAsReader()) {
                model = GsonHelper.parse(reader);
            }
            if (!MODEL_KEYS.containsAll(model.keySet())) return List.of();
            if (model.has("textures")) {
                for (var entry : GsonHelper.getAsJsonObject(model, "textures").entrySet()) {
                    if (!GsonHelper.isStringValue(entry.getValue())) return List.of();
                    textures.putIfAbsent(entry.getKey(), entry.getValue().getAsString());
                }
            }
            if (renderType == null) renderType = GsonHelper.getAsString(model, "render_type", null);
            if (geometry == null && model.has("elements")) geometry = model;
            var parent = GsonHelper.getAsString(model, "parent", "minecraft:block/block");
            if ("minecraft:block/block".equals(parent) || "block/block".equals(parent)) {
                if (geometry == null || !("translucent".equals(renderType) || "minecraft:translucent".equals(renderType))) return List.of();
                return parse(geometry, textures);
            }
            id = ResourceLocation.tryParse(parent);
            if (id == null) return List.of();
        }
        return List.of();
    }

    private static List<MaterialLayer> parse(JsonObject model, Object2ObjectOpenHashMap<String, String> textures) {
        var elements = GsonHelper.getAsJsonArray(model, "elements");
        if (elements.size() < 2) return List.of();
        var layers = new ArrayList<MaterialLayer>(elements.size());
        for (var value : elements) {
            var element = GsonHelper.convertToJsonObject(value, "element");
            // Both generated cube parents shade every face. Unshaded highlights need their own quads.
            if (!ELEMENT_KEYS.containsAll(element.keySet()) || !GsonHelper.getAsBoolean(element, "shade", true) ||
                    !coordinates(element, "from", 0, 0, 0) || !coordinates(element, "to", 16, 16, 16))
                return List.of();
            var faces = GsonHelper.getAsJsonObject(element, "faces");
            if (faces.size() != SIDES.size()) return List.of();
            MaterialLayer layer = null;
            for (var side : SIDES) {
                var face = GsonHelper.getAsJsonObject(faces, side);
                if (!FACE_KEYS.containsAll(face.keySet()) || !side.equals(GsonHelper.getAsString(face, "cullface", "")) ||
                        (face.has("uv") && !coordinates(face, "uv", 0, 0, 16, 16)))
                    return List.of();
                var texture = resolve(textures, GsonHelper.getAsString(face, "texture"));
                int tint = GsonHelper.getAsInt(face, "tintindex", -1);
                if (texture == null || tint < -1) return List.of();
                if (layer == null) layer = new MaterialLayer(texture, tint);
                else if (layer.tint != tint || !texture.equals(layer.texture)) return List.of();
            }
            layers.add(layer);
        }
        return layers.get(0).tint == 0 ? layers : List.of();
    }

    private static boolean coordinates(JsonObject json, String key, int... expected) {
        var values = GsonHelper.getAsJsonArray(json, key);
        if (values.size() != expected.length) return false;
        for (int i = 0; i < expected.length; i++) {
            if (GsonHelper.convertToFloat(values.get(i), key) != expected[i]) return false;
        }
        return true;
    }

    @Nullable
    private static ResourceLocation resolve(Object2ObjectOpenHashMap<String, String> textures, String name) {
        // A repeated alias cannot resolve to a sprite.
        for (int left = textures.size(); name.startsWith("#"); left--) {
            if (left == 0) return null;
            name = textures.get(name.substring(1));
            if (name == null) return null;
        }
        return ResourceLocation.tryParse(name);
    }
}
