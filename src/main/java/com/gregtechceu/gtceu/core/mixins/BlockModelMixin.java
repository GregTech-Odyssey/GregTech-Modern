package com.gregtechceu.gtceu.core.mixins;

import com.gregtechceu.gtceu.client.model.SpriteOverrider;

import com.lowdragmc.lowdraglib.client.model.ModelFactory;

import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.resources.ResourceLocation;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.datafixers.util.Either;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Function;

@Mixin(BlockModel.class)
public class BlockModelMixin {

    @Shadow
    public String name;
    @Unique
    private static final ThreadLocal<SpriteOverrider> gtceu$spriteOverriderThreadLocal = new ThreadLocal<>();

    // We want to remap our materials
    @WrapMethod(method = "bake(Lnet/minecraft/client/resources/model/ModelBaker;Lnet/minecraft/client/renderer/block/model/BlockModel;Ljava/util/function/Function;Lnet/minecraft/client/resources/model/ModelState;Lnet/minecraft/resources/ResourceLocation;Z)Lnet/minecraft/client/resources/model/BakedModel;")
    private BakedModel gtceu$bake(ModelBaker baker, BlockModel model, Function<Material, TextureAtlasSprite> spriteGetter,
                                  ModelState state, ResourceLocation location, boolean guiLight3d, Operation<BakedModel> original) {
        var previous = gtceu$spriteOverriderThreadLocal.get();
        if (spriteGetter instanceof SpriteOverrider overrider) gtceu$spriteOverriderThreadLocal.set(overrider);
        else gtceu$spriteOverriderThreadLocal.remove();
        try {
            return original.call(baker, model, spriteGetter, state, location, guiLight3d);
        } finally {
            if (previous == null) gtceu$spriteOverriderThreadLocal.remove();
            else gtceu$spriteOverriderThreadLocal.set(previous);
        }
    }

    // We want to remap our materials
    @Inject(method = "findTextureEntry", at = @At(value = "HEAD"), cancellable = true)
    private void remapTextureEntry(String name, CallbackInfoReturnable<Either<Material, String>> cir) {
        SpriteOverrider overrider = gtceu$spriteOverriderThreadLocal.get();
        if (overrider != null && overrider.override().containsKey(name)) {
            var mat = overrider.override().get(name);
            if (mat != null) {
                cir.setReturnValue(ModelFactory.parseBlockTextureLocationOrReference(mat.toString()));
            }
        }
    }
}
