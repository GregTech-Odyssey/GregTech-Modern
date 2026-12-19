package com.gregtechceu.gtceu.common.machine.electric;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.IControllable;
import com.gregtechceu.gtceu.api.capability.compat.FeCompat;
import com.gregtechceu.gtceu.api.capability.item.IElectricItem;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.machine.TieredEnergyMachine;
import com.gregtechceu.gtceu.api.machine.feature.IFancyUIMachine;
import com.gregtechceu.gtceu.api.machine.feature.IMachineLife;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableEnergyContainer;
import com.gregtechceu.gtceu.api.transfer.key.IKeyHandler;
import com.gregtechceu.gtceu.api.transfer.key.StackInventory;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.uipro.UIElement;
import com.gregtechceu.gtceu.uipro.elements.ItemSlot;
import com.gregtechceu.gtceu.uipro.elements.SlotGrid;
import com.gregtechceu.gtceu.uipro.styletemplate.UISizes;
import com.gregtechceu.gtceu.uipro.styletemplate.UITheme;
import com.gregtechceu.gtceu.uiwidgets.inventory.HatchViews;
import com.gregtechceu.gtceu.utils.GTMath;
import com.gregtechceu.gtceu.utils.GTUtil;

import com.lowdragmc.lowdraglib.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib.gui.widget.Widget;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.Direction;
import net.minecraftforge.energy.IEnergyStorage;

