package com.gregtechceu.gtceu.api.transfer.key;

import com.gregtechceu.gtceu.api.capability.IPressureFluidContainer;
import com.gregtechceu.gtceu.api.machine.trait.ICapabilityTrait;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.utils.GTUtil;

import net.minecraft.core.Direction;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AEKeyTypes;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 把 {@link IPressureFluidContainer} 包装成流体 {@link IKeyHandler} 的视图，读写直接落到容器上。
 */
public class PressureFluidKeyHandler implements IKeyHandler<AEFluidKey>, ICapabilityTrait {

    private final Supplier<@Nullable IPressureFluidContainer> containerGetter;
    private final IO capabilityIO;
    private final long insertPressure;
    private final Predicate<@Nullable Direction> capabilityValidator = GTUtil.FAVORABLE;

    public PressureFluidKeyHandler(Supplier<@Nullable IPressureFluidContainer> containerGetter, IO capabilityIO,
                                   long insertPressure) {
        this.containerGetter = containerGetter;
        this.capabilityIO = capabilityIO;
        this.insertPressure = insertPressure;
    }

    @Nullable
    public IPressureFluidContainer getContainer() {
        return containerGetter.get();
    }

    @Override
    public AEKeyType keyType() {
        return AEKeyTypes.FLUIDS;
    }

    @Override
    public int size() {
        return 1;
    }

    @Override
    public boolean fixedSize() {
        return true;
    }

    @Override
    public boolean isDirectKey() {
        return true;
    }

    @Override
    public @Nullable AEFluidKey keyAt(int slot) {
        var container = containerGetter.get();
        return container == null || container.getFluidStored() <= 0 ? null : container.getFluidKey();
    }

    @Override
    public long amountAt(int slot) {
        var container = containerGetter.get();
        return container == null ? 0 : container.getFluidStored();
    }

    @Override
    public long slotLimit(int slot) {
        var container = containerGetter.get();
        return container == null ? 0 : container.getCapacity();
    }

    @Override
    public long insert(int slot, AEFluidKey key, long amount, boolean simulate) {
        if (amount <= 0 || !canCapInput()) return 0;
        var container = containerGetter.get();
        if (container == null || key != container.getFluidKey()) return 0;
        return container.addFluid(insertPressure, amount, simulate);
    }

    @Override
    public long extract(int slot, AEFluidKey key, long amount, boolean simulate) {
        if (amount <= 0 || !canCapOutput()) return 0;
        var container = containerGetter.get();
        if (container == null || key != container.getFluidKey()) return 0;
        return container.removeFluid(container.getPressure(), amount, simulate);
    }

    @Override
    public IO getCapabilityIO() {
        return capabilityIO;
    }

    @Override
    public Predicate<Direction> getCapabilityValidator() {
        return capabilityValidator;
    }
}
