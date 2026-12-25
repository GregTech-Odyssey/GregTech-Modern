package com.gregtechceu.gtceu.api.transfer.key;

import net.minecraft.network.chat.Component;

import appeng.api.config.Actionable;
import appeng.api.inventories.IKeyInventory;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.KeyCounter;
import appeng.api.stacks.KeyVisitor;
import appeng.api.storage.KeyTypedStorage;
import appeng.api.storage.MEStorage;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.function.ToIntFunction;

/**
 * GT 内部 key 存储：调用方保证 amount > 0 且 key 类型等于 {@link #keyType()}；keyAt(i) 为 null 当且仅当 amountAt(i) 为 0。
 * 作为 MEStorage 暴露时只在 MEStorage 方法入口校验一次，内部实现不再重复校验。
 */
public interface IKeyHandler<K extends AEKey> extends KeyTypedStorage, IKeyInventory {

    @FunctionalInterface
    interface SlotReader<K extends AEKey, R> {

        R read(int index, @Nullable K key, long amount);
    }

    AEKeyType keyType();

    /**
     * Number of addressable slots, including empty slots. This is not the number of stored entries,
     * so {@code size() == 0} is not equivalent to {@link #isEmpty()}.
     */
    int size();

    default boolean fixedSize() {
        return false;
    }

    default boolean enumerateByKey() {
        return false;
    }

    @Nullable
    K keyAt(int slot);

    long amountAt(int slot);

    default <R> R readSlot(int slot, int index, SlotReader<? super K, R> reader) {
        long amount = amountAt(slot);
        return reader.read(index, amount == 0 ? null : keyAt(slot), amount);
    }

    long slotLimit(int slot);

    long insert(int slot, K key, long amount, boolean simulate);

    long extract(int slot, K key, long amount, boolean simulate);

    default long insert(K key, long amount, boolean simulate) {
        long left = amount;
        int size = size();
        for (int i = 0; i < size && left > 0; i++) {
            if (amountAt(i) > 0 && keyAt(i) == key) left -= insert(i, key, left, simulate);
        }
        for (int i = 0; i < size && left > 0; i++) {
            if (amountAt(i) == 0) left -= insert(i, key, left, simulate);
        }
        return amount - left;
    }

    default long extract(K key, long amount, boolean simulate) {
        long left = amount;
        int size = size();
        for (int i = 0; i < size && left > 0; i++) {
            if (amountAt(i) > 0 && keyAt(i) == key) left -= extract(i, key, left, simulate);
        }
        return amount - left;
    }

    /**
     * Inserts up to {@code amount} of {@code key} as an indivisible logical bundle without splitting across
     * multiple underlying destinations. Single-inventory handlers default to {@link #insert(AEKey, long, boolean)}.
     */
    default long insertBundle(K key, long amount, boolean simulate) {
        return insert(key, amount, simulate);
    }

    /**
     * Stocks this handler (or each logical destination for virtual distribution handlers) from {@code source},
     * transferring at most {@code maxAmount} units in total so each destination holds at least
     * {@code keepAmount.applyAsInt(key)} units of each key.
     *
     * @return total units transferred
     */
    default long stockFrom(IKeyHandler<K> source, long maxAmount, ToIntFunction<K> keepAmount) {
        return KeyTransfer.stock(source, this, maxAmount, keepAmount);
    }

    default IKeyHandler<K> unrestricted() {
        return this;
    }

    default long spaceFor(int slot, K key) {
        return insert(slot, key, Long.MAX_VALUE, true);
    }

    default long count(K key) {
        long total = 0;
        int size = size();
        for (int i = 0; i < size; i++) {
            if (keyAt(i) == key) {
                long a = amountAt(i);
                total = total + a < 0 ? Long.MAX_VALUE : total + a;
            }
        }
        return total;
    }

    @Override
    default int getKeySlots() {
        return size();
    }

    @Override
    default AEKey getKeyInSlot(int var1) {
        return keyAt(var1);
    }

    @Override
    default long getAmountInSlot(int var1) {
        return amountAt(var1);
    }

    @Override
    default long insertKey(AEKey what, long amount, Actionable mode) {
        return amount > 0 && what.getType() == keyType() ? this.insert((K) what, amount, mode == Actionable.SIMULATE) : 0;
    }

    @Override
    default long extractKey(AEKey what, long amount, Actionable mode) {
        return amount > 0 && what.getType() == keyType() ? this.extract((K) what, amount, mode == Actionable.SIMULATE) : 0;
    }

    @Override
    default boolean supportsKeyType(AEKeyType type) {
        return type == keyType();
    }

    @Override
    default @Nullable MEStorage forKeyType(AEKeyType type) {
        return type == keyType() ? this : null;
    }

    @Override
    @SuppressWarnings("unchecked")
    default long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
        return amount > 0 && what.getType() == keyType() ? insert((K) what, amount, mode == Actionable.SIMULATE) : 0;
    }

    @Override
    @SuppressWarnings("unchecked")
    default long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
        return amount > 0 && what.getType() == keyType() ? extract((K) what, amount, mode == Actionable.SIMULATE) : 0;
    }

    @Override
    default boolean forEachKey(KeyVisitor visitor) {
        int size = size();
        for (int i = 0; i < size; i++) {
            long a = amountAt(i);
            if (a > 0) {
                if (visitor.visit(keyAt(i), a)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    default void getAvailableStacks(KeyCounter out) {
        int size = size();
        for (int i = 0; i < size; i++) {
            long a = amountAt(i);
            if (a > 0) out.add(keyAt(i), a);
        }
    }

    @Override
    default boolean forEachKey(KeyVisitor visitor, boolean extractableOnly) {
        if (!extractableOnly) {
            return forEachKey(visitor);
        }
        int size = size();
        for (int i = 0; i < size; i++) {
            long a = amountAt(i);
            if (a > 0) {
                K key = keyAt(i);
                long n = extract(i, key, a, true);
                if (n > 0) {
                    if (visitor.visit(keyAt(i), n)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    default void getAvailableStacks(KeyCounter out, boolean extractableOnly) {
        if (!extractableOnly) {
            getAvailableStacks(out);
            return;
        }
        int size = size();
        for (int i = 0; i < size; i++) {
            long a = amountAt(i);
            if (a > 0) {
                K key = keyAt(i);
                long n = extract(i, key, a, true);
                if (n > 0) out.add(key, n);
            }
        }
    }

    @Override
    default boolean containsAny(Set<AEKey> primaryKeys) {
        int size = size();
        for (int i = 0; i < size; i++) {
            if (amountAt(i) > 0 && primaryKeys.contains(keyAt(i).dropSecondary())) return true;
        }
        return false;
    }

    @Override
    default Component getDescription() {
        return keyType().getDescription();
    }

    /**
     * Whether all slots contain no stored resources. May be {@code true} even when {@link #size()} is positive.
     */
    default boolean isEmpty() {
        int size = size();
        for (int i = 0; i < size; i++) {
            if (amountAt(i) > 0) return false;
        }
        return true;
    }
}
