package com.gregtechceu.gtceu.api.transfer.key;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.KeyCounter;
import appeng.api.stacks.KeyVisitor;
import appeng.api.storage.MEStorage;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;

public final class KeyHandlerList<K extends AEKey> implements IKeyHandler<K> {

    private final AEKeyType type;
    private final IKeyHandler<K>[] handlers;
    private final int[] sizes;
    private final int[] offsets;
    private final int total;
    private int lastMember;
    @Nullable
    private KeyHandlerList<K> unrestricted;
    private KeyCounter availableStacksCache;

    @SuppressWarnings("unchecked")
    public KeyHandlerList(AEKeyType type, List<? extends IKeyHandler<K>> handlers) {
        this(type, handlers.toArray(new IKeyHandler[0]));
    }

    @SafeVarargs
    public KeyHandlerList(AEKeyType type, IKeyHandler<K>... handlers) {
        this.type = type;
        this.handlers = handlers;
        int n = handlers.length;
        int[] sizes = new int[n];
        int[] offsets = new int[n + 1];
        boolean fixed = true;
        for (int i = 0; i < n; i++) {
            var h = handlers[i];
            if (h.fixedSize()) {
                int s = h.size();
                sizes[i] = s;
                offsets[i + 1] = offsets[i] + s;
            } else {
                sizes[i] = -1;
                fixed = false;
            }
        }
        this.sizes = sizes;
        this.offsets = fixed ? offsets : null;
        this.total = fixed ? offsets[n] : -1;
    }

    public IKeyHandler<K>[] handlers() {
        return handlers;
    }

    @Override
    @SuppressWarnings("unchecked")
    public IKeyHandler<K> unrestricted() {
        // 多方块重组时代理会换仓。只有底层成员未变才能复用退料目标，避免退回原控制器。
        var cached = unrestricted == null ? this : unrestricted;
        for (int i = 0; i < handlers.length; i++) {
            var member = handlers[i].unrestricted();
            if (member == cached.handlers[i]) continue;
            IKeyHandler<K>[] raw = new IKeyHandler[handlers.length];
            System.arraycopy(cached.handlers, 0, raw, 0, i);
            raw[i] = member;
            for (int j = i + 1; j < handlers.length; j++) raw[j] = handlers[j].unrestricted();
            unrestricted = new KeyHandlerList<>(type, raw);
            return unrestricted;
        }
        return cached;
    }

    @Override
    public AEKeyType keyType() {
        return type;
    }

    @Override
    public boolean supportsKeyType(AEKeyType type) {
        return type == this.type;
    }

    @Override
    public @Nullable MEStorage forKeyType(AEKeyType type) {
        return type == this.type ? this : null;
    }

    @Override
    public boolean fixedSize() {
        return offsets != null;
    }

    @Override
    public int size() {
        if (offsets != null) return total;
        var hs = handlers;
        int[] sz = sizes;
        int n = 0;
        for (int i = 0; i < hs.length; i++) {
            int s = sz[i];
            n += s >= 0 ? s : hs[i].size();
        }
        return n;
    }

    private long locate(int slot) {
        int[] off = offsets;
        if (off != null) {
            int m = lastMember;
            if (slot < off[m] || slot >= off[m + 1]) {
                int lo = 0;
                int hi = off.length - 2;
                while (lo < hi) {
                    int mid = (lo + hi + 1) >>> 1;
                    if (off[mid] <= slot) lo = mid;
                    else hi = mid - 1;
                }
                m = lo;
                lastMember = m;
            }
            return (long) m << 32 | (slot - off[m]) & 0xFFFFFFFFL;
        }
        var hs = handlers;
        int[] sz = sizes;
        for (int i = 0; i < hs.length; i++) {
            int s = sz[i];
            if (s < 0) s = hs[i].size();
            if (slot < s) return (long) i << 32 | slot & 0xFFFFFFFFL;
            slot -= s;
        }
        return -1;
    }

    @Override
    public @Nullable K keyAt(int slot) {
        long loc = locate(slot);
        return loc < 0 ? null : handlers[(int) (loc >>> 32)].keyAt((int) loc);
    }

    @Override
    public long amountAt(int slot) {
        long loc = locate(slot);
        return loc < 0 ? 0 : handlers[(int) (loc >>> 32)].amountAt((int) loc);
    }

    @Override
    public <R> R readSlot(int slot, int index, SlotReader<? super K, R> reader) {
        long loc = locate(slot);
        return loc < 0 ? reader.read(index, null, 0) : handlers[(int) (loc >>> 32)].readSlot((int) loc, index, reader);
    }

    @Override
    public long slotLimit(int slot) {
        long loc = locate(slot);
        return loc < 0 ? 0 : handlers[(int) (loc >>> 32)].slotLimit((int) loc);
    }

