package com.gregtechceu.gtceu.common.machine.multiblock.steam;

import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.capability.GTCapability;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.machine.feature.IFancyUIMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.machine.steam.SteamPressure;
import com.gregtechceu.gtceu.api.machine.trait.SteamContainer;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.transfer.key.IKeyHandler;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import com.gto.datasynclib.annotations.SaveToDisk;
import com.gto.datasynclib.annotations.SyncToClient;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import javax.annotation.ParametersAreNonnullByDefault;

/**
 * 专用蒸汽储罐，内部是 {@link SteamContainer}，通过专用阀门进出蒸汽。
 */
@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class SteamTankMachine extends MultiblockControllerMachine implements IFancyUIMachine {

    @Getter
    @SaveToDisk
    @SyncToClient
    private final SteamContainer steamTank;
    private final long maxPressure;

    public SteamTankMachine(MetaMachineBlockEntity holder, long capacity, long maxPressure, Object... args) {
        super(holder);
        this.maxPressure = maxPressure;
        this.steamTank = new SteamContainer(this, capacity, 0, maxPressure, IO.BOTH);
    }

    public long getMaxPressure() {
        return maxPressure;
    }

    @Override
    public @Nullable <T> Object getGTCapability(Class<T> cap, Direction side) {
        if (cap == GTCapability.STEAM_CONTAINER) {
            return steamTank.hasCapability(side) ? steamTank : GTCapability.EMPTY;
        }
        return super.getGTCapability(cap, side);
    }

    @Override
    public boolean shouldOpenUI(Player player, InteractionHand hand, BlockHitResult hit) {
        return isFormed();
    }

    @Override
    public @Nullable IKeyHandler<AEItemKey> getItemHandlerCap(@Nullable Direction side, boolean useCoverCapability) {
        return null;
    }

    @Override
    public @Nullable IKeyHandler<AEFluidKey> getFluidHandlerCap(@Nullable Direction side, boolean useCoverCapability) {
        // 储罐内部不是流体：流体进出口由蒸汽阀门提供
        return null;
    }

    @Override
    public ResourceLocation getWindowSkin() {
        return MachineEra.steam(true).getSkin();
    }

    /////////////////////////////////////
    // *********** GUI ***********//
    /////////////////////////////////////
    @Override
    public Widget createUIWidget() {
        var group = new WidgetGroup(0, 0, UISizes.CONTENT_WIDTH, 60);
        group.addWidget(new ProgressWidget(this::getSteamFillPercent, 11, 3, 10, 54)
                .setProgressTexture(GuiTextures.PROGRESS_BAR_BOILER_EMPTY.get(true), GuiTextures.PROGRESS_BAR_BOILER_HEAT)
                .setFillDirection(ProgressTexture.FillDirection.DOWN_TO_UP)
                .setDynamicHoverTips(pct -> getSteamTooltip()));
        group.addWidget(new ImageWidget(7, 21, 18, 18, GuiTextures.CANISTER_OVERLAY_STEAM.get(true)));
        return RecipeMachinePage.page(group);
    }

    private double getSteamFillPercent() {
        long capacity = steamTank.getCapacity();
        return capacity <= 0 ? 0 : (double) steamTank.getFluidStored() / capacity;
    }

    private String getSteamTooltip() {
        long stored = steamTank.getFluidStored();
        long pressure = steamTank.getPressure();
        String amount = Component.translatable("gtceu.gui.steam.amount",
                FormattingUtil.formatNumbers(stored),
                FormattingUtil.formatNumbers(steamTank.getCapacity())).getString();
        if (pressure <= 0) return amount;
        return amount + " · " + SteamPressure.of(pressure).getDisplayName().getString();
    }
}
