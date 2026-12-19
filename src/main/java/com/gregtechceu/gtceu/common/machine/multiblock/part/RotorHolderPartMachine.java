package com.gregtechceu.gtceu.common.machine.multiblock.part;

import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.IInteractedMachine;
import com.gregtechceu.gtceu.api.machine.feature.IMachineLife;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.machine.feature.ITieredMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMaintenanceMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IRotorHolderMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IWorkableMultiController;
import com.gregtechceu.gtceu.api.machine.multiblock.part.WorkableTieredPartMachine;
import com.gregtechceu.gtceu.api.machine.trait.ICapabilityTrait;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableContentHandler;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.recipe.handler.IRecipeHandler;
import com.gregtechceu.gtceu.api.transfer.key.IKeyHandler;
import com.gregtechceu.gtceu.api.transfer.key.StackInventory;
import com.gregtechceu.gtceu.common.data.GTDamageTypes;
import com.gregtechceu.gtceu.common.item.TurbineRotorBehaviour;
import com.gregtechceu.gtceu.uipro.elements.ItemSlot;
import com.gregtechceu.gtceu.uipro.styletemplate.UITheme;
import com.gregtechceu.gtceu.uiwidgets.inventory.HatchViews;

import com.lowdragmc.lowdraglib.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.syncdata.ISubscription;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AEKeyTypes;
import com.gto.datasynclib.annotations.SaveToDisk;
import com.gto.datasynclib.annotations.SyncToClient;
import com.gto.recipesearch.IntLongMap;
import com.suried.gtoutils.schedule.Task;
import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class RotorHolderPartMachine extends WorkableTieredPartMachine implements IMachineLife, IRotorHolderMachine, IInteractedMachine {

    @SaveToDisk
    public final RotorInventory inventory;
    @Getter
    public final int maxRotorHolderSpeed;
    @Getter
    @SaveToDisk
    @SyncToClient(listener = "onRotorSpeedChanged")
    public int rotorSpeed;
    @Setter
    @SaveToDisk
    @SyncToClient(scheduleUpdate = true)
    @Nullable
    public Material rotorMaterial = null;
    @Nullable
    protected Task rotorSpeedSubs;
    @Nullable
    protected ISubscription rotorInvSubs;

    public RotorHolderPartMachine(MetaMachineBlockEntity holder, int tier) {
        super(holder, tier);
        this.inventory = new RotorInventory(this);
        this.inventory.storage.setFilter(i -> TurbineRotorBehaviour.getBehaviour(i) != null);
        this.maxRotorHolderSpeed = 2000 + 1000 * tier;
    }

    //////////////////////////////////////
    // ***** Initialization ******//
    //////////////////////////////////////

    @Override
    public void onMachineRemoved() {
        clearInventory(inventory.storage);
    }

    @Override
    public int tintColor(int index) {
        if (index == 2) {
            var material = getRotorMaterial();
            return material == null ? -1 : material.getMaterialARGB();
        }
        return super.tintColor(index);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (!isRemote()) {
            if (rotorSpeed < 0) setRotorSpeed(0);
            updateRotorSubscription();
            rotorInvSubs = this.inventory.addChangedListener(this::onRotorInventoryChanged);
        }
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (rotorInvSubs != null) {
            rotorInvSubs.unsubscribe();
        }
    }

    @Override
    public boolean canShared() {
        return false;
    }

    //////////////////////////////////////
    // ****** Rotor Holder ******//
    //////////////////////////////////////
    @Override
    @Nullable
    public Material getRotorMaterial() {
        return rotorMaterial;
    }

    private void onRotorInventoryChanged() {
        var stack = getRotorStack();
        var rotorBehaviour = TurbineRotorBehaviour.getBehaviour(stack);
        if (rotorBehaviour != null) {
            this.rotorMaterial = rotorBehaviour.getPartMaterial(stack);
        } else {
            this.rotorMaterial = null;
        }
        for (var controller : getControllers()) {
            if (controller instanceof IRecipeLogicMachine recipeLogicMachine) {
                recipeLogicMachine.getRecipeLogic().updateTickSubscription();
            }
        }
    }

    @Override
    public boolean hasRotor() {
        return !inventory.storage.getStackInSlot(0).isEmpty();
    }

    public boolean isRotorSlotLocked() {
        return rotorSpeed > 0 && hasRotor();
    }

    protected void updateRotorSubscription() {
        if (rotorSpeed != 0) {
            rotorSpeedSubs = subscribeServerTick(rotorSpeedSubs, this::updateRotorSpeed);
        } else if (rotorSpeedSubs != null) {
            rotorSpeedSubs.cancel();
            rotorSpeedSubs = null;
        }
    }

    private void updateRotorSpeed() {
        if (isFormed() && getController() instanceof IWorkableMultiController workable) {
            if (workable.getRecipeLogic().isWorking()) return;
        }
        if (!hasRotor()) {
            setRotorSpeed(0);
        } else {
            setRotorSpeed(rotorSpeed - SPEED_DECREMENT);
        }
        updateRotorSubscription();
    }

    @Override
    public void setRotorSpeed(int rotorSpeed) {
        int oldSpeed = this.rotorSpeed;
        this.rotorSpeed = Math.max(0, Math.min(rotorSpeed, maxRotorHolderSpeed));
        if ((oldSpeed > 0) != (this.rotorSpeed > 0)) {
            requestSync();
        }
    }

    @SuppressWarnings("unused")
    private void onRotorSpeedChanged(int newSpeed, int oldSpeed) {
        if ((oldSpeed > 0) != (newSpeed > 0)) {
            scheduleRenderUpdate();
        }
    }

    @Override
    public void onWorking(IWorkableMultiController controller) {
        if (rotorSpeed < maxRotorHolderSpeed) {
            setRotorSpeed(rotorSpeed + SPEED_INCREMENT);
            updateRotorSubscription();
        }
        if (getOffsetTimer() % 20 == 0) {
            var numMaintenanceProblems = 0;
            if (isFormed() && getController() instanceof IMaintenanceMachine maintenance) {
                numMaintenanceProblems = maintenance.getNumMaintenanceProblems();
            }
            damageRotor(1 + numMaintenanceProblems);
        }
        super.onWorking(controller);
    }

    public int getTierDifference() {
        if (isFormed() && getController() instanceof ITieredMachine tieredMachine) {
            return getTier() - tieredMachine.getTier();
        }
        return -1;
    }

    @Override
    public ItemStack getRotorStack() {
        return inventory.storage.getStackInSlot(0);
    }

    @Override
    public void setRotorStack(ItemStack rotorStack) {
        inventory.storage.setStackInSlot(0, rotorStack);
        inventory.notifyListeners();
    }

    public InteractionResult onUse(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!isRemote() && isRotorSlotLocked() && !player.isCreative()) {
            player.hurt(GTDamageTypes.TURBINE.source(level), TurbineRotorBehaviour.getBehaviour(getRotorStack()).getDamage(getRotorStack()));
            return InteractionResult.FAIL;
        }
        return InteractionResult.PASS;
    }

    //////////////////////////////////////
    // ********** GUI ***********//
    //////////////////////////////////////
    @Override
    public Widget createUIWidget() {
        var slot = ItemSlot.of(inventory.storage, 0).disabled(this::isRotorSlotLocked, null);
        slot.setBackgroundTexture(new GuiTextureGroup(UITheme.ITEM_SLOT, GuiTextures.TURBINE_OVERLAY));
        return HatchViews.page(slot);
    }

    public static class RotorInventory extends NotifiableContentHandler implements IRecipeHandler, ICapabilityTrait, IKeyHandler<AEItemKey> {

        @SaveToDisk
        public final StackInventory storage;

        public RotorInventory(MetaMachine machine) {
            super(machine, IO.NONE);
            this.storage = new StackInventory(1);
            storage.setOnContentsChanged(this::onContentsChanged);
        }

        @Override
        public int operationTime() {
            return storage.operationTime();
        }

        @Override
        public boolean isDirectKey() {
            return false;
        }

        @Override
        public void fillSearchMap(@NotNull GTRecipeType type, @NotNull IntLongMap map) {}

        @Override
        public boolean updateEmpty() {
            return storage.isEmpty();
        }

        @Override
        public AEKeyType keyType() {
            return AEKeyTypes.ITEMS;
        }

        @Override
        public int size() {
            return storage.size;
        }

        @Override
        public @Nullable AEItemKey keyAt(int slot) {
            return storage.keyAt(slot);
        }

        @Override
        public long amountAt(int slot) {
            return storage.amountAt(slot);
        }

        @Override
        public long slotLimit(int slot) {
            return storage.slotLimit(slot);
        }

        @Override
        public long insert(int slot, AEItemKey key, long amount, boolean simulate) {
            return canCapInput() ? storage.insert(slot, key, amount, simulate) : 0;
        }

        @Override
        public long extract(int slot, AEItemKey key, long amount, boolean simulate) {
            return canCapOutput() ? storage.extract(slot, key, amount, simulate) : 0;
        }
    }
}
