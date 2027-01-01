package com.gregtechceu.gtceu.common.machine.multiblock.part;

import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IInputLimitableMachine;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableInventory;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.recipe.handler.RecipeHandlerUnit;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.uiwidgets.inventory.HatchViews;

import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.syncdata.ISubscription;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.fluids.FluidType;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKeyTypes;
import com.gto.datasynclib.annotations.SaveToDisk;
import org.jetbrains.annotations.Nullable;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class DualHatchPartMachine extends ItemBusPartMachine {

    public static final int INITIAL_TANK_CAPACITY = 16 * FluidType.BUCKET_VOLUME;

    @SaveToDisk
    public final NotifiableInventory<AEFluidKey> tank;

    @Nullable
    protected ISubscription tankSubs;

    private boolean hasFluidHandler;
    private boolean hasItemHandler;

    public DualHatchPartMachine(MetaMachineBlockEntity holder, int tier, IO io, Object... args) {
        super(holder, tier, io);
        this.tank = createTank(INITIAL_TANK_CAPACITY, (int) Math.sqrt(getInventorySize()), args);
        this.isDistinct = io != IO.OUT;
    }

    @Override
    protected boolean defaultDistinct() {
        return io != IO.OUT;
    }

    ////////////////////////////////
    // ***** Initialization ******//
    ////////////////////////////////

    public static int getTankCapacity(int initialCapacity, int tier) {
        return 4 * FluidType.BUCKET_VOLUME * (1 << tier);
    }

    @Override
    public int getInventorySize() {
        return getTier() * getTier();
    }

    protected NotifiableInventory<AEFluidKey> createTank(int initialCapacity, int slots, Object... args) {
        return NotifiableInventory.fluids(this, slots, getTankCapacity(initialCapacity, getTier()), io);
    }

    @Override
    public boolean hasInputLimitConfig() {
        return io != IO.OUT && IInputLimitableMachine.configurable(inventory.storage, tank.storage);
    }

    @Override
    public void setInputLimit(boolean inputLimit) {
        if (io != IO.OUT) IInputLimitableMachine.limit(inputLimit, inventory.storage, tank.storage);
    }

    @Override
    public boolean isInputLimit() {
        return IInputLimitableMachine.limited(inventory.storage, tank.storage);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (isRemote()) return;
        tankSubs = tank.addChangedListener(this::updateInventorySubscription);
        tank.setPriority(priority);
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (tankSubs != null) {
            tankSubs.unsubscribe();
            tankSubs = null;
        }
    }

    @Override
    protected void setPriority(int priority) {
        if (priority == Integer.MIN_VALUE) return;
        this.priority = priority;
        inventory.setPriority(priority);
        tank.setPriority(priority);
        circuitInventory.setPriority(priority);
        RecipeHandlerUnit.notify(this);
    }

    ///////////////////////////////
    // ******** Auto IO *********//
    ///////////////////////////////

    @Override
    protected void updateInventorySubscription() {
        var level = getLevel();
        boolean canIO = isWorkingEnabled() && (io == IO.OUT && (!tank.isEmpty() || !getInventory().isEmpty()) || io == IO.IN);
        if (canIO && level != null) {
            this.hasItemHandler = holder.blockEntityDirectionCache.hasAdjacentTarget(level, getPos(), getFrontFacing(), AEKeyTypes.ITEMS, io.neighbourAccess());
            this.hasFluidHandler = holder.blockEntityDirectionCache.hasAdjacentTarget(level, getPos(), getFrontFacing(), AEKeyTypes.FLUIDS, io.neighbourAccess());
        } else {
            this.hasItemHandler = false;
            this.hasFluidHandler = false;
        }

        if (canIO && (hasItemHandler || hasFluidHandler)) {
            autoIOSubs = subscribeServerTick(autoIOSubs, autoIOMonitor, 20);
        } else if (autoIOSubs != null) {
            autoIOSubs.cancel();
            autoIOSubs = null;
        }
    }

    @Override
    protected void autoIO() {
        if (isWorkingEnabled()) {
            if (io == IO.OUT) {
                if (hasItemHandler) {
                    getInventory().exportToNearby(getFrontFacing());
                }
                if (hasFluidHandler) {
                    tank.exportToNearby(getFrontFacing());
                }
            } else if (io == IO.IN) {
                if (hasItemHandler) {
                    getInventory().importFromNearby(getFrontFacing());
                }
                if (hasFluidHandler) {
                    tank.importFromNearby(getFrontFacing());
                }
            }
        }
        updateInventorySubscription();
    }

    @Override
    public boolean isAutoOutputtingFluids(Direction side) {
        return io == IO.OUT && isWorkingEnabled() && getFrontFacing() == side;
    }

    @Override
    public boolean swapIO() {
        BlockPos blockPos = getHolder().pos();
        MachineDefinition newDefinition = null;

        if (io == IO.IN) {
            newDefinition = GTMachines.DUAL_EXPORT_HATCH[this.getTier()];
        } else if (io == IO.OUT) {
            newDefinition = GTMachines.DUAL_IMPORT_HATCH[this.getTier()];
        }
        if (newDefinition == null) return false;

        BlockState newBlockState = newDefinition.get().defaultBlockState();

        getLevel().setBlockAndUpdate(blockPos, newBlockState);

        if (getLevel().getBlockEntity(blockPos) instanceof MetaMachineBlockEntity newHolder) {
            if (newHolder.getMetaMachine() instanceof DualHatchPartMachine newMachine) {
                newMachine.setFrontFacing(this.getFrontFacing());
                newMachine.setUpwardsFacing(this.getUpwardsFacing());
                newMachine.setPaintingColor(this.getPaintingColor());
                var from = this.tank.storage;
                var to = newMachine.tank.storage;
                for (int i = 0; i < from.size() && i < to.size(); i++) {
                    to.set(i, from.keyAt(i), from.amountAt(i));
                }
            }
        }
        return true;
    }

    ///////////////////////////////
    // ********** GUI ***********//
    ///////////////////////////////

    @Override
    public Widget createUIWidget() {
        return HatchViews.page(HatchViews.dual(getInventory().storage, tank.storage, io));
    }
}
