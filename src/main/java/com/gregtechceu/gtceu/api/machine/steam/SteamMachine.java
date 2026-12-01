package com.gregtechceu.gtceu.api.machine.steam;

import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.capability.GTCapability;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.ITieredMachine;
import com.gregtechceu.gtceu.api.machine.trait.KeyHandlerTrait;
import com.gregtechceu.gtceu.api.machine.trait.SteamContainer;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.transfer.key.PressureFluidKeyHandler;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.Direction;
import net.minecraftforge.fluids.FluidType;

import com.gto.datasynclib.annotations.SaveToDisk;
import com.gto.datasynclib.annotations.SyncToClient;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public abstract class SteamMachine extends MetaMachine implements ITieredMachine {

    @Getter
    public final boolean isHighPressure;
    @Getter
    @SaveToDisk
    @SyncToClient
    public final SteamContainer steamTank;
    /** 把蒸汽容器暴露成流体的视图，兼容管道输入/输出，不额外占流体仓。 */
    @Getter
    protected final PressureFluidKeyHandler steamFluidHandler;

    public SteamMachine(MetaMachineBlockEntity holder, boolean isHighPressure, Object... args) {
        super(holder);
        this.isHighPressure = isHighPressure;
        this.steamTank = createSteamTank(args);
        IO fluidIO = getSteamFluidIO();
        this.steamFluidHandler = new PressureFluidKeyHandler(() -> this.steamTank, fluidIO, SteamPressure.ULTRA_LOW_PRESSURE);
        new KeyHandlerTrait<>(this, steamFluidHandler, fluidIO);
    }

    @Override
    public int getRecipeTier() {
        return 1;
    }

    @Override
    public int getTier() {
        return isHighPressure ? 1 : 0;
    }

    /**
     * 单方块蒸汽机器的额定压力：全部是超低压（100 kPa）。
     */
    public long getSteamPressureRating() {
        return SteamPressure.ULTRA_LOW_PRESSURE;
    }

    /**
     * 单方块蒸汽机器的蒸汽容量，单位 mB。
     */
    public long getSteamCapacity() {
        return 16L * FluidType.BUCKET_VOLUME;
    }

    /**
     * 蒸汽容器的流体视图允许的方向。单方块机器只进不出，锅炉只出不进。
     */
    public IO getSteamFluidIO() {
        return IO.IN;
    }

    protected abstract SteamContainer createSteamTank(Object... args);

    @Override
    public @Nullable <T> Object getGTCapability(Class<T> cap, Direction side) {
        if (cap == GTCapability.STEAM_CONTAINER) {
            return steamTank.hasCapability(side) ? steamTank : GTCapability.EMPTY;
        }
        return super.getGTCapability(cap, side);
    }
}
