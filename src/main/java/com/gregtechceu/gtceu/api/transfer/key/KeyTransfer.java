package com.gregtechceu.gtceu.api.transfer.key;

import com.gregtechceu.gtceu.api.transfer.forge.ForgeFluidView;
import com.gregtechceu.gtceu.api.transfer.forge.ForgeItemView;
import com.gregtechceu.gtceu.api.transfer.forge.ForgeStackAdapter;

import net.minecraft.world.CompoundContainer;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraftforge.items.wrapper.InvWrapper;

import appeng.api.stacks.AEKey;
import appeng.api.storage.AEKeyFilter;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import org.jetbrains.annotations.Nullable;

import java.util.function.ToIntFunction;

public final class KeyTransfer {

    private KeyTransfer() {}

    /** 不同侧面可能各有一个视图。只按底层存储身份合并，保留同一方块的独立分面库存。 */
    public static Object storageIdentity(IKeyHandler<?> handler) {
        while (handler instanceof KeyHandlerView<?> view) handler = view.getDelegate();
        var raw = handler instanceof KeyHandlerList<?> ? handler : handler.unrestricted();
        if (raw instanceof KeyHandlerList<?> list && list.handlers().length == 1) return storageIdentity(list.handlers()[0]);
        if (raw instanceof ForgeFluidView view) return view.getHandler();
        if (raw instanceof ForgeItemView view) {
            var items = view.getHandler();
            if (items instanceof ForgeStackAdapter adapter) return adapter.getInventory();
            if (items.getClass() != InvWrapper.class) return items;
            var inventory = ((InvWrapper) items).getInv();
            // 原版双箱两面各建一个组合视图，但两边按相同顺序组合箱子实体。
            if (inventory instanceof CompoundContainer pair && pair.container1 instanceof ChestBlockEntity && pair.container2 instanceof ChestBlockEntity) {
                return pair.container1;
            }
            return inventory;
        }
        if (raw instanceof MEStorageKeyView<?> view) {
            var storage = view.getStorage();
            return storage instanceof IKeyHandler<?> nested ? storageIdentity(nested) : storage;
        }
        return raw;
    }

    // 同一机器不同面可能分别构造组合视图，只有实际落到来源成员的写入才算回流。
    static boolean containsStorage(Object origin, Object destination) {
        if (origin == destination) return true;
        if (origin instanceof KeyHandlerList<?> list) {
            for (var member : list.handlers()) {
                if (containsStorage(storageIdentity(member), destination)) return true;
            }
        }
        return false;
    }

    /** 一次管网模拟只处理一种键。按实际接收的子库存预留容量，模拟结束后释放引用。 */
    public static final class Reservations {

        private Reference2IntOpenHashMap<Object> amounts;
        private long remaining;

        public void begin(long amount) {
            remaining = amount;
        }

        public void clear() {
            remaining = 0;
            if (amounts != null) amounts.clear();
        }

        public int reserved(Object storage) {
            if (amounts == null || amounts.isEmpty()) return 0;
            if (!(storage instanceof KeyHandlerList<?> list)) return amounts.getInt(storage);
            int total = 0;
            for (var member : list.handlers()) total += reserved(storageIdentity(member));
            return total;
        }

        /** Records a prechecked share only for the first route to this storage in the current simulation. */
        public boolean reserveFirst(Object storage, int amount) {
            if (reserved(storage) != 0) return false;
            reserve(storage, amount);
            return true;
        }

        void reserve(Object storage, int amount) {
            remaining -= amount;
            if (remaining <= 0) return;
            if (amounts == null) amounts = new Reference2IntOpenHashMap<>(4);
            amounts.addTo(storage, amount);
        }
    }

    public static <K extends AEKey> long transfer(IKeyHandler<K> from, IKeyHandler<K> to, long maxAmount) {
        return transfer(from, to, maxAmount, null);
    }

    public static <K extends AEKey> long transfer(IKeyHandler<K> from, IKeyHandler<K> to, long maxAmount, @Nullable AEKeyFilter filter) {
        return transfer(from, to, maxAmount, filter, null);
    }

    public static <K extends AEKey> long transfer(IKeyHandler<K> from, IKeyHandler<K> to, long maxAmount, @Nullable AEKeyFilter filter, @Nullable Remainder<K> remainder) {
        long left = maxAmount;
        if (from.enumerateByKey()) {
            var type = from.keyType();
            for (var stack : from.getAvailableStacks()) {
                var key = stack.getKey();
                long amount = stack.getLongValue();
                if (amount <= 0 || key.getType() != type || (filter != null && !filter.matches(key))) continue;
                @SuppressWarnings("unchecked")
                K k = (K) key;
                left -= transferKey(from, to, k, Math.min(left, amount), null, remainder);
                if (left < 1 || (remainder != null && remainder.failed())) break;
            }
        } else {
            int size = from.size();
            for (int i = 0; i < size && left > 0; i++) {
                left -= transferSlot(from, i, to, left, filter, remainder);
                if (remainder != null && remainder.failed()) break;
            }
        }
        return maxAmount - left;
    }

    public static <K extends AEKey> long transferSlot(IKeyHandler<K> from, int slot, IKeyHandler<K> to, long maxAmount, @Nullable AEKeyFilter filter) {
        return transferSlot(from, slot, to, maxAmount, filter, null);
    }

