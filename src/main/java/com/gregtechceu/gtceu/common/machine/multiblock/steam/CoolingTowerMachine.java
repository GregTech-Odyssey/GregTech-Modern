package com.gregtechceu.gtceu.common.machine.multiblock.steam;

import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.gui.fancy.TooltipsPanel;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiblockFancyUIMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IWorkableMultiPart;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableMultiblockMachine;
import com.gregtechceu.gtceu.api.machine.trait.SteamContainer;
import com.gregtechceu.gtceu.api.misc.TickTimeMonitor;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTTickTimeMonitors;
import com.gregtechceu.gtceu.common.machine.multiblock.part.SteamHatchPartMachine;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.uipro.UIElement;
import com.gregtechceu.gtceu.uipro.elements.ProgressBar;
import com.gregtechceu.gtceu.uipro.styletemplate.MachineEra;
import com.gregtechceu.gtceu.uipro.styletemplate.UITheme;
import com.gregtechceu.gtceu.uiwidgets.multiblock.MultiblockPage;
import com.gregtechceu.gtceu.utils.FormattingUtil;

import com.lowdragmc.lowdraglib.syncdata.ISubscription;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import com.gto.datasynclib.annotations.SyncToClient;
import com.suried.gtoutils.schedule.Task;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import javax.annotation.ParametersAreNonnullByDefault;

/**
 * 冷却塔：把乏气冷凝成蒸馏水，冷凝比例与锅炉蒸发比例一致。
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class CoolingTowerMachine extends WorkableMultiblockMachine implements IMultiblockFancyUIMachine {

    /** 每次冷凝处理的最大乏气量，单位 mB。 */
    public static final long EXHAUST_PER_OPERATION = 16000L;
    private static final Component TOWER_LABEL = Component.translatable("gtceu.multiblock.cooling_tower.exhaust");
    private static final Component STATUS_LABEL = Component.translatable("gtceu.multiblock.status");
    private static final Component WORKING = Component.translatable("gtceu.multiblock.status.working");
    private static final Component IDLE = Component.translatable("gtceu.multiblock.status.idle");
    private static final Component NO_EXHAUST = Component.translatable("gtceu.machine.cooling_tower.status.no_exhaust");

    @Nullable
    private SteamContainer exhaustTank;
    /** 最近一次冷凝出的蒸馏水量，用于界面显示。 */
    @Getter
    private long lastCondensed;

    /** 是否正在冷凝：没有乏气时不 tick。 */
    @Getter
    @SyncToClient
    private boolean active;

    private final TickTimeMonitor towerMonitor = holder.monitorTick(GTTickTimeMonitors.STEAM, this::condense);
    @Nullable
    protected Task towerSubs;
    @Nullable
    private ISubscription exhaustListener;

    public CoolingTowerMachine(MetaMachineBlockEntity holder, Object... args) {
        super(holder, args);
    }

    @Override
    public void onStructureFormed() {
        super.onStructureFormed();
        exhaustTank = null;
        for (var part : getParts(IWorkableMultiPart.class)) {
            if (!PartAbility.EXHAUST_STEAM.isApplicable(part.self().getDefinition().get())) continue;
            if (part.self() instanceof SteamHatchPartMachine hatch) {
                exhaustTank = hatch.getSteamTank();
                break;
            }
        }
        var tank = exhaustTank;
        if (tank != null) {
            exhaustListener = tank.addChangedListener(this::updateTowerSubscription);
        }
        updateTowerSubscription();
    }

    @Override
    public void onStructureInvalid() {
        super.onStructureInvalid();
        exhaustTank = null;
        lastCondensed = 0;
        this.active = false;
        if (exhaustListener != null) {
            exhaustListener.unsubscribe();
            exhaustListener = null;
        }
        if (towerSubs != null) {
            towerSubs.cancel();
            towerSubs = null;
        }
    }

    @Nullable
    public SteamContainer getExhaustTank() {
        return exhaustTank;
    }

    /**
     * 只有结构成型且乏气足够冷凝一次时才订阅冷凝逻辑。
     */
    protected void updateTowerSubscription() {
        int steamPerWater = Math.max(1, ConfigHolder.INSTANCE.machines.largeBoilers.steamPerWater);
        if (isFormed() && exhaustTank != null && exhaustTank.getFluidStored() >= steamPerWater) {
            towerSubs = subscribeServerTick(towerSubs, towerMonitor, 5);
        } else {
            if (towerSubs != null) {
                towerSubs.cancel();
                towerSubs = null;
            }
            this.active = false;
        }
    }

    protected void condense() {
        if (isRemote()) return;
        var tank = exhaustTank;
        if (tank == null) {
            this.active = false;
            updateTowerSubscription();
            return;
        }
        long stored = tank.getFluidStored();
        if (stored <= 0) {
            lastCondensed = 0;
            this.active = false;
            updateTowerSubscription();
            return;
        }
        // 蒸汽:水 = steamPerWater:1（与锅炉蒸发比例一致）
        int steamPerWater = Math.max(1, ConfigHolder.INSTANCE.machines.largeBoilers.steamPerWater);
        long amount = Math.min(stored, EXHAUST_PER_OPERATION);
        long water = amount / steamPerWater;
        if (water <= 0) {
            // 还不够冷凝出一滴蒸馏水，等乏气继续积累
            lastCondensed = 0;
            this.active = false;
            return;
        }
        amount = water * steamPerWater;
        var waterFluid = GTMaterials.DistilledWater.getFluid();
        if (outputFluid(waterFluid, water)) {
            tank.removeFluid(tank.getPressure(), amount, false);
            lastCondensed = water;
            this.active = true;
        } else {
            lastCondensed = 0;
        }
        if (tank.getFluidStored() < steamPerWater) {
            updateTowerSubscription();
        }
    }

    //////////////////////////////////////
    // *********** GUI ***********//
    //////////////////////////////////////
    @Override
    public UIElement createUIWidget() {
        var page = MultiblockPage.of(this).setScreen(MachineEra.BRONZE.getScreen());
        page.addBar(TOWER_LABEL, UITheme::barSteam, () -> new ProgressBar.Progress(
                exhaustTank == null ? 0 : exhaustTank.getFluidStored(),
                exhaustTank == null ? 1 : exhaustTank.getCapacity(), 0)).percent()
                .bindDetail(MultiblockPage.fractionText(
                        () -> exhaustTank == null ? 0 : exhaustTank.getFluidStored(),
                        () -> exhaustTank == null ? 1 : exhaustTank.getCapacity(), "mB"));
        page.addLine(STATUS_LABEL, MultiblockPage.cached(() -> active ? 1 : 0,
                working -> working != 0 ? WORKING.copy() : IDLE.copy().append(" · ").append(NO_EXHAUST.copy())));
        page.addLine(Component.translatable("gtceu.machine.cooling_tower.output"),
                MultiblockPage.cached(this::getLastCondensed,
                        value -> Component.literal(FormattingUtil.formatNumbers(value) + " mB")));
        addScreenReadouts(page);
        addControls(page.getControls());
        return page.build();
    }

    @Override
    public @Nullable ResourceLocation getWindowSkin() {
        return MachineEra.BRONZE.getSkin();
    }

    @Override
    public void attachTooltips(TooltipsPanel tooltipsPanel) {
        attachTraitTooltips(tooltipsPanel);
        attachPartTooltips(tooltipsPanel);
    }
}
