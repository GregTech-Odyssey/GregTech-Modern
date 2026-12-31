package com.gregtechceu.gtceu.api.machine.trait;

import com.gregtechceu.gtceu.api.capability.IWorkable;
import com.gregtechceu.gtceu.api.cover.IMachineShutdownListener;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyTooltip;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.misc.TickTimeMonitor;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeDefinition;
import com.gregtechceu.gtceu.api.recipe.handler.ActionResult;
import com.gregtechceu.gtceu.api.recipe.handler.RecipeHandlerUnit;
import com.gregtechceu.gtceu.api.recipe.info.FluidRecipeInfo;
import com.gregtechceu.gtceu.api.recipe.info.ItemRecipeInfo;
import com.gregtechceu.gtceu.api.sound.AutoReleasedSound;
import com.gregtechceu.gtceu.common.data.GTTickTimeMonitors;
import com.gregtechceu.gtceu.uiwidgets.icon.IdleReasonIcons;

import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import com.gto.datasynclib.annotations.SaveToDisk;
import com.gto.datasynclib.annotations.SyncToClient;
import com.suried.gtoutils.schedule.Cadence;
import com.suried.gtoutils.schedule.SchedulerRegistry;
import com.suried.gtoutils.schedule.Task;
import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Supplier;

public class RecipeLogic extends MachineTrait implements IWorkable, IFancyTooltip, BiPredicate<RecipeHandlerUnit, GTRecipeDefinition> {

    // status
    public static final int IDLE = 0;
    public static final int WORKING = 1;
    public static final int WAITING = 2;
    public static final int SUSPEND = 3;

    public static int SEARCH_MAX_INTERVAL = 80;

    public final IRecipeLogicMachine machine;

    @Getter
    @SaveToDisk(defaultValue = "0")
    @SyncToClient(listener = "onStatusSynced", scheduleUpdate = true)
    protected int status = IDLE;
    @SaveToDisk(defaultValue = "false")
    @SyncToClient(scheduleUpdate = true)
    protected boolean isActive;

    @Nullable
    protected Component idleReason = null;

    @Setter
    protected Supplier<Component> idleReasonSupplier = null;

    @Getter
    @Nullable
    @SaveToDisk
    protected GTRecipe lastRecipe;

    @Getter
    @Nullable
    protected GTRecipeDefinition lastOriginRecipe;
    @Getter
    @Nullable
    protected RecipeHandlerUnit lastOriginUnit;
    @Getter
    @Setter
    @SaveToDisk(defaultValue = "0")
    public int progress;
    @Getter
    @SaveToDisk(defaultValue = "0")
    protected int duration;

    @Getter
    @SaveToDisk(defaultValue = "0")
    protected long totalContinuousRunningTime;
    @Setter
    @SaveToDisk(defaultValue = "false")
    protected boolean suspendAfterFinish = false;
    @Getter
    @SaveToDisk(defaultValue = "false")
    protected boolean recipeLocked;

    @Getter
    @SaveToDisk(skipWhen = "skipSaveLockRecipe")
    protected GTRecipeDefinition lockedRecipe;

    public Task subscription;
    public int interval = 5;

    protected Object workingSound;

    public final TickTimeMonitor monitor;

    public RecipeLogic(IRecipeLogicMachine machine) {
        super(machine.self());
        this.machine = machine;
        // 注册到机器的监控表里，Jade 会按 key 一起显示
        this.monitor = super.machine.holder.monitorTick(GTTickTimeMonitors.RECIPE_LOGIC, this::serverTick);
    }

    private boolean skipSaveLockRecipe(GTRecipeDefinition recipe) {
        return !recipeLocked || !recipe.registered;
    }

    public void setRecipeLocked(boolean value) {
        if (machine.supportLockRecipe() && !machine.alwaysSearchRecipe()) {
            this.recipeLocked = value;
            updateTickSubscription();
        }
        this.lockedRecipe = null;
    }

    public void setLockedRecipe(GTRecipeDefinition recipe) {
        if (this.recipeLocked) this.lockedRecipe = recipe;
    }

    @SuppressWarnings("unused")
    protected void onStatusSynced(int newValue, int oldValue) {
        updateSound();
    }

    /**
     * Call it to abort current recipe and reset the first state.
     */
    public void resetRecipeLogic() {
        lastRecipe = null;
        lastOriginRecipe = null;
        lastOriginUnit = null;
        progress = 0;
        duration = 0;
        isActive = false;
        if (status != SUSPEND) {
            setStatus(IDLE);
        }
        updateTickSubscription();
    }

