package com.gregtechceu.gtceu.common.machine.multiblock.part;

import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.gui.fancy.ConfiguratorPanel;
import com.gregtechceu.gtceu.api.gui.fancy.TabsWidget;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.annotation.SaveToDataStick;
import com.gregtechceu.gtceu.api.machine.fancyconfigurator.CircuitFancyConfigurator;
import com.gregtechceu.gtceu.api.machine.feature.IAutoOutput;
import com.gregtechceu.gtceu.api.machine.feature.IMachineLife;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IDistinctPart;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IInputLimitableMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.WorkableTieredIOPartMachine;
import com.gregtechceu.gtceu.api.machine.trait.CircuitHandler;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableInventory;
import com.gregtechceu.gtceu.api.misc.TickTimeMonitor;
import com.gregtechceu.gtceu.api.recipe.handler.IFilteredHandler;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.recipe.handler.RecipeHandlerUnit;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTTickTimeMonitors;
import com.gregtechceu.gtceu.uiwidgets.inventory.HatchViews;

import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.syncdata.ISubscription;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKeyTypes;
import com.gto.datasynclib.annotations.SaveToDisk;
import com.gto.datasynclib.annotations.SyncToClient;
import com.suried.gtoutils.schedule.SchedulerRegistry;
import com.suried.gtoutils.schedule.Task;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class ItemBusPartMachine extends WorkableTieredIOPartMachine implements IDistinctPart, IMachineLife, IInputLimitableMachine, IAutoOutput {

    @Getter
    @SaveToDisk
    protected final NotifiableInventory<AEItemKey> inventory;
    @Nullable
    protected Task autoIOSubs;
    protected final TickTimeMonitor autoIOMonitor = holder.monitorTick(GTTickTimeMonitors.AUTO_IO, this::autoIO);
    @Nullable
    protected ISubscription inventorySubs;

    @Getter
    @SaveToDisk
    protected final NotifiableInventory<AEItemKey> circuitInventory;
    @Getter
    @SaveToDataStick
    @SaveToDisk(defaultValueGetter = "defaultDistinct")
    @SyncToClient
    protected boolean isDistinct = false;

    @Getter
    @SaveToDataStick
    @SaveToDisk(defaultValue = "0")
    protected int priority;

    public ItemBusPartMachine(MetaMachineBlockEntity holder, int tier, IO io, Object... args) {
        super(holder, tier, io);
        this.inventory = createInventory(args);
        this.circuitInventory = createCircuitItemHandler(io);
        if (io == IO.IN) this.workingEnabled = false;
    }

    protected boolean defaultDistinct() {
        return false;
    }

    //////////////////////////////////////
    // ***** Initialization ******//
    //////////////////////////////////////

    protected int getInventorySize() {
        int sizeRoot = 1 + getTier();
        return sizeRoot * sizeRoot;
    }

    protected NotifiableInventory<AEItemKey> createInventory(Object... args) {
        return NotifiableInventory.items(this, getInventorySize(), io);
    }

    protected NotifiableInventory<AEItemKey> createCircuitItemHandler(Object... args) {
        if (args.length > 0 && args[0] instanceof IO io && io == IO.IN) {
            return CircuitHandler.create(this);
        } else {
            return NotifiableInventory.empty(this, AEKeyTypes.ITEMS);
        }
    }

    @Override
    public void onMachineRemoved() {
        clearInventory(getInventory().storage);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (getLevel() instanceof ServerLevel serverLevel) {
            SchedulerRegistry.of(serverLevel).schedule(this::updateInventorySubscription);
            getHandlerUnit().setDistinct(isDistinct);
            getHandlerUnit().setColor(getPaintingColor());
            inventorySubs = getInventory().addChangedListener(this::updateInventorySubscription);
            inventory.setPriority(priority);
            circuitInventory.setPriority(priority);
        }
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (inventorySubs != null) {
            inventorySubs.unsubscribe();
            inventorySubs = null;
        }
    }

    @Override
    public void onPaintingColorChanged(int color) {
        getHandlerUnit().setColor(color, true);
    }

    @Override
    public void setDistinct(boolean distinct) {
        isDistinct = (io != IO.OUT && distinct);
        getHandlerUnit().setDistinctAndNotify(isDistinct);
    }

    protected void setPriority(int priority) {
        if (priority == Integer.MIN_VALUE) return;
        this.priority = priority;
        inventory.setPriority(priority);
        circuitInventory.setPriority(priority);
        RecipeHandlerUnit.notify(this);
    }

    @Override
    public boolean hasInputLimitConfig() {
        return io != IO.OUT && IInputLimitableMachine.configurable(inventory.storage);
    }

    @Override
    public void setInputLimit(boolean inputLimit) {
        if (io != IO.OUT) IInputLimitableMachine.limit(inputLimit, inventory.storage);
    }

    @Override
    public int tintColor(int index) {
        if (index == 9) return getRealColor();
        return -1;
    }

    //////////////////////////////////////
    // ******** Auto IO *********//
    //////////////////////////////////////
    @Override
    public void onNeighborChanged(Block block, BlockPos fromPos, boolean isMoving) {
        super.onNeighborChanged(block, fromPos, isMoving);
        updateInventorySubscription();
    }

    @Override
    public void onRotated(Direction oldFacing, Direction newFacing) {
        super.onRotated(oldFacing, newFacing);
        updateInventorySubscription(newFacing);
    }

    protected void updateInventorySubscription() {
        updateInventorySubscription(getFrontFacing());
    }

    protected void updateInventorySubscription(Direction newFacing) {
        if (isWorkingEnabled() && ((io == IO.OUT && !getInventory().isEmpty()) || io == IO.IN) && holder.blockEntityDirectionCache.shouldSubscribeToAdjacent(getLevel(), getPos(), newFacing, AEKeyTypes.ITEMS, io.neighbourAccess())) {
            autoIOSubs = subscribeServerTick(autoIOSubs, autoIOMonitor, 20);
        } else if (autoIOSubs != null) {
            autoIOSubs.cancel();
            autoIOSubs = null;
        }
    }

    protected void autoIO() {
        if (isWorkingEnabled()) {
            if (io == IO.OUT) {
                getInventory().exportToNearby(getFrontFacing());
            } else if (io == IO.IN) {
                getInventory().importFromNearby(getFrontFacing());
            }
        }
        updateInventorySubscription();
    }

    @Override
    public void setWorkingEnabled(boolean workingEnabled) {
        super.setWorkingEnabled(workingEnabled);
        updateInventorySubscription();
    }

    @Override
    public boolean isAutoOutputtingItems(Direction side) {
        return io == IO.OUT && isWorkingEnabled() && getFrontFacing() == side;
    }

    @Override
    protected InteractionResult onScrewdriverClick(Player playerIn, InteractionHand hand, Direction gridSide, BlockHitResult hitResult) {
        InteractionResult superResult = super.onScrewdriverClick(playerIn, hand, gridSide, hitResult);
        if (superResult != InteractionResult.PASS) return superResult;
        if (io == IO.BOTH) return InteractionResult.PASS;
        if (playerIn.isShiftKeyDown()) {
            if (swapIO()) {
                return InteractionResult.sidedSuccess(playerIn.level().isClientSide);
            }
        }
        return InteractionResult.PASS;
    }

    public boolean swapIO() {
        BlockPos blockPos = getHolder().pos();
        MachineDefinition newDefinition = null;
        if (io == IO.IN) {
            newDefinition = GTMachines.ITEM_EXPORT_BUS[this.getTier()];
        } else if (io == IO.OUT) {
            newDefinition = GTMachines.ITEM_IMPORT_BUS[this.getTier()];
        }
        if (newDefinition == null) return false;
        BlockState newBlockState = newDefinition.get().defaultBlockState();
        getLevel().setBlockAndUpdate(blockPos, newBlockState);
        if (getLevel().getBlockEntity(blockPos) instanceof MetaMachineBlockEntity newHolder) {
            if (newHolder.getMetaMachine() instanceof ItemBusPartMachine newMachine) {
                // We don't set the circuit or distinct busses, since
                // that doesn't make sense on an output bus.
                // Furthermore, existing inventory items
                // and conveyors will drop to the floor on block override.
                newMachine.setFrontFacing(this.getFrontFacing());
                newMachine.setUpwardsFacing(this.getUpwardsFacing());
                newMachine.setPaintingColor(this.getPaintingColor());
            }
        }
        return true;
    }

    //////////////////////////////////////
    // ********** GUI ***********//

    //////////////////////////////////////
    public void attachConfigurators(ConfiguratorPanel configuratorPanel) {
        if (this.io == IO.OUT) {
            IDistinctPart.super.superAttachConfigurators(configuratorPanel);
        } else if (this.io == IO.IN) {
            IDistinctPart.super.attachConfigurators(configuratorPanel);
            IInputLimitableMachine.super.attachConfigurators(configuratorPanel);
            configuratorPanel.attachConfigurators(new CircuitFancyConfigurator(circuitInventory.storage));
        }
        attachRecipeHandlingConfigurator(configuratorPanel);
    }

    @Override
    public void attachSideTabs(TabsWidget sideTabs) {
        super.attachSideTabs(sideTabs);
        sideTabs.attachSubTab(io == IO.OUT ? IFilteredHandler.createOutputPriorityConfigurator(this::getPriority, this::setPriority) : IFilteredHandler.createInputPriorityConfigurator(this::getPriority, this::setPriority));
    }

    @Override
    public Widget createUIWidget() {
        return HatchViews.page(HatchViews.items(getInventory().storage, io));
    }

    public boolean isInputLimit() {
        return IInputLimitableMachine.limited(inventory.storage);
    }
}
