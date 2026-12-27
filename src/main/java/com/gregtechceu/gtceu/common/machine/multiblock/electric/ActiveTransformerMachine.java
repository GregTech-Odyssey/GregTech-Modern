package com.gregtechceu.gtceu.common.machine.multiblock.electric;

import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.capability.GTCapability;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.machine.ConditionalSubscriptionHandler;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.IExplosionMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IWorkableMultiPart;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableElectricMultiblockMachine;
import com.gregtechceu.gtceu.api.machine.multiblockpro.constraint.StructureCellPredicate;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.misc.EnergyContainerInfoList;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.tooltip.ElectricText;
import com.gregtechceu.gtceu.common.data.GTTickTimeMonitors;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.uipro.UIElement;
import com.gregtechceu.gtceu.uipro.window.MachineWindow;
import com.gregtechceu.gtceu.uiwidgets.display.MachineDisplay;

import com.lowdragmc.lowdraglib.gui.modular.ModularUI;
import com.lowdragmc.lowdraglib.gui.widget.*;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import static com.gregtechceu.gtceu.api.pattern.Predicates.abilities;

public class ActiveTransformerMachine extends WorkableElectricMultiblockMachine
                                      implements IExplosionMachine {

    private EnergyContainerInfoList powerOutput;
    private EnergyContainerInfoList powerInput;
    protected final ConditionalSubscriptionHandler converterSubscription;

    public ActiveTransformerMachine(MetaMachineBlockEntity holder) {
        super(holder);
        this.powerOutput = EnergyContainerInfoList.EMPTY;
        this.powerInput = EnergyContainerInfoList.EMPTY;

        var energyConvertMonitor = holder.monitorTick(GTTickTimeMonitors.ENERGY_CONVERT, this::convertEnergyTick);
        this.converterSubscription = new ConditionalSubscriptionHandler(this, energyConvertMonitor, 0, this::isSubscriptionActive);
    }

    @Override
    public void setWorkingEnabled(boolean isWorkingAllowed) {
        super.setWorkingEnabled(isWorkingAllowed);
        updateConverterSubscription();
    }

    public void convertEnergyTick() {
        if (isWorkingEnabled()) {
            long canDrain = powerInput.getEnergyStored();
            long totalDrained = powerOutput.changeEnergy(canDrain);
            powerInput.removeEnergy(totalDrained);
            getRecipeLogic().setStatus(totalDrained > 0 ? RecipeLogic.WORKING : RecipeLogic.IDLE);
        }
        updateConverterSubscription();
    }

    private void updateConverterSubscription() {
        converterSubscription.updateSubscription();
        if (recipeLogic.isWorking() && !isSubscriptionActive()) recipeLogic.setStatus(RecipeLogic.IDLE);
    }

    @SuppressWarnings("RedundantIfStatement") // It is cleaner to have the final return true separate.
    protected boolean isSubscriptionActive() {
        if (!isFormed()) return false;
        if (!isWorkingEnabled()) return false;
        if (recipeLogic.isWorking()) return true;

        if (powerInput.getEnergyStored() <= 0) return false;
        if (powerOutput.getEnergyStored() >= powerOutput.getEnergyCapacity()) return false;

        return true;
    }

    @Override
    public boolean supportLockRecipe() {
        return false;
    }

    @Override
    public boolean hasBatchConfig() {
        return false;
    }

    @Override
    public void onStructureFormed() {
        super.onStructureFormed();
        // capture all energy containers
        List<IEnergyContainer> powerInput = new ArrayList<>();
        List<IEnergyContainer> powerOutput = new ArrayList<>();
        for (var part : getPrioritySortedParts()) {
            for (var handlerList : part.getRecipeHandlers()) {
                var containers = handlerList.getCapabilities(GTCapability.ENERGY_CONTAINER);

                if (handlerList.handlerIO == IO.IN) {
                    powerInput.addAll(Arrays.asList(containers));
                } else if (handlerList.handlerIO == IO.OUT) {
                    powerOutput.addAll(Arrays.asList(containers));
                }

                this.addSubscription(handlerList.subscribe(this::updateConverterSubscription, GTCapability.ENERGY_CONTAINER));
            }
        }

        // Invalidate the structure if there is not at least one output and one input
        if (powerInput.isEmpty() || powerOutput.isEmpty()) {
            this.onStructureInvalid();
            return;
        }

        this.powerOutput = new EnergyContainerInfoList(this, powerOutput);
        this.powerInput = new EnergyContainerInfoList(this, powerInput);
        this.powerOutput.onMachineLoad();
        this.powerInput.onMachineLoad();
        updateConverterSubscription();
    }

    @NotNull
    private List<IWorkableMultiPart> getPrioritySortedParts() {
        return Arrays.stream(getParts(IWorkableMultiPart.class)).sorted(Comparator.comparingInt(part -> {
            if (part instanceof MetaMachine partMachine) {
                Block partBlock = partMachine.getBlockState().getBlock();

                if (PartAbility.OUTPUT_ENERGY.isApplicable(partBlock))
                    return 1;

                if (PartAbility.SUBSTATION_OUTPUT_ENERGY.isApplicable(partBlock))
                    return 2;

                if (PartAbility.OUTPUT_LASER.isApplicable(partBlock))
                    return 3;
            }

            return 4;
        })).toList();
    }

    @Override
    public void onStructureInvalid() {
        if ((isWorkingEnabled() && recipeLogic.getStatus() == RecipeLogic.WORKING) &&
                !ConfigHolder.INSTANCE.machines.harmlessActiveTransformers) {
            doExplosion(6f + getTier());
        }
        super.onStructureInvalid();
        this.powerOutput.onMachineUnLoad();
        this.powerInput.onMachineUnLoad();
        this.powerOutput = EnergyContainerInfoList.EMPTY;
        this.powerInput = EnergyContainerInfoList.EMPTY;
        converterSubscription.unsubscribe();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        this.powerOutput.onMachineLoad();
        this.powerInput.onMachineLoad();
    }

    @Override
    public void onUnload() {
        super.onUnload();
        this.powerOutput.onMachineUnLoad();
        this.powerInput.onMachineUnLoad();
    }

    public static StructureCellPredicate getHatchPredicates() {
        return abilities(PartAbility.INPUT_ENERGY).setPreviewCount(1)
                .or(abilities(PartAbility.OUTPUT_ENERGY).setPreviewCount(2))
                .or(abilities(PartAbility.SUBSTATION_INPUT_ENERGY).setPreviewCount(1))
                .or(abilities(PartAbility.SUBSTATION_OUTPUT_ENERGY).setPreviewCount(1))
                .or(abilities(PartAbility.INPUT_LASER).setPreviewCount(1))
                .or(abilities(PartAbility.OUTPUT_LASER).setPreviewCount(1));
    }

    @Override
    public void addDisplayText(@NotNull List<Component> textList) {
        // super.addDisplayText(textList); idek what it does stop doing what you do for a minute pls
        // Assume That the Structure is ALWAYS formed, and has at least 1 In and 1 Out, there is never a case where this
        // does not occur.
        if (isFormed()) {
            if (!isWorkingEnabled()) {
                textList.add(Component.translatable("gtceu.multiblock.work_paused"));
            } else if (isActive()) {
                textList.add(Component.translatable("gtceu.multiblock.running"));
                textList.add(Component
                        .translatable("gtceu.multiblock.active_transformer.max_input", ElectricText.power(Math.abs(powerInput.getInputVoltage() * powerInput.getInputAmperage()))));
                textList.add(Component
                        .translatable("gtceu.multiblock.active_transformer.max_output", ElectricText.power(Math.abs(powerOutput.getOutputVoltage() * powerOutput.getOutputAmperage()))));
                textList.add(Component
                        .translatable("gtceu.multiblock.active_transformer.average_in", ElectricText.power(Math.abs(powerInput.getInputPerSec() / 20))));
                textList.add(Component
                        .translatable("gtceu.multiblock.active_transformer.average_out", ElectricText.power(Math.abs(powerOutput.getOutputPerSec() / 20))));
                if (!ConfigHolder.INSTANCE.machines.harmlessActiveTransformers) {
                    textList.add(Component
                            .translatable("gtceu.multiblock.active_transformer.danger_enabled"));
                }
            } else {
                textList.add(Component.translatable("gtceu.multiblock.idling"));
            }
        }
    }

    /** 主页：新式状态显示窗（{@link MachineDisplay}）。 */
    @Override
    public @NotNull UIElement createUIWidget() {
        return MachineDisplay.page(this);
    }

    @Override
    public @NotNull ModularUI createUI(@NotNull Player entityPlayer) {
        return MachineWindow.createUI(this, this, entityPlayer);
    }
}
