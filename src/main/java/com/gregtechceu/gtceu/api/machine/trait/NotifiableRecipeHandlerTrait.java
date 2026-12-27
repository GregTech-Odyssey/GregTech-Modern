package com.gregtechceu.gtceu.api.machine.trait;

import com.gregtechceu.gtceu.api.machine.MetaMachine;

import com.lowdragmc.lowdraglib.syncdata.ISubscription;

import net.minecraft.server.level.ServerLevel;

import com.suried.gtoutils.schedule.CoalescedTask;
import com.suried.gtoutils.schedule.SchedulerRegistry;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

public abstract class NotifiableRecipeHandlerTrait extends MachineTrait implements IRecipeHandlerTrait {

    protected List<Runnable> listeners = new ArrayList<>();

    protected boolean isDirty = true;

    private CoalescedTask notifyTask;

    @Getter
    @Setter
    protected int priority;

    public NotifiableRecipeHandlerTrait(MetaMachine machine) {
        super(machine);
    }

    @Override
    public void onMachineLoad() {
        super.onMachineLoad();
        isDirty = true;
    }

    @Override
    public void onMachineUnLoad() {
        super.onMachineUnLoad();
        isDirty = true;
    }

    @Override
    public ISubscription addChangedListener(Runnable listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    protected void runNotify() {
        isDirty = true;
        if (machine.holder.isRemoved()) return;
        listeners.forEach(Runnable::run);
        machine.onChanged();
    }

    public void notifyListeners() {
        if (isDirty) {
            if (!machine.holder.isRemoved() && machine.getLevel() instanceof ServerLevel serverLevel) {
                isDirty = false;
                var task = notifyTask;
                if (task == null) notifyTask = task = new CoalescedTask(this::runNotify);
                SchedulerRegistry.of(serverLevel).submit(task);
            }
        }
    }
}
