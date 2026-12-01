package com.gregtechceu.gtceu.common.machine.multiblock.part;

import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.capability.GTCapability;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.machine.multiblock.part.WorkableTieredIOPartMachine;
import com.gregtechceu.gtceu.api.machine.steam.SteamPressure;
import com.gregtechceu.gtceu.api.machine.trait.KeyHandlerTrait;
import com.gregtechceu.gtceu.api.machine.trait.SteamContainer;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.transfer.key.PressureFluidKeyHandler;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.uipro.styletemplate.MachineEra;
import com.gregtechceu.gtceu.uipro.styletemplate.UISizes;
import com.gregtechceu.gtceu.uiwidgets.recipe.RecipeMachinePage;
import com.gregtechceu.gtceu.utils.FormattingUtil;

import com.lowdragmc.lowdraglib.gui.texture.ProgressTexture;
import com.lowdragmc.lowdraglib.gui.widget.ImageWidget;
import com.lowdragmc.lowdraglib.gui.widget.ProgressWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fluids.FluidType;

import appeng.api.stacks.AEFluidKey;
import com.gto.datasynclib.annotations.SaveToDisk;
import org.jetbrains.annotations.Nullable;

import javax.annotation.ParametersAreNonnullByDefault;

/**
 * 多方块蒸汽输入仓，内部是 {@link SteamContainer}。
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class SteamHatchPartMachine extends WorkableTieredIOPartMachine {

    public static final int INITIAL_TANK_CAPACITY = 64 * FluidType.BUCKET_VOLUME;
    public static final boolean IS_STEEL = ConfigHolder.INSTANCE.machines.steelSteamMultiblocks;

    @Nullable
    private static AEFluidKey exhaustKey;

    private final AEFluidKey fluidKey;
    @SaveToDisk
    private final SteamContainer steamTank;
    /** 流体视图：管道可以把该流体直接打进仓里，按 insertPressure 转入容器。 */
    private final PressureFluidKeyHandler steamFluidHandler;

    public SteamHatchPartMachine(MetaMachineBlockEntity holder) {
        this(holder, AEFluidKey.of(GTMaterials.Steam.getFluid()), SteamPressure.MEDIUM.getNominalPressure());
    }

    protected SteamHatchPartMachine(MetaMachineBlockEntity holder, AEFluidKey fluidKey) {
        this(holder, fluidKey, Long.MAX_VALUE);
    }

    protected SteamHatchPartMachine(MetaMachineBlockEntity holder, AEFluidKey fluidKey, long maxPressure) {
        this(holder, fluidKey, maxPressure, INITIAL_TANK_CAPACITY);
    }

    protected SteamHatchPartMachine(MetaMachineBlockEntity holder, AEFluidKey fluidKey, long maxPressure,
                                    long capacity) {
        super(holder, 0, IO.IN);
        this.fluidKey = fluidKey;
        this.steamTank = new SteamContainer(this, capacity, 0, maxPressure, IO.IN, fluidKey);
        this.steamFluidHandler = new PressureFluidKeyHandler(() -> this.steamTank, IO.IN, SteamPressure.ULTRA_LOW_PRESSURE);
        new KeyHandlerTrait<>(this, steamFluidHandler, IO.IN);
    }

    public AEFluidKey getFluidKey() {
        return fluidKey;
    }

    private static boolean isExhaustKey(AEFluidKey key) {
        var exhaust = exhaustKey;
        if (exhaust == null) exhaustKey = exhaust = AEFluidKey.of(GTMaterials.ExhaustSteam.getFluid());
        return key == exhaust;
    }

    public SteamContainer getSteamTank() {
        return steamTank;
    }

    @Override
    public @Nullable <T> Object getGTCapability(Class<T> cap, Direction side) {
        boolean exhaust = isExhaustKey(fluidKey);
        if (cap == GTCapability.STEAM_CONTAINER) {
            return !exhaust && steamTank.hasCapability(side) ? steamTank : GTCapability.EMPTY;
        }
        if (cap == GTCapability.EXHAUST_STEAM_CONTAINER) {
            return exhaust && steamTank.hasCapability(side) ? steamTank : GTCapability.EMPTY;
        }
        return super.getGTCapability(cap, side);
    }

    @Override
    public ResourceLocation getWindowSkin() {
        return MachineEra.steam(IS_STEEL).getSkin();
    }

    //////////////////////////////////////
    // ********** GUI ***********//
    //////////////////////////////////////
    @Override
    public Widget createUIWidget() {
        var group = new WidgetGroup(0, 0, UISizes.CONTENT_WIDTH, 60);
        group.addWidget(new ProgressWidget(this::getSteamFillPercent, 11, 3, 10, 54)
                .setProgressTexture(GuiTextures.PROGRESS_BAR_BOILER_EMPTY.get(IS_STEEL), GuiTextures.PROGRESS_BAR_BOILER_HEAT)
                .setFillDirection(ProgressTexture.FillDirection.DOWN_TO_UP)
                .setDynamicHoverTips(pct -> getSteamTooltip()));
        group.addWidget(new ImageWidget(7, 21, 18, 18, GuiTextures.CANISTER_OVERLAY_STEAM.get(IS_STEEL)));
        return RecipeMachinePage.page(group);
    }

    private double getSteamFillPercent() {
        long capacity = steamTank.getCapacity();
        return capacity <= 0 ? 0 : (double) steamTank.getFluidStored() / capacity;
    }

    private String getSteamTooltip() {
        String amount = Component.translatable("gtceu.gui.steam.amount",
                FormattingUtil.formatNumbers(steamTank.getFluidStored()),
                FormattingUtil.formatNumbers(steamTank.getCapacity())).getString();
        long pressure = steamTank.getPressure();
        if (pressure <= 0) return amount;
        return amount + " · " + SteamPressure.of(pressure).getDisplayName().getString();
    }
}
