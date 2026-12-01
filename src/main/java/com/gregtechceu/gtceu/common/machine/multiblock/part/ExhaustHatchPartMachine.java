package com.gregtechceu.gtceu.common.machine.multiblock.part;

import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import net.minecraft.MethodsReturnNonnullByDefault;

import appeng.api.stacks.AEFluidKey;

import javax.annotation.ParametersAreNonnullByDefault;

/**
 * 乏气输入仓，供冷却塔使用。
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class ExhaustHatchPartMachine extends SteamHatchPartMachine {

    public ExhaustHatchPartMachine(MetaMachineBlockEntity holder) {
        super(holder, AEFluidKey.of(GTMaterials.ExhaustSteam.getFluid()));
    }
}
