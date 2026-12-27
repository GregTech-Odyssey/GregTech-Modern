package com.gregtechceu.gtceu.core.mixins;

import com.gregtechceu.gtceu.client.model.FullFaceCtm;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.Resource;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Predicate;

@Mixin(value = MultiPackResourceManager.class)
public abstract class FullFacePackMixin {

    @Unique
    private boolean gtceu$clientResources;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void gtceu$type(PackType type, List<net.minecraft.server.packs.PackResources> packs, CallbackInfo ci) {
        gtceu$clientResources = type == PackType.CLIENT_RESOURCES;
    }

    @Inject(method = "getResource", at = @At("HEAD"), cancellable = true)
    private void gtceu$read(ResourceLocation id, CallbackInfoReturnable<Optional<Resource>> cir) {
        if (!gtceu$clientResources || !id.getPath().startsWith("textures/block/full_ctm/") || !"gtceu".equals(id.getNamespace())) return;
        var atlas = FullFaceCtm.atlas();
        if (atlas == null) return;
        var sprite = atlas.sprites().getResource(id);
        if (sprite == null) sprite = atlas.companions().getResource(id);
        if (sprite != null) cir.setReturnValue(Optional.of(new Resource(atlas.pack(), sprite)));
    }

    @Inject(method = "listResources", at = @At("RETURN"), cancellable = true)
    private void gtceu$list(String path, Predicate<ResourceLocation> filter, CallbackInfoReturnable<Map<ResourceLocation, Resource>> cir) {
        if (!gtceu$clientResources || !("textures/block".equals(path) || "textures".equals(path))) return;
        var atlas = FullFaceCtm.atlas();
        if (atlas == null) return;
        var entries = new TreeMap<>(cir.getReturnValue());
        atlas.sprites().listResources("gtceu", "textures/block/full_ctm", (id, source) -> {
            if (filter.test(id)) entries.put(id, new Resource(atlas.pack(), source));
        });
        cir.setReturnValue(entries);
    }
}