    @Override
    public long insert(int slot, K key, long amount, boolean simulate) {
        long loc = locate(slot);
        return loc < 0 ? 0 : handlers[(int) (loc >>> 32)].insert((int) loc, key, amount, simulate);
    }

    @Override
    public long extract(int slot, K key, long amount, boolean simulate) {
        long loc = locate(slot);
        return loc < 0 ? 0 : handlers[(int) (loc >>> 32)].extract((int) loc, key, amount, simulate);
    }

    @Override
    public long insert(K key, long amount, boolean simulate) {
        long left = amount;
        for (var h : handlers) {
            if (left <= 0) break;
            left -= h.insert(key, left, simulate);
        }
        return amount - left;
    }

    @Override
    public long insertRouted(K key, long amount, boolean simulate, boolean atomic, @Nullable Object origin, @Nullable KeyTransfer.Reservations reservations) {
        long left = amount;
        for (var h : handlers) {
            long inserted = h.insertRouted(key, left, simulate, atomic, origin, reservations);
            if (atomic && inserted > 0) return inserted;
            left -= inserted;
            if (left == 0) break;
        }
        return amount - left;
    }

    @Override
    public boolean routesTransfers() {
        for (var handler : handlers) {
            if (handler.routesTransfers()) return true;
        }
        return false;
    }

    @Override
    public long transferFrom(IKeyHandler<K> source, int slot, K key, long amount, boolean atomic, @Nullable Object origin, @Nullable KeyTransfer.Remainder<K> remainder) {
        long left = amount;
        for (var handler : handlers) {
            long moved = handler.transferFrom(source, slot, key, left, atomic, origin, remainder);
            if (atomic && moved > 0) return moved;
            left -= moved;
            if (left == 0) break;
        }
        return amount - left;
    }

    @Override
    public long extract(K key, long amount, boolean simulate) {
        long left = amount;
        for (var h : handlers) {
            if (left <= 0) break;
            left -= h.extract(key, left, simulate);
        }
        return amount - left;
    }

    @Override
    public long count(K key) {
        long total = 0;
        for (var h : handlers) {
            long a = h.count(key);
            total = total + a < 0 ? Long.MAX_VALUE : total + a;
        }
        return total;
    }

    @Override
    public long insertKey(AEKey what, long amount, Actionable mode) {
        return amount > 0 && what.getType() == type ? insert((K) what, amount, mode == Actionable.SIMULATE) : 0;
    }

    @Override
    public long extractKey(AEKey what, long amount, Actionable mode) {
        return amount > 0 && what.getType() == type ? extract((K) what, amount, mode == Actionable.SIMULATE) : 0;
    }

    @Override
    @SuppressWarnings("unchecked")
    public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
        return amount > 0 && what.getType() == type ? insert((K) what, amount, mode == Actionable.SIMULATE) : 0;
    }

    @Override
    @SuppressWarnings("unchecked")
    public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
        return amount > 0 && what.getType() == type ? extract((K) what, amount, mode == Actionable.SIMULATE) : 0;
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        for (var h : handlers) h.getAvailableStacks(out);
    }

    @Override
    public boolean forEachKey(KeyVisitor visitor) {
        for (var h : handlers) {
            if (h.forEachKey(visitor)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean forEachKey(KeyVisitor visitor, boolean extractableOnly) {
        for (var h : handlers) {
            if (h.forEachKey(visitor, extractableOnly)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public KeyCounter getAvailableStacks() {
        var out = availableStacksCache;
        if (out == null) {
            out = availableStacksCache = new KeyCounter();
        } else {
            out.clear();
        }
        for (var h : handlers) h.getAvailableStacks(out);
        return out;
    }

    @Override
    public void getAvailableStacks(KeyCounter out, boolean extractableOnly) {
        for (var h : handlers) h.getAvailableStacks(out, extractableOnly);
    }

    @Override
    public boolean containsAny(Set<AEKey> primaryKeys) {
        for (var h : handlers) {
            if (h.containsAny(primaryKeys)) return true;
        }
        return false;
    }

    @Override
    public boolean isEmpty() {
        for (var h : handlers) {
            if (!h.isEmpty()) return false;
        }
        return true;
    }

    @Override
    public boolean enumerateByKey() {
        for (var h : handlers) {
            if (h.enumerateByKey()) return true;
        }
        return false;
    }

    @Override
    public int operationTime() {
        var time = 0;
        for (var h : handlers) {
            time += h.operationTime();
        }
        return time;
    }

    @Override
    public boolean isDirectKey() {
        for (var h : handlers) {
            if (!h.isDirectKey()) return false;
        }
        return true;
    }
}
