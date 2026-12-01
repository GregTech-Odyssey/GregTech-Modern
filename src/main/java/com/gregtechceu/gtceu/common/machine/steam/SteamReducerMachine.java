package com.gregtechceu.gtceu.common.machine.steam;

import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.capability.GTCapability;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.widget.TankWidget;
import com.gregtechceu.gtceu.api.machine.feature.IFancyUIMachine;
import com.gregtechceu.gtceu.api.machine.feature.IInteractedMachine;
import com.gregtechceu.gtceu.api.machine.steam.SteamMachine;
import com.gregtechceu.gtceu.api.machine.steam.SteamPressure;
import com.gregtechceu.gtceu.api.machine.steam.SteamTransfer;
import com.gregtechceu.gtceu.api.machine.trait.ExhaustSteamContainer;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableInventory;
import com.gregtechceu.gtceu.api.machine.trait.SteamContainer;
import com.gregtechceu.gtceu.api.misc.TickTimeMonitor;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.transfer.forge.ForgeFluidAdapter;
import com.gregtechceu.gtceu.common.data.GTTickTimeMonitors;
import com.gregtechceu.gtceu.uipro.styletemplate.MachineEra;
import com.gregtechceu.gtceu.uipro.styletemplate.UISizes;
import com.gregtechceu.gtceu.uipro.window.MachineWindow;
import com.gregtechceu.gtceu.uiwidgets.recipe.RecipeMachinePage;
import com.gregtechceu.gtceu.utils.FormattingUtil;

import com.lowdragmc.lowdraglib.gui.modular.ModularUI;
import com.lowdragmc.lowdraglib.gui.texture.ProgressTexture;
import com.lowdragmc.lowdraglib.gui.widget.ComponentPanelWidget;
import com.lowdragmc.lowdraglib.gui.widget.ImageWidget;
import com.lowdragmc.lowdraglib.gui.widget.ProgressWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import com.lowdragmc.lowdraglib.syncdata.ISubscription;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.FluidUtil;

import appeng.api.stacks.AEFluidKey;
import com.gto.datasynclib.annotations.SaveToDisk;
import com.suried.gtoutils.schedule.Task;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import javax.annotation.ParametersAreNonnullByDefault;

