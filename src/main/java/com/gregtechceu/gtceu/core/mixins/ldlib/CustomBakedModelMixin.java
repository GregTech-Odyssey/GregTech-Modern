package com.gregtechceu.gtceu.core.mixins.ldlib;

import com.gregtechceu.gtceu.client.model.FullFaceCtm;

import com.lowdragmc.lowdraglib.client.model.custommodel.Connections;
import com.lowdragmc.lowdraglib.client.model.custommodel.CustomBakedModel;

import net.minecraft.client.renderer.block.model.BakedQuad;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(value = CustomBakedModel.class, remap = false)
public abstract class CustomBakedModelMixin {

    @Inject(method = "buildCustomQuads", at = @At("HEAD"), cancellable = true)
    private static void gtceu$fullFaces(Connections connections, List<BakedQuad> quads, float offset,
                                        CallbackInfoReturnable<List<BakedQuad>> cir) {
        if (offset != 0 || quads.isEmpty() || connections == null) return;
        var faces = FullFaceCtm.bake(connections, quads);
        if (faces != null) cir.setReturnValue(faces);
    }
}
