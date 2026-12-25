package com.gregtechceu.gtceu.api.transfer.key;

import appeng.api.stacks.AEKey;
import appeng.api.storage.AEKeyFilter;
import org.jetbrains.annotations.Nullable;

import java.util.function.ToIntFunction;

public final class KeyTransfer {

    private KeyTransfer() {}

    public static <K extends AEKey> long transfer(IKeyHandler<K> from, IKeyHandler<K> to, long maxAmount) {
        return transfer(from, to, maxAmount, null);
    }

    public static <K extends AEKey> long transfer(IKeyHandler<K> from, IKeyHandler<K> to, long maxAmount, @Nullable AEKeyFilter filter) {
        long left = maxAmount;
        if (from.enumerateByKey()) {
            var type = from.keyType();
            for (var stack : from.getAvailableStacks()) {
                var key = stack.getKey();
                long amount = stack.getLongValue();
                if (amount <= 0 || key.getType() != type || (filter != null && !filter.matches(key))) continue;
                @SuppressWarnings("unchecked")
                K k = (K) key;
                long accept = to.insert(k, Math.min(left, amount), true);
                if (accept <= 0) continue;
                left -= transferKey(from, to, k, accept);
                if (left < 1) break;
            }
        } else {
            int size = from.size();
            for (int i = 0; i < size && left > 0; i++) {
                left -= transferSlot(from, i, to, left, filter);
            }
        }
        return maxAmount - left;
    }

    public static <K extends AEKey> long transferSlot(IKeyHandler<K> from, int slot, IKeyHandler<K> to, long maxAmount, @Nullable AEKeyFilter filter) {
        if (maxAmount <= 0) return 0;
        long stored = from.amountAt(slot);
        if (stored <= 0) return 0;
        K key = from.keyAt(slot);
        if (filter != null && !filter.matches(key)) return 0;
        long accept = to.insert(key, Math.min(stored, maxAmount), true);
        if (accept <= 0) return 0;
        long extracted = from.extract(slot, key, accept, false);
        if (extracted <= 0) return 0;
        long inserted = to.insert(key, extracted, false);
        if (inserted < extracted) {
            var origin = from.unrestricted();
            long back = origin.insert(slot, key, extracted - inserted, false);
            if (back < extracted - inserted) back += origin.insert(key, extracted - inserted - back, false);
            if (back < extracted - inserted) inserted += to.insert(key, extracted - inserted - back, false);
        }
        return inserted;
    }

    public static <K extends AEKey> long transferKey(IKeyHandler<K> from, IKeyHandler<K> to, K key, long amount) {
        long want = from.extract(key, amount, true);
        if (want <= 0) return 0;
        long accept = to.insert(key, want, true);
        if (accept <= 0) return 0;
        long extracted = from.extract(key, accept, false);
        if (extracted <= 0) return 0;
        long inserted = to.insert(key, extracted, false);
        if (inserted < extracted) from.unrestricted().insert(key, extracted - inserted, false);
        return inserted;
    }

    /**
     * Stocks {@code target} from {@code source} up to {@code maxAmount} total units so {@code target} holds at least
     * {@code keepAmount.applyAsInt(key)} units of each matching key present in {@code source}.
     */
    public static <K extends AEKey> long stock(IKeyHandler<K> source, IKeyHandler<K> target, long maxAmount, ToIntFunction<K> keepAmount) {
        if (maxAmount <= 0 || source == target) return 0;
        long left = maxAmount;
        if (source.enumerateByKey()) {
            var type = source.keyType();
            for (var stack : source.getAvailableStacks()) {
                long amount = stack.getLongValue();
                if (amount <= 0 || stack.getKey().getType() != type) continue;
                @SuppressWarnings("unchecked")
                K key = (K) stack.getKey();
                int want = keepAmount.applyAsInt(key);
                if (want <= 0) continue;
                long missing = want - target.count(key);
                if (missing <= 0) continue;
                left -= transferKey(source, target, key, Math.min(left, Math.min(missing, amount)));
                if (left < 1) break;
            }
            return maxAmount - left;
        }
        K lastDoneKey = null;
        int size = source.size();
        for (int i = 0; i < size && left > 0; i++) {
            long stored = source.amountAt(i);
            if (stored <= 0) continue;
            K key = source.keyAt(i);
            if (key == lastDoneKey) continue;
            int want = keepAmount.applyAsInt(key);
            if (want <= 0) {
                lastDoneKey = key;
                continue;
            }
            long missing = want - target.count(key);
            if (missing <= 0) {
                lastDoneKey = key;
                continue;
            }
            long toMove = Math.min(left, Math.min(missing, stored));
            long accept = target.insert(key, toMove, true);
            if (accept <= 0) {
                lastDoneKey = key;
                continue;
            }
            long extracted = source.extract(i, key, accept, false);
            if (extracted <= 0) continue;
            long inserted = target.insert(key, extracted, false);
            if (inserted < extracted) {
                var origin = source.unrestricted();
                long back = origin.insert(i, key, extracted - inserted, false);
                if (back < extracted - inserted) back += origin.insert(key, extracted - inserted - back, false);
                if (back < extracted - inserted) inserted += target.insert(key, extracted - inserted - back, false);
            }
            left -= inserted;
            if (inserted >= missing || inserted < extracted || accept < toMove) lastDoneKey = key;
        }
        return maxAmount - left;
    }
}
