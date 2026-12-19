package com.gregtechceu.gtceu.api.misc;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.utils.GTMath;

import net.minecraft.core.Direction;

import lombok.Getter;

import java.util.List;

public class EnergyContainerList implements IEnergyContainer {

    public static final EnergyContainerList EMPTY = new EnergyContainerList() {

        @Override
        public long acceptEnergyFromNetwork(Object o, Direction side, long voltage, long energyToAdd) {
            return 0;
        }

        @Override
        public long changeEnergy(long energyToAdd) {
            return 0;
        }

        @Override
        public long getEnergyCapacity() {
            return 0;
        }

        @Override
        public long getEnergyStored() {
            return 0;
        }

        @Override
        public long getInputVoltage() {
            return 0;
        }

        @Override
        public long getInputAmperage() {
            return 0;
        }

        @Override
        public long getOutputVoltage() {
            return 0;
        }

        @Override
        public long getOutputAmperage() {
            return 0;
        }

        @Override
        public long getOverclockVoltage() {
            return 0;
        }

        @Override
        public long getMaxVoltage() {
            return 0;
        }
    };

    private static final int dcpMode = ConfigHolder.INSTANCE.machines.dualChamberPressurizationMode;

    private final IEnergyContainer[] energyContainerList;
    @Getter
    private final long inputVoltage;
    @Getter
    private final long outputVoltage;
    @Getter
    private final long inputAmperage;
    @Getter
    private final long outputAmperage;
    @Getter
    private final long overclockVoltage;
    @Getter
    private final long maxVoltage;
    private final long capacity;

    public EnergyContainerList(List<IEnergyContainer> energyContainerList) {
        this(energyContainerList.toArray(new IEnergyContainer[0]));
    }

    public EnergyContainerList(IEnergyContainer... energyContainerList) {
        this.energyContainerList = energyContainerList;
        long input = 0;
        long output = 0;
        long maxRecipe = 0;
        long minRecipe = energyContainerList.length == 0 ? 0 : GTValues.V[GTValues.MAX];
        int count = 0;
        int maxCount = 0;
        long capacity = 0;
        for (IEnergyContainer iEnergyContainer : energyContainerList) {
            capacity = GTMath.saturatedAdd(capacity, iEnergyContainer.getEnergyCapacity());
            long voltage = iEnergyContainer.getInputVoltage();
            long amperage = iEnergyContainer.getInputAmperage();
            if (voltage > 0 && amperage > 0) {
                maxRecipe = Math.max(maxRecipe, voltage);
                minRecipe = Math.min(minRecipe, voltage);
                input = GTMath.saturatedAdd(input, GTMath.saturatedMul(voltage, amperage));
                count++;
            } else {
                output = GTMath.saturatedAdd(output, GTMath.saturatedMul(iEnergyContainer.getOutputVoltage(), iEnergyContainer.getOutputAmperage()));
            }
        }
        for (IEnergyContainer iEnergyContainer : energyContainerList) {
            if (iEnergyContainer.getInputVoltage() == maxRecipe) maxCount++;
        }
        long recipe;
        if (dcpMode == 1) {
            recipe = maxCount > 1 ? shiftVoltage2(maxRecipe) : maxRecipe;
        } else if (dcpMode == 2) {
            recipe = maxRecipe == minRecipe && maxCount > 1 ? shiftVoltage2(maxRecipe) : maxRecipe;
        } else {
            recipe = count > 1 ? shiftVoltage2(minRecipe) : minRecipe;
        }
        this.capacity = capacity;
        this.inputVoltage = input;
        this.outputVoltage = output;
        this.inputAmperage = inputVoltage > 0 ? 1 : 0;
        this.outputAmperage = outputVoltage > 0 ? 1 : 0;
        if (outputAmperage > 0) {
            recipe = outputVoltage;
            overclockVoltage = outputVoltage;
        } else {
            overclockVoltage = inputVoltage;
        }
        maxVoltage = Math.min(GTValues.V[GTValues.MAX], recipe);
    }

    @Override
    public long acceptEnergyFromNetwork(Object o, Direction side, long voltage, long energyToAdd) {
        long energyAdded = 0L;
        for (IEnergyContainer iEnergyContainer : energyContainerList) {
            energyAdded += iEnergyContainer.acceptEnergyFromNetwork(o, null, voltage, energyToAdd - energyAdded);
            if (energyAdded == energyToAdd) {
                return energyAdded;
            }
        }
        return energyAdded;
    }

    @Override
    public long changeEnergy(long energyToAdd) {
        long energyAdded = 0L;
        for (IEnergyContainer iEnergyContainer : energyContainerList) {
            energyAdded += iEnergyContainer.changeEnergy(energyToAdd - energyAdded);
            if (energyAdded == energyToAdd) {
                return energyAdded;
            }
        }
        return energyAdded;
    }

    @Override
    public long getEnergyStored() {
        long energyStored = 0L;
        for (IEnergyContainer iEnergyContainer : energyContainerList) {
            energyStored = GTMath.saturatedAdd(energyStored, iEnergyContainer.getEnergyStored());
        }
        return energyStored;
    }

    private static long shiftVoltage2(long voltage) {
        return voltage > (Long.MAX_VALUE >> 2) ? Long.MAX_VALUE : voltage << 2;
    }

    @Override
    public long getEnergyCapacity() {
        return capacity;
    }

    @Override
    public boolean inputsEnergy(Direction side) {
        return false;
    }
}
