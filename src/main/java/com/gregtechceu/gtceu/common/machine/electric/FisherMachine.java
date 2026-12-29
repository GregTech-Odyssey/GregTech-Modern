package com.gregtechceu.gtceu.common.machine.electric;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.IWorkable;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.item.tool.GTToolType;
import com.gregtechceu.gtceu.api.machine.TieredEnergyMachine;
import com.gregtechceu.gtceu.api.machine.feature.IAutoOutputItem;
import com.gregtechceu.gtceu.api.machine.feature.IFancyUIMachine;
import com.gregtechceu.gtceu.api.machine.feature.IMachineLife;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableInventory;
import com.gregtechceu.gtceu.api.misc.TickTimeMonitor;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.transfer.key.StackInventory;
import com.gregtechceu.gtceu.common.data.GTTickTimeMonitors;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.data.lang.LangHandler;
import com.gregtechceu.gtceu.uipro.UIElement;
import com.gregtechceu.gtceu.uipro.elements.IconToggle;
import com.gregtechceu.gtceu.uipro.elements.ItemSlot;
import com.gregtechceu.gtceu.uipro.elements.SlotGrid;
import com.gregtechceu.gtceu.uipro.styletemplate.UISizes;
import com.gregtechceu.gtceu.uipro.styletemplate.UITheme;
import com.gregtechceu.gtceu.uiwidgets.inventory.HatchViews;

