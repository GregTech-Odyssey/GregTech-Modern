package com.gregtechceu.gtceu.core.mixins;

import com.gregtechceu.gtceu.common.block.LampBlock;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.materialmap.BlockMaterialMapping", remap = false)
public abstract class LampMaterialMixin {

    // Use the current pack's emitter material. Explicit mappings always take precedence.
    @Inject(method = "createBlockStateIdMap", at = @At("RETURN"), require = 0)
    private static void gtceu$lampMaterial(CallbackInfoReturnable<Object2IntMap<BlockState>> cir) {
        var ids = cir.getReturnValue();
        var lamp = Blocks.REDSTONE_LAMP.defaultBlockState();
        var lit = lamp.setValue(BlockStateProperties.LIT, true);
        int id = ids.getInt(lit);
        if (!ids.containsKey(lit) || id == ids.getInt(lamp)) {
            var glow = Blocks.GLOWSTONE.defaultBlockState();
            if (!ids.containsKey(glow)) return;
            id = ids.getInt(glow);
        }
        for (var block : BuiltInRegistries.BLOCK) {
            if (!(block instanceof LampBlock)) continue;
            for (var state : block.getStateDefinition().getPossibleStates()) {
                if (LampBlock.isLightEnabled(state) && LampBlock.isLightActive(state)) ids.putIfAbsent(state, id);
            }
        }
    }
}