/**
 * 蒸汽减压器：注水混合，把蒸汽降到下一档压力；乏气也可再降一档。
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class SteamReducerMachine extends SteamMachine implements IFancyUIMachine, IInteractedMachine {

    /** 每次处理的最大蒸汽量，单位 mB。 */
    public static final long STEAM_PER_OPERATION = 100L;
    public static final int TICKS_PER_OPERATION = 10;

    @SaveToDisk
    public final NotifiableInventory<AEFluidKey> waterTank;

    @Getter
    @SaveToDisk
    private final SteamContainer outputTank;
    @Getter
    @SaveToDisk
    private final SteamContainer inputTank;
    /** 乏气输入：减压后带水的蒸汽，可以直接在这里再降一档压力 */
    @Getter
    @SaveToDisk
    private final SteamContainer exhaustTank;

    /** 是否正在工作：没有蒸汽/乏气时停掉 tick，只在有输入时订阅。 */
    @Getter
    private boolean active;

    private final TickTimeMonitor reduceMonitor = holder.monitorTick(GTTickTimeMonitors.STEAM, this::reduce);
    @Nullable
    protected Task reduceSubs;
    @Nullable
    private ISubscription inputListener;
    @Nullable
    private ISubscription exhaustListener;

    public SteamReducerMachine(MetaMachineBlockEntity holder) {
        super(holder, false);
        this.inputTank = getSteamTank();
        this.waterTank = NotifiableInventory.fluids(this, 1, 16L * FluidType.BUCKET_VOLUME, IO.IN)
                .setFilter(key -> key instanceof AEFluidKey fluid && fluid.getFluid() == Fluids.WATER);
        this.outputTank = new SteamContainer(this, getSteamCapacity(), 0, getSteamPressureRating(), IO.OUT);
        this.exhaustTank = new ExhaustSteamContainer(this, getSteamCapacity(), 0, getSteamPressureRating(), IO.IN);
    }

    @Override
    public long getSteamCapacity() {
        return 256_000L;
    }

    @Override
    public long getSteamPressureRating() {
        return SteamPressure.MEDIUM.getNominalPressure();
    }

    @Override
    protected SteamContainer createSteamTank(Object... args) {
        return new SteamContainer(this, getSteamCapacity(), 0, getSteamPressureRating(), IO.IN);
    }

    @Override
    public @Nullable <T> Object getGTCapability(Class<T> cap, Direction side) {
        if (cap == GTCapability.EXHAUST_STEAM_CONTAINER) {
            return exhaustTank != null && exhaustTank.hasCapability(side) ? exhaustTank : GTCapability.EMPTY;
        }
        return super.getGTCapability(cap, side);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        inputListener = inputTank.addChangedListener(this::updateReduceSubscription);
        exhaustListener = exhaustTank.addChangedListener(this::updateReduceSubscription);
        updateReduceSubscription();
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (inputListener != null) {
            inputListener.unsubscribe();
            inputListener = null;
        }
        if (exhaustListener != null) {
            exhaustListener.unsubscribe();
            exhaustListener = null;
        }
        if (reduceSubs != null) {
            reduceSubs.cancel();
            reduceSubs = null;
        }
    }

    /**
     * 只有蒸汽或乏气非空时才订阅每 tick 的逻辑。
     */
    protected void updateReduceSubscription() {
        if (!inputTank.isEmpty() || !exhaustTank.isEmpty()) {
            reduceSubs = subscribeServerTick(reduceSubs, reduceMonitor, TICKS_PER_OPERATION);
        } else {
            if (reduceSubs != null) {
                reduceSubs.cancel();
                reduceSubs = null;
            }
            this.active = false;
        }
    }

    //////////////////////////////////////
    // ********** Logic **********//
    //////////////////////////////////////
    protected void reduce() {
        if (isRemote()) return;
        boolean worked = reduceSteam();
        if (!worked) worked = reduceExhaust();
        this.active = worked;
        if ((getOffsetTimer() & 3) == 0) {
            SteamTransfer.pushAll(outputTank, this);
        }
        if (!worked && inputTank.isEmpty() && exhaustTank.isEmpty()) {
            updateReduceSubscription();
        }
    }

    /**
     * 普通蒸汽：注水混合，把压力降到下一档。
     *
     * @return 本次是否处理了蒸汽
     */
    protected boolean reduceSteam() {
        long pressure = inputTank.getPressure();
        long stored = inputTank.getFluidStored();
        if (pressure <= SteamPressure.ULTRA_LOW_PRESSURE || stored <= 0) return false;

        long target = nextLowerPressure(pressure);
        if (target <= 0 || target >= pressure) return false;

        double ratioIn = inputTank.getEnergyPerMb();
        double ratioOut = SteamPressure.energyPerMb(target);
        if (ratioOut <= 0) return false;

        long steam = Math.min(stored, STEAM_PER_OPERATION * TICKS_PER_OPERATION);
        long water = (long) Math.ceil(steam * (ratioIn / ratioOut - 1.0D));
        long output = steam + water;
        if (output <= 0) return false;

        // 输出空间不够就少处理一点
        long free = outputTank.getFreeSpace();
        if (free < output) {
            steam = Math.max(0, free * steam / output);
            if (steam <= 0) return false;
            water = (long) Math.ceil(steam * (ratioIn / ratioOut - 1.0D));
            output = steam + water;
            if (output > free) return false;
        }

        if (!hasWater(water)) return false;
        if (inputTank.removeFluid(pressure, steam, true) < steam) return false;
        if (outputTank.addFluid(target, output, true) < output) return false;

        inputTank.removeFluid(pressure, steam, false);
        drainWater(water);
        outputTank.addFluid(target, output, false);
        return true;
    }

    /**
     * 乏气：本身已经带水，不再注水，只按能量守恒降一档压力。
     *
     * @return 本次是否处理了乏气
     */
    protected boolean reduceExhaust() {
        long pressure = exhaustTank.getPressure();
        long stored = exhaustTank.getFluidStored();
        if (pressure <= SteamPressure.ULTRA_LOW_PRESSURE || stored <= 0) return false;

        long target = nextLowerPressure(pressure);
        if (target <= 0 || target >= pressure) return false;

        double ratioIn = exhaustTank.getEnergyPerMb();
        double ratioOut = SteamPressure.energyPerMb(target);
        if (ratioOut <= 0) return false;

        long exhaust = Math.min(stored, STEAM_PER_OPERATION * TICKS_PER_OPERATION);
        long output = (long) Math.ceil(exhaust * ratioIn / ratioOut);
        if (output <= 0) return false;

        long free = outputTank.getFreeSpace();
        if (free < output) {
            exhaust = Math.max(0, free * exhaust / output);
            if (exhaust <= 0) return false;
            output = (long) Math.ceil(exhaust * ratioIn / ratioOut);
            if (output > free) return false;
        }

        if (exhaustTank.removeFluid(pressure, exhaust, true) < exhaust) return false;
        if (outputTank.addFluid(target, output, true) < output) return false;

        exhaustTank.removeFluid(pressure, exhaust, false);
        outputTank.addFluid(target, output, false);
        return true;
    }

    /**
     * @return 严格低于给定压力的最高名义档位，单位 kPa；没有则 0
     */
    public static long nextLowerPressure(long pressure) {
        long target = 0;
        var nominals = SteamPressure.NOMINAL_PRESSURES;
        for (int i = 0; i < nominals.length; i++) {
            long nominal = nominals[i];
            if (nominal < pressure) target = Math.max(target, nominal);
        }
        return target;
    }

    private boolean hasWater(long amount) {
        if (amount <= 0) return true;
        var key = waterTank.storage.keyAt(0);
        return key != null && waterTank.storage.amountAt(0) >= amount;
    }

    private void drainWater(long amount) {
        if (amount <= 0) return;
        var key = waterTank.storage.keyAt(0);
        if (key != null) waterTank.storage.extract(0, key, amount, false);
    }

    //////////////////////////////////////
    // ********* Interaction *******//
    //////////////////////////////////////
    @Override
    public InteractionResult onUse(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand,
                                   BlockHitResult hit) {
        if (!isRemote()) {
            if (FluidUtil.interactWithFluidHandler(player, hand, new ForgeFluidAdapter(waterTank))) {
                return InteractionResult.SUCCESS;
            }
        }
        return IInteractedMachine.super.onUse(state, world, pos, player, hand, hit);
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
        return MachineEra.steam(false).getSkin();
    }

    @Override
    public Widget createUIWidget() {
        var group = new WidgetGroup(0, 0, UISizes.CONTENT_WIDTH, 60);
        group.addWidget(new ProgressWidget(this::getInputFillPercent, 11, 3, 10, 54)
                .setProgressTexture(GuiTextures.PROGRESS_BAR_BOILER_EMPTY.get(false), GuiTextures.PROGRESS_BAR_BOILER_HEAT)
                .setFillDirection(ProgressTexture.FillDirection.DOWN_TO_UP)
                .setDynamicHoverTips(pct -> getSteamTooltip(inputTank)));
        group.addWidget(new ImageWidget(7, 21, 18, 18, GuiTextures.CANISTER_OVERLAY_STEAM.get(false)));
        group.addWidget(new ProgressWidget(this::getOutputFillPercent, 41, 3, 10, 54)
                .setProgressTexture(GuiTextures.PROGRESS_BAR_BOILER_EMPTY.get(false), GuiTextures.PROGRESS_BAR_BOILER_HEAT)
                .setFillDirection(ProgressTexture.FillDirection.DOWN_TO_UP)
                .setDynamicHoverTips(pct -> getSteamTooltip(outputTank)));
        group.addWidget(new ImageWidget(37, 21, 18, 18, GuiTextures.CANISTER_OVERLAY_STEAM.get(false)));
        group.addWidget(new TankWidget(new ForgeFluidAdapter(waterTank.storage), 71, 3, 10, 54, true, true)
                .setShowAmount(false).setFillDirection(ProgressTexture.FillDirection.DOWN_TO_UP)
                .setBackground(GuiTextures.PROGRESS_BAR_BOILER_EMPTY.get(false)));
        group.addWidget(new ComponentPanelWidget(95, 4, this::addDisplayText).setMaxWidthLimit(60));
        return RecipeMachinePage.page(group);
    }

    private void addDisplayText(List<Component> text) {
        text.add(Component.translatable("gtceu.multiblock.status").append(": ").append(
                Component.translatable(active ? "gtceu.multiblock.status.working" : "gtceu.multiblock.status.idle")));
        if (!active) {
            text.add(Component.translatable("gtceu.machine.steam_pressure_reducer.status.no_steam"));
        } else {
            text.add(Component.translatable("gtceu.machine.steam_pressure_reducer.status.output",
                    SteamPressure.of(outputTank.getPressure()).getDisplayName()));
        }
    }

    private double getInputFillPercent() {
        return inputTank.getCapacity() <= 0 ? 0 :
                (double) inputTank.getFluidStored() / inputTank.getCapacity();
    }

    private double getOutputFillPercent() {
        return outputTank.getCapacity() <= 0 ? 0 :
                (double) outputTank.getFluidStored() / outputTank.getCapacity();
    }

    private String getSteamTooltip(SteamContainer tank) {
        long pressure = tank.getPressure();
        String amount = Component.translatable("gtceu.gui.steam.amount",
                FormattingUtil.formatNumbers(tank.getFluidStored()),
                FormattingUtil.formatNumbers(tank.getCapacity())).getString();
        if (pressure <= 0) return amount;
        return amount + " · " + SteamPressure.of(pressure).getDisplayName().getString();
    }
}
