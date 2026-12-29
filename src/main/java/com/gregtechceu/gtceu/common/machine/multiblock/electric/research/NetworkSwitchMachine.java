package com.gregtechceu.gtceu.common.machine.multiblock.electric.research;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.capability.ComputationContext;
import com.gregtechceu.gtceu.api.capability.IOpticalComputationProvider;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockDisplayText;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;

import java.util.List;

import javax.annotation.ParametersAreNonnullByDefault;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class NetworkSwitchMachine extends DataMachine implements IOpticalComputationProvider {

    private boolean call;
    // 仅跳过本刻已确认耗尽的前缀。缺电、暂停、暂时不可桥接或遇环时仍需重试。
    private int lastRequestTick = Integer.MIN_VALUE;
    private int activeProviderIndex;

    public NetworkSwitchMachine(MetaMachineBlockEntity holder) {
        super(holder);
    }

    private void resetRequestCache() {
        lastRequestTick = Integer.MIN_VALUE;
        activeProviderIndex = 0;
    }

    @Override
    public void onStructureFormed() {
        super.onStructureFormed();
        resetRequestCache();
    }

    @Override
    public void onStructureInvalid() {
        super.onStructureInvalid();
        resetRequestCache();
    }

    @Override
    protected int calculateEnergyUsage() {
        int receivers = 0;
        int transmitters = 0;
        for (var part : this.getParts()) {
            Block block = part.self().getBlockState().getBlock();
            if (PartAbility.COMPUTATION_DATA_RECEPTION.isApplicable(block)) {
                ++receivers;
            }
            if (PartAbility.COMPUTATION_DATA_TRANSMISSION.isApplicable(block)) {
                ++transmitters;
            }
        }
        return GTValues.VA[GTValues.IV] * (receivers + transmitters);
    }

    @Override
    public void addDisplayText(List<Component> textList) {
        // transform into two-state system for display
        MultiblockDisplayText.builder(textList, isFormed()).setWorkingStatus(true, isActive() && isWorkingEnabled()).setWorkingStatusKeys("gtceu.multiblock.idling", "gtceu.multiblock.idling", "gtceu.multiblock.data_bank.providing").addEnergyUsageExactLine(energyUsage).addComputationUsageLine(this.requestCWU(Long.MAX_VALUE, true)).addWorkingStatusLine();
    }

    @Override
    public long requestCWU(long cwu, boolean simulate) {
        return ComputationContext.request(this, cwu, simulate);
    }

    @Override
    public long requestCWU(long cwu, boolean simulate, ComputationContext context) {
        if (cwu <= 0) return 0;
        if (!getRecipeLogic().isWorking()) {
            context.markUnavailable();
            return 0;
        }
        if (call) {
            context.markCycleHit();
            return 0;
        }
        var providers = computationProviderList.providers;
        int len = providers.length;
        if (len == 0) {
            context.markUnavailable();
            return 0;
        }
        int tick = getOffsetTimer();
        int start;
        if (simulate) {
            if (context.isSimulatedSaturated(this)) return 0;
            start = lastRequestTick == tick ? activeProviderIndex : 0;
        } else {
            if (lastRequestTick != tick) {
                lastRequestTick = tick;
                activeProviderIndex = 0;
            }
            start = activeProviderIndex;
        }
        if (start >= len) return 0;
        call = true;
        try {
            long result = 0;
            int entryCycles = context.cycleHits();
            for (int i = start; i < len; i++) {
                var provider = providers[i];
                if (!provider.canBridge()) {
                    context.markUnavailable();
                    continue;
                }
                int blocked = context.blockedPaths();
                long remaining = cwu - result;
                long provided = provider.requestCWU(remaining, simulate, context);
                if (provided > 0) {
                    if (provided >= remaining) return cwu;
                    result += provided;
                } else if (!simulate && i == activeProviderIndex && context.blockedPaths() == blocked) {
                    activeProviderIndex = i + 1;
                }
            }
            if (simulate && result == 0 && context.cycleHits() == entryCycles) {
                context.markSimulatedSaturated(this);
            }
            return result;
        } finally {
            call = false;
        }
    }
}
