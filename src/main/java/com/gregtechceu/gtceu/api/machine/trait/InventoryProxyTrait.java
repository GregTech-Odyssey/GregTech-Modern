package com.gregtechceu.gtceu.api.machine.trait;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.transfer.key.IKeyHandler;
import com.gregtechceu.gtceu.api.transfer.key.KeyTransfer;
import com.gregtechceu.gtceu.utils.GTUtil;

import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.KeyCounter;
import appeng.api.stacks.KeyVisitor;
import appeng.api.storage.StorageAccess;
import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.function.Predicate;

public class InventoryProxyTrait<K extends AEKey> extends MachineTrait implements IKeyHandler<K>, ICapabilityTrait {

    @Getter
    public final IO capabilityIO;
    private final AEKeyType type;
    @Nullable
    private IKeyHandler<K> proxy;
    @Setter
    @Getter
    @SuppressWarnings("unchecked")
    protected Predicate<@Nullable Direction> capabilityValidator = GTUtil.FAVORABLE;

    public InventoryProxyTrait(MetaMachine machine, AEKeyType type, IO capabilityIO) {
        super(machine);
        this.type = type;
        this.capabilityIO = capabilityIO;
    }

    public @Nullable IKeyHandler<K> getProxy() {
        return proxy;
    }

    public InventoryProxyTrait<K> setProxy(@Nullable IKeyHandler<K> proxy) {
        this.proxy = proxy;
        return this;
    }

    @Override
    public int operationTime() {
        return proxy == null ? 0 : proxy.operationTime();
    }

    @Override
    public boolean isDirectKey() {
        return proxy == null || proxy.isDirectKey();
    }

    @Override
    public AEKeyType keyType() {
        return type;
    }

    @Override
    public IKeyHandler<K> unrestricted() {
        var p = proxy;
        return p == null ? this : p.unrestricted();
    }

    @Override
    public int size() {
        var p = proxy;
        return p == null ? 0 : p.size();
    }

    @Override
    public boolean enumerateByKey() {
        var p = proxy;
        return p != null && p.enumerateByKey();
    }

    @Override
    public @Nullable K keyAt(int slot) {
        var p = proxy;
        return p == null ? null : p.keyAt(slot);
    }

    @Override
    public long amountAt(int slot) {
        var p = proxy;
        return p == null ? 0 : p.amountAt(slot);
    }

    @Override
    public long slotLimit(int slot) {
        var p = proxy;
        return p == null ? 0 : p.slotLimit(slot);
    }

    @Override
    public long insert(int slot, K key, long amount, boolean simulate) {
        var p = proxy;
        return p != null && canCapInput() ? p.insert(slot, key, amount, simulate) : 0;
    }

    @Override
    public long extract(int slot, K key, long amount, boolean simulate) {
        var p = proxy;
        return p != null && canCapOutput() ? p.extract(slot, key, amount, simulate) : 0;
    }

    @Override
    public long insert(K key, long amount, boolean simulate) {
        var p = proxy;
        return p != null && canCapInput() ? p.insert(key, amount, simulate) : 0;
    }

    @Override
    public long insertRouted(K key, long amount, boolean simulate, boolean atomic, @Nullable Object origin, @Nullable KeyTransfer.Reservations reservations) {
        var p = proxy;
        return p != null && canCapInput() ? p.insertRouted(key, amount, simulate, atomic, origin, reservations) : 0;
    }

    @Override
    public boolean routesTransfers() {
        return proxy != null && proxy.routesTransfers();
    }

    @Override
    public long transferFrom(IKeyHandler<K> source, int slot, K key, long amount, boolean atomic, @Nullable Object origin, @Nullable KeyTransfer.Remainder<K> remainder) {
        if (!routesTransfers()) return IKeyHandler.super.transferFrom(source, slot, key, amount, atomic, origin, remainder);
        var p = proxy;
        return p != null && canCapInput() ? p.transferFrom(source, slot, key, amount, atomic, origin, remainder) : 0;
    }

    @Override
    public long stockFrom(IKeyHandler<K> source, long maxAmount, StockLimit<K> limit) {
        var p = proxy;
        return p != null && canCapInput() ? p.stockFrom(source, maxAmount, limit) : 0;
    }

    @Override
    public long extract(K key, long amount, boolean simulate) {
        var p = proxy;
        return p != null && canCapOutput() ? p.extract(key, amount, simulate) : 0;
    }

    @Override
    public boolean isEmpty() {
        var p = proxy;
        return p == null || p.isEmpty();
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        var p = proxy;
        if (p != null) p.getAvailableStacks(out);
    }

    @Override
    public boolean forEachKey(KeyVisitor visitor) {
        var p = proxy;
        if (p != null) return p.forEachKey(visitor);
        return false;
    }

    @Override
    public boolean forEachKey(KeyVisitor visitor, boolean extractableOnly) {
        var p = proxy;
        if (p != null) return p.forEachKey(visitor, extractableOnly);
        return false;
    }

    @Override
    public KeyCounter getAvailableStacks() {
        var p = proxy;
        if (p != null) return p.getAvailableStacks();
        return KeyCounter.empty();
    }

    @Override
    public void getAvailableStacks(KeyCounter out, boolean extractableOnly) {
        var p = proxy;
        if (p != null && (!extractableOnly || canCapOutput())) p.getAvailableStacks(out, extractableOnly);
    }

    @Override
    public boolean containsAny(Set<AEKey> primaryKeys) {
        var p = proxy;
        return p != null && p.containsAny(primaryKeys);
    }

    @Override
    public long count(K key) {
        var p = proxy;
        return p == null ? 0 : p.count(key);
    }

    @Override
    public Component getDescription() {
        var p = proxy;
        return p == null ? type.getDescription() : p.getDescription();
    }

    @SuppressWarnings("unchecked")
    public void exportToNearby(Direction... facings) {
        var p = proxy;
        if (p == null || p.isEmpty()) return;
        var m = getMachine();
        var level = m.getLevel();
        var pos = m.getPos();
        var cache = m.holder.blockEntityDirectionCache;
        for (Direction facing : facings) {
            var target = cache.getAdjacentKeyHandler(level, pos, facing, type, StorageAccess.INSERT);
            if (target != null) KeyTransfer.transfer(p, (IKeyHandler<K>) target, Long.MAX_VALUE, m.getKeyCapFilter(facing, IO.OUT, type));
        }
    }
}