import appeng.api.stacks.AEItemKey;
import com.gto.datasynclib.annotations.SaveToDisk;
import com.suried.gtoutils.schedule.Task;
import dev.vfyjxf.taffy.style.AlignContent;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BatteryBufferMachine extends TieredEnergyMachine implements IControllable, IFancyUIMachine, IMachineLife {

    @Getter
    @SaveToDisk
    private boolean isWorkingEnabled;
    @Getter
    private final int inventorySize;
    @Getter
    @SaveToDisk
    protected final StackInventory batteryInventory;

    protected boolean checkEnergyStored = true;
    protected ObjectArrayList<Object> allBatteries;
    protected ObjectArrayList<IElectricItem> nonEmptyBatteries;
    protected ObjectArrayList<Object> nonFullBatteries;

    public BatteryBufferMachine(MetaMachineBlockEntity holder, int tier, int inventorySize, Object... args) {
        super(holder, tier, inventorySize);
        this.isWorkingEnabled = true;
        this.inventorySize = inventorySize;
        this.batteryInventory = createBatteryInventory(args);
        this.batteryInventory.setOnContentsChanged(() -> {
            allBatteries = null;
            nonEmptyBatteries = null;
            nonFullBatteries = null;
            energyContainer.checkOutputSubscription();
            energyContainer.energyCapacity = 0L;
            checkEnergyStored = true;
            for (Object battery : getAllBatteries()) {
                if (battery instanceof IElectricItem electricItem) {
                    energyContainer.energyCapacity = GTMath.saturatedAdd(energyContainer.energyCapacity, electricItem.getMaxCharge());
                } else if (battery instanceof IEnergyStorage energyStorage) {
                    energyContainer.energyCapacity = GTMath.saturatedAdd(energyContainer.energyCapacity, FeCompat.toEu(energyStorage.getMaxEnergyStored(), FeCompat.ratio(false)));
                }
            }
        });
    }

    @Override
    public void onLoad() {
        super.onLoad();
        batteryInventory.onContentsChanged(0);
    }

    @Override
    protected NotifiableEnergyContainer createEnergyContainer(Object... args) {
        return new EnergyBatteryTrait((int) args[0]);
    }

    protected StackInventory createBatteryInventory(Object... ignoredArgs) {
        var handler = new StackInventory(this.inventorySize) {

            @Override
            public int getSlotLimit(int slot) {
                return 1;
            }
        };
        handler.setFilter(item -> {
            var electric = GTCapabilityHelper.getElectricItem(item);
            if (electric != null) return electric.getTier() <= getTier();
            return ConfigHolder.INSTANCE.compat.energy.nativeEUToFE && GTCapabilityHelper.getForgeEnergyItem(item) != null;
        });
        return handler;
    }

    @Override
    public @Nullable IKeyHandler<AEItemKey> getItemHandlerCap(@Nullable Direction side, boolean useCoverCapability) {
        return batteryInventory;
    }

    @Override
    public int tintColor(int index) {
        if (index == 2) {
            return GTValues.VC[getTier()];
        }
        return super.tintColor(index);
    }

    //////////////////////////////////////
    // ********** GUI ***********//
    //////////////////////////////////////
    @Override
    public Widget createUIWidget() {
        int rowSize = (int) Math.sqrt(inventorySize);
        if (inventorySize == 8) {
            rowSize = 4;
        }
        var energyBar = createEnergyBar().createDefault();
        var slots = SlotGrid.of(rowSize, inventorySize, i -> {
            var slot = ItemSlot.of(batteryInventory, i);
            slot.setBackgroundTexture(new GuiTextureGroup(UITheme.ITEM_SLOT, GuiTextures.BATTERY_OVERLAY));
            return slot;
        });
        var slotsContainer = new UIElement().layout(l -> l.flex(1).alignCenter().justifyContent(AlignContent.CENTER))
                .addChild(slots);
        var spacer = new UIElement().layout(l -> l.width(energyBar.getSize().width));
        var operations = new UIElement().layout(l -> l.row().width(UISizes.CONTENT_WIDTH).alignCenter())
                .addChildren(energyBar, slotsContainer, spacer);
        createEnergyBar().setupUI(operations, this);
        return HatchViews.page(operations);
    }

    //////////////////////////////////////
    // ****** Battery Logic ******//
    //////////////////////////////////////
    @Override
    public void setWorkingEnabled(boolean workingEnabled) {
        isWorkingEnabled = workingEnabled;
        energyContainer.checkOutputSubscription();
    }

    private List<Object> getNonFullBatteries() {
        if (nonFullBatteries == null) {
            nonFullBatteries = new ObjectArrayList<>(inventorySize);
            for (var battery : getAllBatteries()) {
                if (battery instanceof IElectricItem electricItem && electricItem.getCharge() < electricItem.getMaxCharge()) {
                    nonFullBatteries.add(electricItem);
                } else if (ConfigHolder.INSTANCE.compat.energy.nativeEUToFE && battery instanceof IEnergyStorage energyStorage && energyStorage.getEnergyStored() < energyStorage.getMaxEnergyStored()) {
                    nonFullBatteries.add(energyStorage);
                }
            }
        }
        return nonFullBatteries;
    }

    private List<IElectricItem> getNonEmptyBatteries() {
        if (nonEmptyBatteries == null) {
            nonEmptyBatteries = new ObjectArrayList<>(inventorySize);
            for (var battery : getAllBatteries()) {
                if (battery instanceof IElectricItem electricItem && electricItem.canProvideChargeExternally() && electricItem.getCharge() > 0) nonEmptyBatteries.add(electricItem);
            }
        }
        return nonEmptyBatteries;
    }

    private List<Object> getAllBatteries() {
        if (allBatteries == null) {
            allBatteries = new ObjectArrayList<>(inventorySize);
            for (int i = 0; i < batteryInventory.getSlots(); i++) {
                var batteryStack = batteryInventory.getStackInSlot(i);
                var electricItem = GTCapabilityHelper.getElectricItem(batteryStack);
                if (electricItem != null) {
                    allBatteries.add(electricItem);
                } else if (ConfigHolder.INSTANCE.compat.energy.nativeEUToFE) {
                    IEnergyStorage energyStorage = GTCapabilityHelper.getForgeEnergyItem(batteryStack);
                    if (energyStorage != null) {
                        allBatteries.add(energyStorage);
                    }
                }
            }
        }
        return allBatteries;
    }

    @Override
    public void onMachineRemoved() {
        clearInventory(batteryInventory);
    }

    protected class EnergyBatteryTrait extends NotifiableEnergyContainer {

        protected EnergyBatteryTrait(int inventorySize) {
            super(BatteryBufferMachine.this, GTValues.V[tier] * inventorySize * 32L, GTValues.V[tier], inventorySize, GTValues.V[tier], inventorySize);
            this.setSideInputCondition(side -> side != getFrontFacing() && isWorkingEnabled());
            this.setSideOutputCondition(side -> isWorkingEnabled());
        }

        @Override
        public void checkOutputSubscription() {
            if (isWorkingEnabled()) {
                super.checkOutputSubscription();
            } else if (outputSubs != null) {
                outputSubs.cancel();
                outputSubs = null;
            }
        }

        protected void changed() {
            BatteryBufferMachine.this.onChanged();
            checkOutput = true;
            nonFullBatteries = null;
            nonEmptyBatteries = null;
            checkEnergyStored = true;
        }

        @Override
        public void serverTick() {
            var batteries = getNonEmptyBatteries();
            if (!batteries.isEmpty() && outputSubs != null) {
                boolean changed = false;
                var outFacing = getFrontFacing();
                var energyContainer = GTCapabilityHelper.getEnergyContainer(holder.getNeighborBlockEntity(outFacing), outFacing.getOpposite());
                if (energyContainer != null && energyContainer.inputsEnergy(outFacing.getOpposite())) {
                    var voltage = getOutputVoltage();
                    var canOutput = 0L;
                    for (IElectricItem electricItem : batteries) {
                        canOutput = GTMath.saturatedAdd(canOutput, electricItem.discharge(voltage, getTier(), false, true, true));
                    }
                    long left = energyContainer.acceptEnergyFromNetwork(this, outFacing.getOpposite(), voltage, canOutput);
                    for (IElectricItem electricItem : batteries) {
                        if (left <= 0) break;
                        var discharged = electricItem.discharge(Math.min(left, voltage), getTier(), false, true, false);
                        if (discharged > 0) {
                            left -= discharged;
                            changed = true;
                        }
                    }
                }
                if (changed) {
                    changed();
                    outputSubs.setPeriod(1);
                } else if (outputSubs.period() < 10) {
                    outputSubs.setPeriod(outputSubs.period() + 1);
                }
            } else {
                outputSubs = Task.cancel(outputSubs);
            }
        }

        @Override
        public long acceptEnergyFromNetwork(Object o, @Nullable Direction side, long voltage, long energyToAdd) {
            if (side == null || inputsEnergy(side)) {
                if (voltage > getInputVoltage()) {
                    doExplosion(GTUtil.getExplosionPower(voltage));
                    return 0;
                }
                var batteries = getNonFullBatteries();
                var size = batteries.size();
                if (size == 0) return 0;
                long intakeLimit = intake.limit(getOffsetTimer(), voltage, size, energyToAdd);
                if (intakeLimit <= 0) return 0;
                long space = getEnergyCapacity() - getEnergyStored();
                if (space <= 0 && getEnergyCapacity() == Long.MAX_VALUE) {
                    for (Object item : batteries) {
                        if (item instanceof IElectricItem electricItem) {
                            space = GTMath.saturatedAdd(space, electricItem.getMaxCharge() - electricItem.getCharge());
                        } else if (item instanceof IEnergyStorage energyStorage) {
                            space = GTMath.saturatedAdd(space, FeCompat.toEu(energyStorage.getMaxEnergyStored() - energyStorage.getEnergyStored(), FeCompat.ratio(false)));
                        }
                        if (space >= intakeLimit) break;
                    }
                }
                long canAccept = Math.min(intakeLimit, space);
                if (canAccept <= 0) return 0;
                long distributed = canAccept / size;
                if (distributed == 0) {
                    distributed = voltage;
                }
                long energyAdded = 0;
                for (Object item : batteries) {
                    long charged = 0;
                    if (item instanceof IElectricItem electricItem) {
                        long perItem = GTMath.saturatedMul(Math.max(GTValues.V[electricItem.getTier()], electricItem.getTransferLimit()), intake.batchTicks());
                        charged = electricItem.charge(Math.min(distributed, Math.min(canAccept, perItem)), getTier(), true, false);
                    } else if (item instanceof IEnergyStorage energyStorage) {
                        charged = FeCompat.insertEu(energyStorage, Math.min(distributed, Math.min(canAccept, GTMath.saturatedMul(GTValues.V[getTier()], intake.batchTicks()))), false);
                    }
                    if (charged > 0) {
                        canAccept -= charged;
                        energyAdded += charged;
                        if (canAccept < 1) break;
                    }
                }
                if (energyAdded > 0) {
                    intake.consume(voltage, energyAdded);
                    changed();
                }
                return energyAdded;
            }
            return 0;
        }

        @Override
        public long getEnergyStored() {
            if (checkEnergyStored) {
                energyStored = 0;
                checkEnergyStored = false;
                for (Object battery : getAllBatteries()) {
                    if (battery instanceof IElectricItem electricItem) {
                        energyStored = GTMath.saturatedAdd(energyStored, electricItem.getCharge());
                    } else if (battery instanceof IEnergyStorage energyStorage) {
                        energyStored = GTMath.saturatedAdd(energyStored, FeCompat.toEu(energyStorage.getEnergyStored(), FeCompat.ratio(false)));
                    }
                }
            }
            return energyStored;
        }
    }
}
