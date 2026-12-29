package com.gregtechceu.gtceu.common.machine.steam;

import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.capability.IMiner;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.widget.PredicatedImageWidget;
import com.gregtechceu.gtceu.api.gui.widget.SlotWidget;
import com.gregtechceu.gtceu.api.machine.feature.IAutoOutput;
import com.gregtechceu.gtceu.api.machine.feature.IDataInfoProvider;
import com.gregtechceu.gtceu.api.machine.feature.IExhaustVentMachine;
import com.gregtechceu.gtceu.api.machine.feature.IFancyUIMachine;
import com.gregtechceu.gtceu.api.machine.steam.SteamWorkableMachine;
import com.gregtechceu.gtceu.api.machine.trait.EnchantmentSlotHandler;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableInventory;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.misc.TickTimeMonitor;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.transfer.forge.MenuItemAdapter;
import com.gregtechceu.gtceu.common.data.GTTickTimeMonitors;
import com.gregtechceu.gtceu.common.item.PortableScannerBehavior;
import com.gregtechceu.gtceu.common.machine.trait.miner.SteamMinerLogic;
import com.gregtechceu.gtceu.data.lang.LangHandler;
import com.gregtechceu.gtceu.uipro.styletemplate.MachineEra;
import com.gregtechceu.gtceu.uipro.styletemplate.UISizes;
import com.gregtechceu.gtceu.uipro.window.MachineWindow;
import com.gregtechceu.gtceu.uiwidgets.recipe.RecipeMachinePage;

import com.lowdragmc.lowdraglib.gui.modular.ModularUI;
import com.lowdragmc.lowdraglib.gui.widget.ComponentPanelWidget;
import com.lowdragmc.lowdraglib.gui.widget.ImageWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import com.lowdragmc.lowdraglib.syncdata.ISubscription;