    private static <K extends AEKey> long transferSlot(IKeyHandler<K> from, int slot, IKeyHandler<K> to, long maxAmount, @Nullable AEKeyFilter filter, @Nullable Remainder<K> remainder) {
        if (maxAmount <= 0) return 0;
        long stored = from.amountAt(slot);
        if (stored <= 0) return 0;
        K key = from.keyAt(slot);
        if (filter != null && !filter.matches(key)) return 0;
        return to.transferFrom(from, slot, key, Math.min(stored, maxAmount), false, null, remainder);
    }

    public static <K extends AEKey> long transferBundle(IKeyHandler<K> from, IKeyHandler<K> to, K key, long amount) {
        if (amount <= 0 || from.extract(key, amount, true) != amount) return 0;
        return to.transferFrom(from, -1, key, amount, true, storageIdentity(from), null);
    }

    public static <K extends AEKey> long transferKey(IKeyHandler<K> from, IKeyHandler<K> to, K key, long amount) {
        return transferKey(from, to, key, amount, null);
    }

    public static <K extends AEKey> long transferKey(IKeyHandler<K> from, IKeyHandler<K> to, K key, long amount, @Nullable Object origin) {
        return transferKey(from, to, key, amount, origin, null);
    }

    public static <K extends AEKey> long transferKey(IKeyHandler<K> from, IKeyHandler<K> to, K key, long amount, @Nullable Object origin, @Nullable Remainder<K> remainder) {
        long want = from.extract(key, amount, true);
        if (want <= 0) return 0;
        return to.transferFrom(from, -1, key, want, false, origin, remainder);
    }

    /** 由发起传输的管道或覆盖板负责无法退回的余量。发生一次后本轮不再从来源扣料。 */
    public interface Remainder<K extends AEKey> {

        void recover(K key, long amount);

        boolean failed();
    }

    static <K extends AEKey> long transferDirect(IKeyHandler<K> from, int slot, IKeyHandler<K> to, K key, long amount, boolean atomic, @Nullable Object origin, @Nullable Remainder<K> remainder) {
        if (remainder != null && remainder.failed()) return 0;
        long accept = to.insertRouted(key, amount, true, atomic, origin, null);
        if (accept <= 0) return 0;
        long extracted = slot < 0 ? from.extract(key, accept, false) : from.extract(slot, key, accept, false);
        if (extracted <= 0) return 0;
        long inserted = atomic && extracted != amount ? 0 : to.insertRouted(key, extracted, false, atomic, origin, null);
        if (inserted < extracted) {
            var source = from.unrestricted();
            long left = extracted - inserted;
            if (slot >= 0) left -= source.insert(slot, key, left, false);
            if (left > 0) left -= source.insert(key, left, false);
            if (left > 0 && !atomic) {
                long retried = to.insertRouted(key, left, false, false, origin, null);
                inserted += retried;
                left -= retried;
            }
            if (left > 0 && remainder != null) remainder.recover(key, left);
        }
        return inserted;
    }

    /**
     * Stocks {@code target} from {@code source} up to {@code maxAmount} total units so {@code target} holds at least
     * {@code keepAmount.applyAsInt(key)} units of each matching key present in {@code source}.
     */
    public static <K extends AEKey> long stock(IKeyHandler<K> source, IKeyHandler<K> target, long maxAmount, ToIntFunction<K> keepAmount) {
        return target.stockFrom(source, maxAmount, keepAmount);
    }

    static <K extends AEKey> long stock(IKeyHandler<K> source, IKeyHandler<K> target, long maxAmount, IKeyHandler.StockLimit<K> limit) {
        if (maxAmount <= 0) return 0;
        var sourceStorage = storageIdentity(source);
        if (sourceStorage == storageIdentity(target)) return 0;
        long left = maxAmount;
        if (source.enumerateByKey()) {
            var type = source.keyType();
            for (var stack : source.getAvailableStacks()) {
                long amount = stack.getLongValue();
                if (amount <= 0 || stack.getKey().getType() != type) continue;
                @SuppressWarnings("unchecked")
                K key = (K) stack.getKey();
                long missing = limit.missing(target, key);
                if (missing <= 0) continue;
                left -= transferKey(source, target, key, Math.min(left, Math.min(missing, amount)), sourceStorage);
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
            long missing = limit.missing(target, key);
            if (missing <= 0) {
                lastDoneKey = key;
                continue;
            }
            long toMove = Math.min(left, Math.min(missing, stored));
            long accept = target.insertRouted(key, toMove, true, false, sourceStorage, null);
            if (accept <= 0) {
                lastDoneKey = key;
                continue;
            }
            long extracted = source.extract(i, key, accept, false);
            if (extracted <= 0) continue;
            long inserted = target.insertRouted(key, extracted, false, false, sourceStorage, null);
            if (inserted < extracted) {
                var origin = source.unrestricted();
                long back = origin.insert(i, key, extracted - inserted, false);
                if (back < extracted - inserted) back += origin.insert(key, extracted - inserted - back, false);
                if (back < extracted - inserted) inserted += target.insertRouted(key, extracted - inserted - back, false, false, sourceStorage, null);
            }
            left -= inserted;
            if (inserted >= missing || inserted < extracted || accept < toMove) lastDoneKey = key;
        }
        return maxAmount - left;
    }
}
