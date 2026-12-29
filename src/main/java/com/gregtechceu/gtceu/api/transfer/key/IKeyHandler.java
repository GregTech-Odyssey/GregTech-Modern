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

    @FunctionalInterface
    interface StockLimit<K extends AEKey> {

        /** How many units may still be added to the actual destination, after resolving any routing handlers. */
        long missing(IKeyHandler<K> target, K key);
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
     * Inserts an indivisible bundle into a single destination. Reject it if the full amount does not fit.
     */
    default long insertBundle(K key, long amount, boolean simulate) {
        return insertRouted(key, amount, simulate, true, null, null);
    }

    /** 视图透传入口权限和批量限制，只有最终库存检查回流和同一次模拟中已经占用的空间。 */
    default long insertRouted(K key, long amount, boolean simulate, boolean atomic, @Nullable Object origin, @Nullable KeyTransfer.Reservations reservations) {
        var storage = origin != null || reservations != null ? KeyTransfer.storageIdentity(this) : null;
        if (origin != null && KeyTransfer.containsStorage(origin, storage)) return 0;
        if (!simulate && !atomic) return insert(key, amount, false);
        int reserved = reservations == null ? 0 : reservations.reserved(storage);
        long accepted = insert(key, amount + reserved, true) - reserved;
        if (accepted <= 0 || (atomic && accepted != amount)) return 0;
        if (!simulate) return insert(key, amount, false);
        if (reservations != null) reservations.reserve(storage, (int) accepted);
        return accepted;
    }

    /** 仅当目标需要在扣料前自行分配出口时，才穿透外层视图。 */
    default boolean routesTransfers() {
        return false;
    }

    /** 按槽或按键（slot 为 -1）取货。管网须先按可提取量分配，再由具体出口扣料。 */
    default long transferFrom(IKeyHandler<K> source, int slot, K key, long amount, boolean atomic, @Nullable Object origin, @Nullable KeyTransfer.Remainder<K> remainder) {
        return KeyTransfer.transferDirect(source, slot, this, key, amount, atomic, origin, remainder);
    }

    /**
     * Stocks this handler (or each logical destination for virtual distribution handlers) from {@code source},
     * transferring at most {@code maxAmount} units in total so each destination holds at least
     * {@code keepAmount.applyAsInt(key)} units of each key.
     *
     * @return total units transferred
     */
    default long stockFrom(IKeyHandler<K> source, long maxAmount, ToIntFunction<K> keepAmount) {
        return stockFrom(source, maxAmount, (target, key) -> {
            int want = keepAmount.applyAsInt(key);
            return want > 0 ? want - target.count(key) : 0;
        });
    }

    default long stockFrom(IKeyHandler<K> source, long maxAmount, StockLimit<K> limit) {
        return KeyTransfer.stock(source, this, maxAmount, limit);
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