    @Override
    public void onMachineLoad() {
        super.onMachineLoad();
        markLastRecipeDirty();
        updateTickSubscription();
    }

    @Override
    public void onMachineUnLoad() {
        super.onMachineUnLoad();
        markLastRecipeDirty();
        unsubscribe();
    }

    public void unsubscribe() {
        if (subscription != null) {
            subscription.cancel();
            subscription = null;
        }
    }

    public void updateTickSubscription() {
        if (status != SUSPEND && machine.isRecipeLogicAvailable()) {
            if ((subscription == null || !subscription.isActive()) && super.machine.getLevel() instanceof ServerLevel serverLevel) {
                subscription = SchedulerRegistry.of(serverLevel).repeat(Cadence.every(isActive ? 1 : interval), super.machine.holder, this.monitor);
            }
        } else {
            unsubscribe();
        }
    }

    public double getProgressPercent() {
        return duration == 0 ? 0.0 : progress / (duration * 1.0);
    }

    public void serverTick() {
        if (status == SUSPEND) {
            unsubscribe();
        } else {
            if (status != IDLE && lastRecipe != null) {
                if (progress < duration) {
                    handleRecipeWorking();
                    if (status == SUSPEND || status == IDLE || machine.nextTickSearch()) return;
                }
                if (progress < duration) return;
                if (onRecipeFinish()) return;
                progress = 0;
                duration = 0;
                isActive = false;
            } else if (findAndHandleRecipe()) {
                return;
            }
            if (interval < SEARCH_MAX_INTERVAL) {
                interval <<= 1;
                if (subscription != null) subscription.setPeriod(interval);
            }
            if (!machine.keepSubscribing()) unsubscribe();
        }
    }

    public boolean findAndHandleRecipe() {
        lastRecipe = null;
        markLastRecipeDirty();
        return machine.findRecipe(machine.getRecipeType(), this, lockedRecipe);
    }

    @Override
    public boolean test(RecipeHandlerUnit unit, GTRecipeDefinition definition) {
        if (machine.checkTier(definition) && machine.checkConditions(unit, definition) && checkMatchedRecipeAvailable(unit, definition)) {
            setLockedRecipe(definition);
            return true;
        }
        return false;
    }

    public boolean checkMatchedRecipeAvailable(RecipeHandlerUnit unit, GTRecipeDefinition match) {
        var modified = machine.fullModifyRecipe(unit, match);
        if (modified != null && machine.matchTickRecipe(modified) && machine.matchRecipe(unit, modified) && setupRecipe(unit, modified)) {
            lastOriginRecipe = match;
            lastOriginUnit = unit;
            return true;
        }
        return false;
    }

    public boolean setupRecipe(RecipeHandlerUnit unit, @NotNull GTRecipe recipe) {
        progress = 0;
        if (machine.handleRecipeInput(unit, recipe)) {
            machine.beforeWorking(unit, recipe);
            interval = 5;
            lastRecipe = recipe;
            setStatus(WORKING);
            duration = recipe.duration;
            if (subscription != null) subscription.setPeriod(1);
            isActive = true;
            return true;
        } else {
            setStatus(IDLE);
            duration = 0;
            isActive = false;
            return false;
        }
    }

    public void handleRecipeWorking() {
        if (lastRecipe != null && machine.handleTickRecipe(lastRecipe)) {
            setStatus(WORKING);
            progress++;
            totalContinuousRunningTime++;
            machine.onWorking();
        } else {
            machine.regressRecipe(this);
            if (status == SUSPEND) {
                unsubscribe();
                IMachineShutdownListener.notify(machine.self());
            } else {
                interruptRecipe();
            }
        }
    }

