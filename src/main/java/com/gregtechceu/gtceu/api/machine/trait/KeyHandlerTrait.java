package com.gregtechceu.gtceu.api.machine.trait;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.transfer.key.IKeyHandler;

import net.minecraft.core.Direction;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * 把任意 {@link IKeyHandler} 适配成机器 trait。
 */
public class KeyHandlerTrait<K extends AEKey> extends MachineTrait implements IKeyHandler<K>, ICapabilityTrait {

    private final IKeyHandler<K> delegate;
    private final IO capabilityIO;

    public KeyHandlerTrait(MetaMachine machine, IKeyHandler<K> delegate, IO capabilityIO) {
        super(machine);
        this.delegate = delegate;
        this.capabilityIO = capabilityIO;
    }

    public IKeyHandler<K> getDelegate() {
        return delegate;
    }

    @Override
    public AEKeyType keyType() {
        return delegate.keyType();
    }

    @Override
    public int size() {
        return delegate.size();
    }

    @Override
    public boolean fixedSize() {
        return delegate.fixedSize();
    }

    @Override
    public boolean isDirectKey() {
        return delegate.isDirectKey();
    }

    @Override
    public @Nullable K keyAt(int slot) {
        return delegate.keyAt(slot);
    }

    @Override
    public long amountAt(int slot) {
        return delegate.amountAt(slot);
    }

    @Override
    public long slotLimit(int slot) {
        return delegate.slotLimit(slot);
    }

    @Override
    public long insert(int slot, K key, long amount, boolean simulate) {
        return delegate.insert(slot, key, amount, simulate);
    }

    @Override
    public long extract(int slot, K key, long amount, boolean simulate) {
        return delegate.extract(slot, key, amount, simulate);
    }

    @Override
    public IO getCapabilityIO() {
        return capabilityIO;
    }

    @Override
    public Predicate<Direction> getCapabilityValidator() {
        if (delegate instanceof ICapabilityTrait trait) return trait.getCapabilityValidator();
        return ICapabilityTrait.super.getCapabilityValidator();
    }
}
