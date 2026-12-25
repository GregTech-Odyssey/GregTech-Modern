package com.gregtechceu.gtceu.common.pipelike.optical;

import com.gregtechceu.gtceu.api.capability.ComputationContext;
import com.gregtechceu.gtceu.api.capability.IDataAccessHatch;
import com.gregtechceu.gtceu.api.capability.IOpticalComputationProvider;
import com.gregtechceu.gtceu.api.capability.IOpticalDataAccessHatch;
import com.gregtechceu.gtceu.api.recipe.GTRecipeDefinition;
import com.gregtechceu.gtceu.common.blockentity.OpticalPipeBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class OpticalNetHandler implements IDataAccessHatch, IOpticalComputationProvider {

    private final OpticalPipeBlockEntity pipe;
    private final Level world;
    private final Direction facing;

    @Getter
    private OpticalPipeNet net;

    public OpticalNetHandler(OpticalPipeNet net, @NotNull OpticalPipeBlockEntity pipe, @Nullable Direction facing) {
        this.net = net;
        this.pipe = pipe;
        this.facing = facing;
        this.world = pipe.getLevel();
    }

    public void updateNetwork(OpticalPipeNet net) {
        this.net = net;
    }

    @Override
    public boolean isRecipeAvailable(@NotNull GTRecipeDefinition recipe) {
        IOpticalDataAccessHatch provider = getDataProvider();
        if (provider == null) return false;
        boolean isAvailable = provider.isRecipeAvailable(recipe);
        if (isAvailable) setPipesActive();
        return isAvailable;
    }

    @Override
    public void updateRecipeLogic() {
        IOpticalDataAccessHatch provider = getDataProvider();
        if (provider == null) return;
        provider.updateRecipeLogic();
    }

    @Override
    public long requestCWU(long cwu, boolean simulate) {
        return ComputationContext.request(this, cwu, simulate);
    }

    @Override
    public long requestCWU(long cwu, boolean simulate, ComputationContext context) {
        if (cwu <= 0) return 0;
        IOpticalComputationProvider provider = getComputationProvider();
        if (provider == null) {
            context.markUnavailable();
            return 0;
        }
        long provided = provider.requestCWU(cwu, simulate, context);
        if (!simulate && provided > 0) setPipesActive();
        return provided;
    }

    @Override
    public boolean canBridge() {
        IOpticalComputationProvider provider = getComputationProvider();
        if (provider == null) return true;
        return provider.canBridge();
    }

    private void setPipesActive() {
        net.getAllNodes().keySet().forEach(pos -> {
            if (world.getBlockEntity(BlockPos.of(pos)) instanceof OpticalPipeBlockEntity opticalPipe) {
                opticalPipe.setActive(true, 100);
            }
        });
    }

    private boolean isNetInvalidForTraversal() {
        // a paused optical pipe neither provides computation nor data
        return net == null || pipe == null || pipe.isInValid() || !pipe.isWorkingEnabled();
    }

    @Nullable
    private IOpticalDataAccessHatch getDataProvider() {
        if (isNetInvalidForTraversal()) return null;
        OpticalRoutePath inv = net.getNetData(pipe.getPipeLongPos(), pipe.getPipePos(), facing);
        if (inv == null) return null;
        IOpticalDataAccessHatch hatch = inv.getDataHatch();
        if (hatch == null || !hatch.isTransmitter()) return null;
        return hatch;
    }

    @Nullable
    private IOpticalComputationProvider getComputationProvider() {
        if (isNetInvalidForTraversal()) return null;
        OpticalRoutePath inv = net.getNetData(pipe.getPipeLongPos(), pipe.getPipePos(), facing);
        if (inv == null) return null;
        var hatch = inv.getComputationHatch();
        if (hatch == null || !hatch.isTransmitter()) return null;
        return hatch;
    }
}