    public boolean onRecipeFinish() {
        if (lastRecipe != null) {
            boolean needItems = !lastRecipe.itemOutputs.isEmpty() && !machine.canVoidRecipeOutputs(ItemRecipeInfo.INSTANCE);
            boolean needFluids = !lastRecipe.fluidOutputs.isEmpty() && !machine.canVoidRecipeOutputs(FluidRecipeInfo.INSTANCE);
            if ((needItems || needFluids) && machine.getOutputUnits(lastRecipe).isEmpty()) {
                if (idleReason == null) idleReason = ActionResult.FAIL_INSUFFICIENT_OUT.reason();
                interruptRecipe(ActionResult.FAIL_INSUFFICIENT_OUT.reason());
                return true;
            }
        }
        machine.afterWorking();
        if (lastRecipe != null) machine.handleRecipeOutput(lastRecipe);
        if (suspendAfterFinish) {
            setStatus(SUSPEND);
            suspendAfterFinish = false;
        } else {
            if (!machine.alwaysSearchRecipe()) {
                lastRecipe = null;
                var originRecipe = lastOriginRecipe;
                var originUnit = lastOriginUnit;
                if (originRecipe != null && originUnit != null && machine.checkConditions(originUnit, originRecipe) && checkMatchedRecipeAvailable(originUnit, originRecipe)) return true;
            }
            if (findAndHandleRecipe()) return true;
            setStatus(IDLE);
        }
        return false;
    }

    public void setStatus(int status) {
        if (this.status != status) {
            if (this.status == WORKING) {
                this.totalContinuousRunningTime = 0;
            }
            machine.self().requestSync();
            this.status = status;
            updateTickSubscription();
        }
    }

    public void setWaiting(@Nullable Component reason) {
        if (this.status != WAITING) {
            setStatus(WAITING);
            if (reason != null) idleReason = reason;
            machine.onWaiting();
        }
    }

    /**
     * Interrupt current recipe without io.
     */
    public void interruptRecipe() {
        setWaiting(null);
        unsubscribe();
    }

    public void interruptRecipe(@Nullable Component reason) {
        setWaiting(reason);
        unsubscribe();
    }

    /**
     * mark current handling recipe (if exist) as dirty.
     * do not try it immediately in the next round
     */
    public void markLastRecipeDirty() {
        this.lastOriginRecipe = null;
        this.lastOriginUnit = null;
        this.idleReasonSupplier = null;
        this.idleReason = null;
    }

    public boolean isWorking() {
        return status == WORKING;
    }

    public boolean isIdle() {
        return status == IDLE;
    }

    public boolean isWaiting() {
        return status == WAITING;
    }

    public boolean isSuspend() {
        return status == SUSPEND;
    }

    public boolean isWorkingEnabled() {
        return status != SUSPEND;
    }

    @Override
    public void setWorkingEnabled(boolean isWorkingAllowed) {
        if (!isWorkingAllowed) {
            setStatus(SUSPEND);
        } else {
            if (lastRecipe != null && duration > 0) {
                setStatus(WORKING);
            } else {
                setStatus(IDLE);
            }
        }
    }

    @Override
    public int getMaxProgress() {
        return duration;
    }

    public boolean isActive() {
        return isWorking() || isWaiting() || (isSuspend() && isActive);
    }

    //////////////////////////////////////
    // ******** MISC *********//
    //////////////////////////////////////
    @OnlyIn(Dist.CLIENT)
    public void updateSound() {
        if (isWorking() && machine.shouldWorkingPlaySound()) {
            var sound = machine.getSound();
            if (sound == null) sound = machine.getRecipeType().getSound();
            if (workingSound instanceof AutoReleasedSound soundEntry) {
                if (soundEntry.soundEntry == sound && !soundEntry.isStopped()) {
                    return;
                }
                soundEntry.release();
                workingSound = null;
            }
            if (sound != null) {
                workingSound = sound.playAutoReleasedSound(() -> machine.shouldWorkingPlaySound() && isWorking() && !super.machine.isRemoved() && super.machine.getLevel().isLoaded(super.machine.getPos()), super.machine.getPos(), true, 0, 1, 1);
            }
        } else if (workingSound instanceof AutoReleasedSound soundEntry) {
            soundEntry.release();
            workingSound = null;
        }
    }

    @Override
    public IGuiTexture getFancyTooltipIcon() {
        if (showFancyTooltip()) {
            return IdleReasonIcons.iconFor(getIdleReason());
        }
        return IGuiTexture.EMPTY;
    }

    @Override
    public List<Component> getFancyTooltip() {
        if (showFancyTooltip()) {
            return List.of(getIdleReason());
        }
        return Collections.emptyList();
    }

    @Override
    public boolean showFancyTooltip() {
        return status != WORKING && (status == IDLE || (idleReason != null || idleReasonSupplier != null));
    }

    public Component getIdleReason() {
        if (idleReasonSupplier != null) {
            idleReason = idleReasonSupplier.get();
            idleReasonSupplier = null;
        }
        if (idleReason == null) return ActionResult.FAIL_NO_RECIPE_FOUND.reason();
        return idleReason;
    }
}