import com.lowdragmc.lowdraglib.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib.gui.texture.ResourceTexture;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.syncdata.ISubscription;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKeyTypes;
import appeng.api.storage.StorageAccess;
import com.gto.datasynclib.annotations.SaveToDisk;
import com.gto.datasynclib.annotations.SyncToClient;
import com.suried.gtoutils.schedule.SchedulerRegistry;
import com.suried.gtoutils.schedule.Task;
import dev.vfyjxf.taffy.style.AlignContent;
import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class FisherMachine extends TieredEnergyMachine implements IAutoOutputItem, IFancyUIMachine, IMachineLife, IWorkable {

    @Getter
    @SaveToDisk
    @SyncToClient(scheduleUpdate = true)
    @Nullable
    protected Direction outputFacingItems;
    @Getter
    @SaveToDisk
    @SyncToClient(scheduleUpdate = true)
    protected boolean autoOutputItems;
    @SaveToDisk
    protected final NotifiableInventory<AEItemKey> cache;
    @Getter
    @SaveToDisk
    protected boolean allowInputFromOutputSideItems;
    @SaveToDisk
    protected final NotifiableInventory<AEItemKey> baitHandler;
    @Getter
    @SaveToDisk
    protected final StackInventory chargerInventory;
    @Nullable
    protected Task autoOutputSubs;
    protected final TickTimeMonitor autoOutputMonitor = holder.monitorTick(GTTickTimeMonitors.AUTO_OUTPUT, this::checkAutoOutput);
    @Nullable
    private final TickTimeMonitor chargeMonitor = holder.monitorTick(GTTickTimeMonitors.CHARGE, this::chargeBattery);
    protected Task batterySubs;
    @Nullable
    private final TickTimeMonitor fishingMonitor = holder.monitorTick(GTTickTimeMonitors.FISHING, this::fishingUpdate);
    protected Task fishingSubs;
    @Nullable
    protected ISubscription exportItemSubs;
    @Nullable
    protected ISubscription energySubs;
    @Nullable
    protected ISubscription baitSubs;
    private final long energyPerTick;
    private final int inventorySize;
    @Getter
    public final int maxProgress;
    @Getter
    @SaveToDisk
    private int progress = 0;
    @Getter
    @Setter
    @SaveToDisk
    @SyncToClient
    private boolean isWorkingEnabled = true;
    @Getter
    @SaveToDisk
    private boolean active = false;
    public static final int WATER_CHECK_SIZE = 5;
    private static final ItemStack fishingRod = new ItemStack(Items.FISHING_ROD);
    private boolean hasWater = false;
    @Getter
    @Setter
    @SaveToDisk
    @SyncToClient
    protected boolean junkEnabled = true;

    public FisherMachine(MetaMachineBlockEntity holder, int tier, Object... ignoredArgs) {
        super(holder, tier);
        this.inventorySize = (tier + 1) * (tier + 1);
        this.maxProgress = calcMaxProgress(tier);
        this.energyPerTick = GTValues.V[tier - 1];
        this.cache = createCacheItemHandler();
        this.baitHandler = createBaitItemHandler();
        this.chargerInventory = createChargerItemHandler();
        setOutputFacingItems(getFrontFacing());
    }

    //////////////////////////////////////
    // ***** Initialization *****//
    //////////////////////////////////////
    protected StackInventory createChargerItemHandler() {
        var handler = new StackInventory();
        handler.setFilter(item -> GTCapabilityHelper.getElectricItem(item) != null || (ConfigHolder.INSTANCE.compat.energy.nativeEUToFE && GTCapabilityHelper.getForgeEnergyItem(item) != null));
        return handler;
    }

    protected NotifiableInventory<AEItemKey> createCacheItemHandler() {
        return NotifiableInventory.items(this, inventorySize, IO.BOTH, IO.OUT);
    }

    protected NotifiableInventory<AEItemKey> createBaitItemHandler() {
        var handler = NotifiableInventory.items(this, 1, IO.BOTH, IO.IN);
        handler.setFilter(key -> key instanceof AEItemKey item && item.getItem() == Items.STRING);
        return handler;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (isRemote()) return;
        if (getLevel() instanceof ServerLevel serverLevel) SchedulerRegistry.of(serverLevel).schedule(this::updateAutoOutputSubscription);
        exportItemSubs = cache.addChangedListener(this::updateAutoOutputSubscription);
        energySubs = energyContainer.addChangedListener(() -> {
            this.updateBatterySubscription();
            this.updateFishingUpdateSubscription();
        });
        baitSubs = baitHandler.addChangedListener(this::updateFishingUpdateSubscription);
        chargerInventory.setOnContentsChanged(this::updateBatterySubscription);
        this.updateFishingUpdateSubscription();
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (energySubs != null) {
            energySubs.unsubscribe();
            energySubs = null;
        }
        if (exportItemSubs != null) {
            exportItemSubs.unsubscribe();
            exportItemSubs = null;
        }
        if (baitSubs != null) {
            baitSubs.unsubscribe();
            baitSubs = null;
        }
    }

    @Override
    public boolean shouldWeatherOrTerrainExplosion() {
        return false;
    }

    @Override
    public void onMachineRemoved() {
        clearInventory(chargerInventory);
        clearInventory(baitHandler.storage);
        clearInventory(cache.storage);
    }

    public static int calcMaxProgress(int tier) {
        return (int) (800.0 - 170 * ((double) tier - 1.0) + (((double) Math.max(0, tier - 4) / 0.012)));
    }

    //////////////////////////////////////
    // ********* Logic **********//
    //////////////////////////////////////
    public void updateFishingUpdateSubscription() {
        var bait = this.baitHandler.storage.keyAt(0);
        if (drainEnergy(true) && bait != null && bait.getItem() == Items.STRING && isWorkingEnabled) {
            fishingSubs = subscribeServerTick(fishingSubs, fishingMonitor);
            active = true;
            return;
        } else if (fishingSubs != null) {
            fishingSubs.cancel();
            fishingSubs = null;
            active = false;
        }
        progress = 0;
    }

    private void updateHasWater() {
        for (int x = 0; x < WATER_CHECK_SIZE; x++) for (int z = 0; z < WATER_CHECK_SIZE; z++) {
            BlockPos waterCheckPos = getPos().below().offset(x - WATER_CHECK_SIZE / 2, 0, z - WATER_CHECK_SIZE / 2);
            if (!getLevel().getBlockState(waterCheckPos).getFluidState().is(Fluids.WATER)) {
                hasWater = false;
                return;
            }
        }
        hasWater = true;
    }

    public void fishingUpdate() {
        if (this.getOffsetTimer() % maxProgress == 0L) updateHasWater();
        if (!hasWater) return;
        drainEnergy(false);
        if (progress >= maxProgress) {
            LootTable lootTable = getLevel().getServer().getLootData().getLootTable(BuiltInLootTables.FISHING);
            if (!this.junkEnabled) {
                lootTable = getLevel().getServer().getLootData().getLootTable(BuiltInLootTables.FISHING_FISH);
            }
            class SimulatedFishingHook extends FishingHook {

                SimulatedFishingHook(Level level) {
                    super(EntityType.FISHING_BOBBER, level);
                }

                @Override
                public boolean isOpenWaterFishing() {
                    return true;
                }
            }
            var simulatedHook = new SimulatedFishingHook(getLevel());
            LootParams lootContext = new LootParams.Builder((ServerLevel) getLevel()).withOptionalParameter(LootContextParams.THIS_ENTITY, simulatedHook).withParameter(LootContextParams.TOOL, fishingRod).withParameter(LootContextParams.ORIGIN, new Vec3(getPos().getX(), getPos().getY(), getPos().getZ())).create(LootContextParamSets.FISHING);
            NonNullList<ItemStack> generatedLoot = NonNullList.create();
            generatedLoot.addAll(lootTable.getRandomItems(lootContext));
            boolean useBait = false;
            for (ItemStack itemStack : generatedLoot) useBait |= tryFillCache(itemStack);
            var bait = this.baitHandler.storage.keyAt(0);
            if (useBait && bait != null) this.baitHandler.storage.extract(0, bait, junkEnabled ? 1 : 2, false);
            updateFishingUpdateSubscription();
            progress = -1;
        }
        progress++;
    }

    private boolean tryFillCache(ItemStack stack) {
        var key = AEItemKey.of(stack);
        if (key == null) return false;
        var storage = cache.storage;
        for (int i = 0; i < storage.size(); i++) {
            if (storage.insert(i, key, stack.getCount(), false) > 0) {
                return true;
            }
        }
        return false;
    }

    public boolean drainEnergy(boolean simulate) {
        long resultEnergy = energyContainer.getEnergyStored() - energyPerTick;
        if (resultEnergy >= 0L && resultEnergy <= energyContainer.getEnergyCapacity()) {
            if (!simulate) energyContainer.removeEnergy(energyPerTick);
            return true;
        }
        return false;
    }

    //////////////////////////////////////
    // ******* Auto Output *******//
    //////////////////////////////////////
    @Override
    public void setAutoOutputItems(boolean allow) {
        this.autoOutputItems = allow;
        updateAutoOutputSubscription();
    }

    @Override
    public void setOutputFacingItems(@Nullable Direction outputFacing) {
        clearDirectionCache();
        this.outputFacingItems = outputFacing;
        updateAutoOutputSubscription();
    }

    protected void updateBatterySubscription() {
        if (energyContainer.dischargeOrRechargeEnergyContainers(chargerInventory, 0, true)) batterySubs = subscribeServerTick(batterySubs, chargeMonitor);
        else if (batterySubs != null) {
            batterySubs.cancel();
            batterySubs = null;
        }
    }

    protected void updateAutoOutputSubscription() {
        var outputFacing = getOutputFacingItems();
        if ((isAutoOutputItems() && !cache.isEmpty()) && outputFacing != null && holder.blockEntityDirectionCache.shouldSubscribeToAdjacent(getLevel(), getPos(), outputFacing, AEKeyTypes.ITEMS, StorageAccess.INSERT)) autoOutputSubs = subscribeServerTick(autoOutputSubs, autoOutputMonitor, 20);
        else if (autoOutputSubs != null) {
            autoOutputSubs.cancel();
            autoOutputSubs = null;
        }
    }

    protected void checkAutoOutput() {
        if (isAutoOutputItems() && getOutputFacingItems() != null) cache.exportToNearby(getOutputFacingItems());
        updateAutoOutputSubscription();
    }

    protected void chargeBattery() {
        if (!energyContainer.dischargeOrRechargeEnergyContainers(chargerInventory, 0, false)) updateBatterySubscription();
    }

    @Override
    public boolean isFacingValid(Direction facing) {
        if (facing == getOutputFacingItems()) {
            return false;
        }
        return super.isFacingValid(facing);
    }

    @Override
    public void onNeighborChanged(Block block, BlockPos fromPos, boolean isMoving) {
        super.onNeighborChanged(block, fromPos, isMoving);
        updateAutoOutputSubscription();
    }

    //////////////////////////////////////
    // ********** GUI ***********//
    //////////////////////////////////////
    @Override
    public Widget createUIWidget() {
        var energyBar = createEnergyBar().createDefault();
        var batterySlot = ItemSlot.of(chargerInventory, 0);
        batterySlot.setBackgroundTexture(new GuiTextureGroup(UITheme.ITEM_SLOT, GuiTextures.CHARGER_OVERLAY));
        batterySlot.setHoverTooltips(LangHandler.getMultiLang("gtceu.gui.charger_slot.tooltip", GTValues.VNF[getTier()], GTValues.VNF[getTier()]).toArray(Component[]::new));
        var energyGroup = new UIElement().layout(l -> l.column().gapAll(UISizes.GAP).alignCenter())
                .addChildren(energyBar, batterySlot);

        var baitSlot = ItemSlot.of(baitHandler.storage, 0);
        baitSlot.setBackgroundTexture(new GuiTextureGroup(UITheme.ITEM_SLOT, GuiTextures.STRING_SLOT_OVERLAY));
        var junkToggle = IconToggle.of(new ItemStackTexture(Items.NAME_TAG).scale(0.9F), this::isJunkEnabled, this::setJunkEnabled)
                .onOffTooltips(pressed -> LangHandler.getMultiLang("gtceu.gui.fisher_mode.tooltip", GTValues.VNF[getTier()], GTValues.VNF[getTier()]));
        var controlGroup = new UIElement().layout(l -> l.column().gapAll(UISizes.GAP).alignCenter())
                .addChildren(baitSlot, junkToggle);

        int rowSize = (int) Math.sqrt(inventorySize);
        var cacheGrid = SlotGrid.of(rowSize, inventorySize, i -> ItemSlot.of(cache.storage, i, true, false));

        var mainContent = new UIElement().layout(l -> l.row().gapAll(HatchViews.GROUP_GAP).alignCenter())
                .addChildren(controlGroup, cacheGrid);

        var centerContainer = new UIElement().layout(l -> l.flex(1).alignCenter().justifyContent(AlignContent.CENTER))
                .addChild(mainContent);

        var spacer = new UIElement().layout(l -> l.width(energyBar.getSize().width));

        var operations = new UIElement().layout(l -> l.row().width(UISizes.CONTENT_WIDTH).alignCenter())
                .addChildren(energyGroup, centerContainer, spacer);

        createEnergyBar().setupUI(operations, this);
        return HatchViews.page(operations);
    }

    //////////////////////////////////////
    // ******* Rendering ********//
    //////////////////////////////////////
    @Override
    public ResourceTexture sideTips(Player player, BlockPos pos, BlockState state, Set<GTToolType> toolTypes, Direction side) {
        if (toolTypes.contains(GTToolType.WRENCH)) {
            if (!player.isShiftKeyDown()) {
                if (!hasFrontFacing() || side != getFrontFacing()) {
                    return GuiTextures.TOOL_IO_FACING_ROTATION;
                }
            }
        } else if (toolTypes.contains(GTToolType.SCREWDRIVER)) {
            if (side == getOutputFacingItems()) {
                return GuiTextures.TOOL_ALLOW_INPUT;
            }
        } else if (toolTypes.contains(GTToolType.SOFT_MALLET)) {
            return this.isWorkingEnabled ? GuiTextures.TOOL_PAUSE : GuiTextures.TOOL_START;
        }
        return super.sideTips(player, pos, state, toolTypes, side);
    }

    //////////////////////////////////////
    // ******* Interactions ********//
    //////////////////////////////////////
    @Override
    protected InteractionResult onWrenchClick(Player playerIn, InteractionHand hand, Direction gridSide, BlockHitResult hitResult) {
        if (!playerIn.isShiftKeyDown() && !isRemote()) {
            var tool = playerIn.getItemInHand(hand);
            if (tool.getDamageValue() >= tool.getMaxDamage()) return InteractionResult.PASS;
            if (hasFrontFacing() && gridSide == getFrontFacing()) return InteractionResult.PASS;
            // important not to use getters here, which have different logic
            Direction itemFacing = this.outputFacingItems;
            if (gridSide != itemFacing) {
                // if it is a new side, move it
                setOutputFacingItems(gridSide);
            } else {
                // remove the output facing when wrenching the current one to disable it
                setOutputFacingItems(null);
            }
            return InteractionResult.sidedSuccess(playerIn.level().isClientSide);
        }
        return super.onWrenchClick(playerIn, hand, gridSide, hitResult);
    }

    public void setAllowInputFromOutputSideItems(final boolean allowInputFromOutputSideItems) {
        clearDirectionCache();
        this.allowInputFromOutputSideItems = allowInputFromOutputSideItems;
    }
}
