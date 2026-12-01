package com.gregtechceu.gtceu.common.machine.steam;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.capability.GTCapability;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.machine.TieredEnergyMachine;
import com.gregtechceu.gtceu.api.machine.feature.IFancyUIMachine;
import com.gregtechceu.gtceu.api.machine.steam.SteamPressure;
import com.gregtechceu.gtceu.api.machine.steam.SteamTransfer;
import com.gregtechceu.gtceu.api.machine.trait.ExhaustSteamContainer;
import com.gregtechceu.gtceu.api.machine.trait.SteamContainer;
import com.gregtechceu.gtceu.api.misc.TickTimeMonitor;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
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
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fluids.FluidType;

import com.gto.datasynclib.annotations.SaveToDisk;
import com.gto.datasynclib.annotations.SyncToClient;
import com.suried.gtoutils.schedule.Task;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import javax.annotation.ParametersAreNonnullByDefault;

/**
 * 蒸汽涡轮：按等级接受不同压力的蒸汽，一半能量转 EU，另一半作为乏气输出。
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class SteamTurbineMachine extends TieredEnergyMachine implements IFancyUIMachine {

    /** 涡轮效率：一半能量转 EU，一半留在乏气里。 */
    public static final double EFFICIENCY = 0.5D;

    @Getter
    @SaveToDisk
    @SyncToClient
    private final SteamContainer steamTank;
    @Getter
    @SaveToDisk
    @SyncToClient
    private final SteamContainer exhaustTank;
    /** 只在构造时算一次，热路径直接读。 */
    private final long pressureRating;

    /** 是否正在工作：只在有蒸汽时订阅 tick，无蒸汽自动停下。 */
    @Getter
    @SyncToClient
    private boolean active;

    private final TickTimeMonitor turbineMonitor = holder.monitorTick(GTTickTimeMonitors.STEAM, this::turbineTick);
    @Nullable
    protected Task turbineSubs;
    @Nullable
    private ISubscription steamListener;

    public SteamTurbineMachine(MetaMachineBlockEntity holder, int tier) {
        super(holder, tier);
        this.pressureRating = getPressureRatingForTier(tier);
        this.steamTank = new SteamContainer(this, 16L * FluidType.BUCKET_VOLUME, pressureRating, IO.IN);
        // 乏气是独立介质：只能进减压器或冷却塔
        this.exhaustTank = new ExhaustSteamContainer(this, 16L * FluidType.BUCKET_VOLUME, pressureRating, IO.OUT);
    }

    /**
     * 涡轮等级对应的压力：LV=低压，MV=中压，HV=高压，再往上每级加一档。
     */
    public static long getPressureRatingForTier(int tier) {
        int index = Math.max(0, Math.min(SteamPressure.NOMINAL_PRESSURES.length - 1, tier - GTValues.LV + 1));
        return SteamPressure.NOMINAL_PRESSURES[index];
    }

    @Override
    protected boolean isEnergyEmitter() {
        return true;
    }

    @Override
    protected long getMaxInputOutputAmperage() {
        return 1L;
    }

    @Override
    public boolean shouldWeatherOrTerrainExplosion() {
        // 蒸汽涡轮不会因为雨水/地形爆炸，只受超压影响
        return false;
    }

    /**
     * 涡轮能接受的最高压力，等同于构造函数里算出的压力。
     */
    public long getSteamPressureRating() {
        return pressureRating;
    }

    @Override
    public @Nullable <T> Object getGTCapability(Class<T> cap, Direction side) {
        if (cap == GTCapability.STEAM_CONTAINER) {
            return steamTank.hasCapability(side) ? steamTank : GTCapability.EMPTY;
        }
        if (cap == GTCapability.EXHAUST_STEAM_CONTAINER) {
            return exhaustTank.hasCapability(side) ? exhaustTank : GTCapability.EMPTY;
        }
        return super.getGTCapability(cap, side);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        steamListener = steamTank.addChangedListener(this::updateTurbineSubscription);
        updateTurbineSubscription();
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (steamListener != null) {
            steamListener.unsubscribe();
            steamListener = null;
        }
        if (turbineSubs != null) {
            turbineSubs.cancel();
            turbineSubs = null;
        }
    }

    /**
     * 只有存在可用压力蒸汽时才订阅每 tick 的逻辑。
     */
    protected void updateTurbineSubscription() {
        if (!steamTank.isEmpty() && steamTank.getPressure() >= pressureRating) {
            turbineSubs = subscribeServerTick(turbineSubs, turbineMonitor, 1);
        } else {
            if (turbineSubs != null) {
                turbineSubs.cancel();
                turbineSubs = null;
            }
            this.active = false;
        }
    }

    protected void turbineTick() {
        if (isRemote()) return;
        long pressure = steamTank.getPressure();
        if (pressure <= 0 || pressure < pressureRating || steamTank.getFluidStored() <= 0) {
            stopTurbine();
            return;
        }

        double energyPerMb = steamTank.getEnergyPerMb();
        if (energyPerMb <= 0) {
            stopTurbine();
            return;
        }
        long maxEu = GTValues.V[getTier()];
        // 目标：满功率运行时恰好消耗 tier 电压那么多的能量
        long steam = (long) Math.ceil(maxEu / (energyPerMb * EFFICIENCY));
        steam = Math.min(steam, steamTank.getFluidStored());
        if (steam <= 0) {
            stopTurbine();
            return;
        }
        long eu = (long) Math.min(maxEu, steam * energyPerMb * EFFICIENCY);
        if (eu <= 0) {
            stopTurbine();
            return;
        }

        long freeEu = energyContainer.getEnergyCapacity() - energyContainer.getEnergyStored();
        if (freeEu < eu) {
            this.active = true;
            return;
        }

        long exhaust = (long) (steam * (1.0D - EFFICIENCY));
        if (exhaust > 0 && exhaustTank.getFreeSpace() < exhaust) {
            this.active = true;
            return;
        }

        energyContainer.changeEnergy(eu);
        steamTank.removeFluid(pressure, steam, false);
        this.active = true;
        if (exhaust > 0) {
            exhaustTank.addFluid(pressure, exhaust, false);
            // 每 5 tick 推一次乏气，避免每 tick 扫六个方向的相邻能力
            if ((getOffsetTimer() & 3) == 0) {
                SteamTransfer.pushAll(exhaustTank, this);
            }
        }
    }

    private void stopTurbine() {
        this.active = false;
        updateTurbineSubscription();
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
        return MachineEra.steam(getTier() > GTValues.LV).getSkin();
    }

    @Override
    public Widget createUIWidget() {
        var group = new WidgetGroup(0, 0, UISizes.CONTENT_WIDTH, 60);
        group.addWidget(new ProgressWidget(this::getInputFillPercent, 11, 3, 10, 54)
                .setProgressTexture(GuiTextures.PROGRESS_BAR_BOILER_EMPTY.get(false), GuiTextures.PROGRESS_BAR_BOILER_HEAT)
                .setFillDirection(ProgressTexture.FillDirection.DOWN_TO_UP)
                .setDynamicHoverTips(pct -> getSteamTooltip(steamTank)));
        group.addWidget(new ImageWidget(7, 21, 18, 18, GuiTextures.CANISTER_OVERLAY_STEAM.get(false)));
        group.addWidget(new ProgressWidget(this::getExhaustFillPercent, 41, 3, 10, 54)
                .setProgressTexture(GuiTextures.PROGRESS_BAR_BOILER_EMPTY.get(false), GuiTextures.PROGRESS_BAR_BOILER_HEAT)
                .setFillDirection(ProgressTexture.FillDirection.DOWN_TO_UP)
                .setDynamicHoverTips(pct -> getSteamTooltip(exhaustTank)));
        group.addWidget(new ImageWidget(37, 21, 18, 18, GuiTextures.CANISTER_OVERLAY_STEAM.get(false)));
        group.addWidget(new ComponentPanelWidget(60, 4, this::addDisplayText).setMaxWidthLimit(60));
        return RecipeMachinePage.page(group);
    }

    private void addDisplayText(List<Component> text) {
        text.add(Component.translatable("gtceu.multiblock.status").append(": ").append(
                Component.translatable(active ? "gtceu.multiblock.status.working" : "gtceu.multiblock.status.idle")));
        if (!active) {
            text.add(Component.translatable("gtceu.machine.steam_turbine.status.no_steam"));
        } else {
            text.add(Component.translatable("gtceu.machine.steam_turbine.status.output",
                    FormattingUtil.formatNumbers(GTValues.V[getTier()])));
        }
    }

    private double getInputFillPercent() {
        return steamTank.getCapacity() <= 0 ? 0 :
                (double) steamTank.getFluidStored() / steamTank.getCapacity();
    }

    private double getExhaustFillPercent() {
        return exhaustTank.getCapacity() <= 0 ? 0 :
                (double) exhaustTank.getFluidStored() / exhaustTank.getCapacity();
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