import net.minecraft.ChatFormatting;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.fluids.FluidType;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKeyTypes;
import appeng.api.storage.StorageAccess;
import com.gto.datasynclib.annotations.SaveToDisk;
import com.gto.datasynclib.annotations.SyncToClient;
import com.suried.gtoutils.schedule.SchedulerRegistry;
import com.suried.gtoutils.schedule.Task;
import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class SteamMinerMachine extends SteamWorkableMachine implements IMiner, IExhaustVentMachine, IFancyUIMachine, IDataInfoProvider, IAutoOutput {

    @Getter
    @Setter
    @SaveToDisk(defaultValue = "false")
    @SyncToClient
    private boolean needsVenting;
    @SaveToDisk
    public final NotifiableInventory<AEItemKey> importItems;
    @SaveToDisk
    public final NotifiableInventory<AEItemKey> exportItems;
    @Getter
    @SaveToDisk
    protected final EnchantmentSlotHandler enchantmentSlot;
    private final int inventorySize;
    private final int energyPerTick;
    @Nullable
    protected Task autoOutputSubs;
    protected final TickTimeMonitor autoOutputMonitor = holder.monitorTick(GTTickTimeMonitors.AUTO_OUTPUT, this::autoOutput);
    @Nullable
    protected ISubscription exportItemSubs;

    public SteamMinerMachine(MetaMachineBlockEntity holder, boolean isHighPressure, int speed, int maximumRadius, int fortune, int energyPerTick) {
        super(holder, isHighPressure, fortune, speed, maximumRadius);
        this.inventorySize = 4;
        this.energyPerTick = energyPerTick;
        this.importItems = createImportItemHandler();
        this.exportItems = createExportItemHandler();
        this.enchantmentSlot = new EnchantmentSlotHandler(this);
    }

    @Override
    public boolean supportLockRecipe() {
        return false;
    }

    //////////////////////////////////////
    // ***** Initialization ******//
    //////////////////////////////////////
    @Override
    public RecipeLogic createRecipeLogic(Object... args) {
        if (args.length > 2 && args[args.length - 3] instanceof Integer fortune && args[args.length - 2] instanceof Integer speed && args[args.length - 1] instanceof Integer maxRadius) {
            return new SteamMinerLogic(this, fortune, speed, maxRadius);
        }
        throw new IllegalArgumentException("MinerMachine need args [fortune, speed, maximumRadius] for initialization");
    }

    @Override
    public SteamMinerLogic getRecipeLogic() {
        return (SteamMinerLogic) super.getRecipeLogic();
    }

    @Override
    protected NotifiableInventory<AEFluidKey> createSteamTank(Object... args) {
        return NotifiableInventory.fluids(this, 1, 16 * FluidType.BUCKET_VOLUME, IO.NONE, IO.IN);
    }

    protected NotifiableInventory<AEItemKey> createImportItemHandler(@SuppressWarnings("unused") Object... args) {
        return NotifiableInventory.items(this, 0, IO.IN);
    }

    protected NotifiableInventory<AEItemKey> createExportItemHandler(@SuppressWarnings("unused") Object... args) {
        return NotifiableInventory.items(this, inventorySize, IO.OUT);
    }

    @Override
    public void onMachineRemoved() {
        getRecipeLogic().onRemove();
        clearInventory(exportItems.storage);
    }

    @Override
    public void onNeighborChanged(Block block, BlockPos fromPos, boolean isMoving) {
        super.onNeighborChanged(block, fromPos, isMoving);
        updateAutoOutputSubscription();
        getRecipeLogic().updateTickSubscription();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (getLevel() instanceof ServerLevel serverLevel) {
            SchedulerRegistry.of(serverLevel).schedule(this::updateAutoOutputSubscription);
            exportItemSubs = exportItems.addChangedListener(this::updateAutoOutputSubscription);
        }
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (exportItemSubs != null) {
            exportItemSubs.unsubscribe();
            exportItemSubs = null;
        }
    }

    //////////////////////////////////////
    // ********** LOGIC **********//
    //////////////////////////////////////
    protected void updateAutoOutputSubscription() {
        var outputFacingItems = getFrontFacing();
        if (!exportItems.isEmpty() && holder.blockEntityDirectionCache.shouldSubscribeToAdjacent(getLevel(), getPos(), outputFacingItems, AEKeyTypes.ITEMS, StorageAccess.INSERT)) {
            autoOutputSubs = subscribeServerTick(autoOutputSubs, autoOutputMonitor, 40);
        } else if (autoOutputSubs != null) {
            autoOutputSubs.cancel();
            autoOutputSubs = null;
        }
    }

    protected void autoOutput() {
        exportItems.exportToNearby(getFrontFacing());
        updateAutoOutputSubscription();
    }

    @Override
    public boolean isAutoOutputtingItems(Direction side) {
        return getFrontFacing() == side;
    }

    //////////////////////////////////////
    // *********** GUI ***********//
    //////////////////////////////////////
    @Override
    public ModularUI createUI(Player entityPlayer) {
        return MachineWindow.createUI(this, this, entityPlayer);
    }

    @Override
    public ResourceLocation getWindowSkin() {
        return MachineEra.steam(isHighPressure()).getSkin();
    }

    @Override
    public Widget createUIWidget() {
        int rowSize = (int) Math.sqrt(inventorySize);
        var group = new WidgetGroup(0, 0, UISizes.CONTENT_WIDTH, 96);
        group.addWidget(new ImageWidget(0, 0, 105, 75, MachineEra.steam(isHighPressure()).getScreen()));
        group.addWidget(new ComponentPanelWidget(10, 9, this::addDisplayText).setMaxWidthLimit(84));
        group.addWidget(new ComponentPanelWidget(60, 9, this::addDisplayText2).setMaxWidthLimit(84));
        var exportAdapter = new MenuItemAdapter(exportItems.storage);
        for (int y = 0; y < rowSize; y++) {
            for (int x = 0; x < rowSize; x++) {
                int index = y * rowSize + x;
                group.addWidget(new SlotWidget(exportAdapter, index, 135 - rowSize * 9 + x * 18, 2 + y * 18, true, false).setBackgroundTexture(GuiTextures.SLOT_STEAM.get(isHighPressure())));
            }
        }
        // 附魔槽：放附魔书，提供时运 / 效率（精准与时运互斥）
        group.addWidget(new SlotWidget(enchantmentSlot.getStorage(), 0, 0, 78, true, true)
                .setBackgroundTexture(GuiTextures.SLOT_STEAM.get(isHighPressure()))
                .setHoverTooltips(LangHandler.getMultiLang("gtceu.gui.enchantment_slot.tooltip").toArray(Component[]::new)));
        group.addWidget(new PredicatedImageWidget(43, 28, 18, 18, GuiTextures.INDICATOR_NO_STEAM.get(isHighPressure())).setPredicate(() -> !drainSteam(true)));
        return RecipeMachinePage.page(group);
    }

    void addDisplayText(List<Component> textList) {
        int workingArea = IMiner.getWorkingArea(getRecipeLogic().getCurrentRadius());
        textList.add(Component.translatable("gtceu.machine.miner.startx", this.getRecipeLogic().getX()));
        textList.add(Component.translatable("gtceu.machine.miner.starty", this.getRecipeLogic().getY()));
        textList.add(Component.translatable("gtceu.machine.miner.startz", this.getRecipeLogic().getZ()));
        textList.add(Component.translatable("gtceu.universal.tooltip.working_area", workingArea, workingArea));
        if (this.getRecipeLogic().isDone()) textList.add(Component.translatable("gtceu.multiblock.large_miner.done").withStyle(ChatFormatting.GREEN));
        else if (this.getRecipeLogic().isWorking()) textList.add(Component.translatable("gtceu.multiblock.large_miner.working").withStyle(ChatFormatting.GOLD));
        else if (!this.isWorkingEnabled()) textList.add(Component.translatable("gtceu.multiblock.work_paused"));
        if (getRecipeLogic().isInventoryFull()) textList.add(Component.translatable("gtceu.multiblock.large_miner.invfull").withStyle(ChatFormatting.RED));
        if (isVentingBlocked()) textList.add(Component.translatable("gtceu.multiblock.large_miner.vent").withStyle(ChatFormatting.RED));
        else if (!drainSteam(true)) textList.add(Component.translatable("gtceu.multiblock.large_miner.steam").withStyle(ChatFormatting.RED));
    }

    void addDisplayText2(List<Component> textList) {
        textList.add(Component.translatable("gtceu.machine.miner.minex", this.getRecipeLogic().getMineX()));
        textList.add(Component.translatable("gtceu.machine.miner.miney", this.getRecipeLogic().getMineY()));
        textList.add(Component.translatable("gtceu.machine.miner.minez", this.getRecipeLogic().getMineZ()));
    }

    public boolean drainInput(boolean simulate) {
        if (drainSteam(simulate)) return true;
        if (!isRemote()) setIdleReason(Component.translatable(isVentingBlocked() ? "gtceu.issue.vent_blocked" : "gtceu.issue.steam_short"));
        return false;
    }

    private boolean drainSteam(boolean simulate) {
        long stored = steamTank.storage.amountAt(0);
        // 附魔会抬高耗汽；蒸汽不够时按比例削弱效果，而不是直接停机
        long cost = getRecipeLogic().resolveEnchantmentCost(energyPerTick, stored);
        long resultSteam = stored - cost;
        if (!this.isVentingBlocked() && resultSteam >= 0L && resultSteam <= steamTank.storage.slotLimit(0)) {
            if (!simulate) {
                var steam = steamTank.storage.keyAt(0);
                if (steam != null) steamTank.storage.extract(0, steam, cost, false);
            }
            return true;
        }
        return false;
    }

    @Override
    public Direction getVentingDirection() {
        return Direction.UP;
    }

    @Override
    public void markVentingComplete() {
        this.needsVenting = false;
    }

    @Override
    public float getVentingDamage() {
        return isHighPressure() ? 12.0F : 6.0F;
    }

    @Override
    public List<Component> getDataInfo(PortableScannerBehavior.DisplayMode mode) {
        if (mode == PortableScannerBehavior.DisplayMode.SHOW_ALL || mode == PortableScannerBehavior.DisplayMode.SHOW_MACHINE_INFO) {
            int workingArea = IMiner.getWorkingArea(getRecipeLogic().getCurrentRadius());
            return Collections.singletonList(Component.translatable("gtceu.universal.tooltip.working_area", workingArea, workingArea));
        }
        return new ArrayList<>();
    }
}
