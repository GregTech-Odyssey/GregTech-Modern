package com.gregtechceu.gtceu.api.transfer.key;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.datasynclib.GTDataFixer;
import com.gregtechceu.gtceu.utils.GTUtil;

import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

import appeng.api.stacks.*;
import appeng.api.storage.AEKeyFilter;
import appeng.api.storage.MEStorage;
import com.gto.datasynclib.AbstractDataSerializable;
import com.gto.datasynclib.LogicalSide;
import com.gto.datasynclib.datastream.codec.JavaValueOps;
import com.gto.datasynclib.datastream.codec.ValueOps;
import com.gto.datasynclib.util.ValueCodecs;
import lombok.Getter;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Set;

/**
 * 物品/流体的唯一物资存储：每槽一个 key 与一个 long 数量，空槽以数量为 0 判定（key 可残留）。
 * 配方提交用 {@code extractQuiet/insertQuiet} 批量改动后由调用方 {@link #notifyChanged()} 一次。
 */
public final class KeyInventory<K extends AEKey> extends AbstractDataSerializable implements IKeyHandler<K> {

    static final int MAGIC = 0x4B455900;
    static final int FLAG_UNIQUE = 1;
    static final int FLAG_COMPACT = 2;
    private static final int INDEX_THRESHOLD = 16;

    private final AEKeyType type;
    @Getter
    private final boolean stackLimited;
    @Getter
    private final boolean growable;
    private AEKey[] keys;
    private long[] amounts;
    private int[] uids;
    @Nullable
    private Object[] views;
    @Nullable
    private Object viewOwner;
    private final long slotLimit;
    @Getter
    private boolean uniqueKeys;
    private boolean defaultUniqueKeys;
    @Nullable
    private AEKeyIntMap<AEKey> index;
    @Nullable
    private AEKeyFilter filter;
    @Nullable
    private AEKey[] locked;
    @Getter
    private Runnable onChanged = GTUtil.NOOP;
    private int version;
    private int high;
    // 保守记录是否存在带 NBT 标签的在槽键；仅在整仓清空（high 归零）或全量覆写时复位
    private boolean hasTagged;
    private final AvailableStacksCache availableStacksCache;

    private KeyInventory(AEKeyType type, int size, long slotLimit, boolean stackLimited, boolean growable) {
        this.type = type;
        this.keys = new AEKey[size];
        this.amounts = new long[size];
        this.uids = new int[size];
        this.slotLimit = slotLimit;
        this.stackLimited = stackLimited;
        this.growable = growable;
        this.availableStacksCache = new MEStorage.AvailableStacksCache(this::getAvailableStacks);
        this.availableStacksCache.setTickUpdate(false);
    }

    public static KeyInventory<AEItemKey> items(int slots) {
        return new KeyInventory<>(AEKeyTypes.ITEMS, slots, 64, true, false);
    }

    public static KeyInventory<AEItemKey> items(int slots, long slotLimit, boolean stackLimited) {
        return new KeyInventory<>(AEKeyTypes.ITEMS, slots, slotLimit, stackLimited, false);
    }

    public static KeyInventory<AEFluidKey> fluids(int tanks, long capacity) {
        return new KeyInventory<>(AEKeyTypes.FLUIDS, tanks, capacity, false, false);
    }

    public static <T extends AEKey> KeyInventory<T> growable(AEKeyType type, int initial, long slotLimit) {
        var inv = new KeyInventory<T>(type, Math.max(1, initial), slotLimit, false, true);
        inv.setUniqueKeys(true);
        return inv;
    }

    @Override
    public AEKeyType keyType() {
        return type;
    }

    @Override
    public int size() {
        return keys.length;
    }

    @Override
    public boolean fixedSize() {
        return !growable;
    }

    @Override
    @SuppressWarnings("unchecked")
    public @Nullable K keyAt(int slot) {
        return amounts[slot] == 0 ? null : (K) keys[slot];
    }

    @Override
    public long amountAt(int slot) {
        return amounts[slot];
    }

    @Override
    @SuppressWarnings("unchecked")
    public <R> R readSlot(int slot, int index, SlotReader<? super K, R> reader) {
        long amount = amounts[slot];
        return reader.read(index, amount == 0 ? null : (K) keys[slot], amount);
    }

    public int uidAt(int slot) {
        return uids[slot];
    }

    public AEKey rawKeyAt(int slot) {
        return keys[slot];
    }

    @Override
    public long slotLimit(int slot) {
        if (stackLimited && amounts[slot] != 0) return limitFor(keys[slot]);
        return slotLimit;
    }

    public long slotLimit() {
        return slotLimit;
    }

    public KeyInventory<K> setUniqueKeys(boolean uniqueKeys) {
        defaultUniqueKeys = uniqueKeys;
        return switchUniqueKeys(uniqueKeys);
    }

    public KeyInventory<K> switchUniqueKeys(boolean uniqueKeys) {
        if (this.uniqueKeys == uniqueKeys) return this;
        this.uniqueKeys = uniqueKeys;
        rebuildIndex();
        notifyChanged();
        return this;
    }

    public @Nullable AEKeyFilter getFilter() {
        return filter;
    }

    public KeyInventory<K> setFilter(@Nullable AEKeyFilter filter) {
        this.filter = filter;
        return this;
    }

    public @Nullable AEKey lockedAt(int slot) {
        return locked == null ? null : locked[slot];
    }

    public void setLocked(int slot, @Nullable AEKey key) {
        if (locked == null) {
            if (key == null) return;
            locked = new AEKey[keys.length];
        }
        locked[slot] = key;
    }

    public KeyInventory<K> setOnChanged(Runnable onChanged) {
        this.onChanged = onChanged;
        return this;
    }

    public int version() {
        return version;
    }

    /** Returns one past the highest occupied slot index, or {@code 0} when empty. */
    public int high() {
        return high;
    }

    /** Returns whether {@link #indexOf(AEKey)} is backed by an O(1) unique-key index. */
    public boolean hasIndex() {
        return index != null;
    }

    /**
     * Returns whether any occupied slot may hold a key with NBT tag data.
     * When {@code false}, all occupied slots hold untagged keys.
     */
    public boolean hasTagged() {
        return hasTagged;
    }

    /** Returns whether any empty slot can accept {@code key} without per-slot lock checks. */
    public boolean unrestrictedEmpty(AEKey key) {
        return locked == null && key.getType() == type && (filter == null || filter.matches(key));
    }

    @ApiStatus.Internal
    public @Nullable Object viewOwner() {
        return viewOwner;
    }

    @ApiStatus.Internal
    public void attachViews(Object owner, Object[] views) {
        if (viewOwner != null || growable || views.length != keys.length) throw new IllegalStateException("views already attached or inventory not fixed-size");
        this.viewOwner = owner;
        this.views = views;
    }

    public long limitFor(AEKey key) {
        if (stackLimited) {
            long m = ((AEItemKey) key).getMaxStackSize();
            return m < slotLimit ? m : slotLimit;
        }
        return slotLimit;
    }

    @Override
    public long insert(int slot, K key, long amount, boolean simulate) {
        return insertAt(slot, key, amount, simulate, true);
    }

    public long insertExplicit(int slot, K key, long amount, boolean simulate) {
        return insertAt(slot, key, amount, simulate, false);
    }

    private long insertAt(int slot, K key, long amount, boolean simulate, boolean unique) {
        if (amount <= 0) return 0;
        long stored = amounts[slot];
        if (stored != 0) {
            if (keys[slot] != key) return 0;
        } else if (!(unique ? acceptsEmpty(slot, key) : acceptsEmptyNoUnique(slot, key))) {
            return 0;
        }
        long space = limitFor(key) - stored;
        if (space <= 0) return 0;
        long n = amount < space ? amount : space;
        if (!simulate) {
            if (stored == 0) {
                writeKey(slot, key);
                if (slot >= high) high = slot + 1;
            }
            amounts[slot] = stored + n;
            mark(slot);
            notifyChanged();
        }
        return n;
    }

    @Override
    public long extract(int slot, K key, long amount, boolean simulate) {
        long stored = amounts[slot];
        if (amount <= 0 || stored == 0 || keys[slot] != key) return 0;
        long n = amount < stored ? amount : stored;
        if (!simulate) {
            amounts[slot] = stored - n;
            mark(slot);
            if (slot + 1 == high) trimHigh();
            notifyChanged();
        }
        return n;
    }

    @Override
    public long insert(K key, long amount, boolean simulate) {
        if (amount <= 0) return 0;
        long left = insertInto(key, amount, simulate);
        long n = amount - left;
        if (n > 0 && !simulate) notifyChanged();
        return n;
    }

    private long insertInto(AEKey key, long amount, boolean simulate) {
        long left = amount;
        long limit = limitFor(key);
        int firstEmpty = 0;
        if (uniqueKeys) {
            int s = indexOf(key);
            if (s >= 0) {
                long space = limit - amounts[s];
                if (space <= 0) return left;
                long n = left < space ? left : space;
                if (!simulate) {
                    amounts[s] += n;
                    mark(s);
                }
                return left - n;
            }
        } else {
            firstEmpty = -1;
            int h = high;
            for (int i = 0; i < h; i++) {
                long a = amounts[i];
                if (a == 0) {
                    if (firstEmpty < 0) firstEmpty = i;
                } else if (keys[i] == key) {
                    long space = limit - a;
                    if (space > 0) {
                        long n = left < space ? left : space;
                        if (!simulate) {
                            amounts[i] += n;
                            mark(i);
                        }
                        left -= n;
                        if (left == 0) return 0;
                    }
                }
            }
            if (firstEmpty < 0) firstEmpty = h;
        }
        if (limit <= 0) return left;
        for (int i = firstEmpty; i < keys.length; i++) {
            if (amounts[i] == 0 && acceptsEmptyNoUnique(i, key)) {
                long n = left < limit ? left : limit;
                if (!simulate) {
                    writeKey(i, key);
                    amounts[i] = n;
                    mark(i);
                    if (i >= high) high = i + 1;
                }
                left -= n;
                if (left == 0 || uniqueKeys) return left;
            }
        }
        if (growable && left > 0 && acceptsEmptyNoUnique(-1, key)) {
            if (simulate) return 0;
            int slot = keys.length;
            grow(slot + 1);
            writeKey(slot, key);
            amounts[slot] = left;
            mark(slot);
            high = slot + 1;
            return 0;
        }
        return left;
    }

    @Override
    public long extract(K key, long amount, boolean simulate) {
        if (amount <= 0) return 0;
        long left = amount;
        if (uniqueKeys && index != null) {
            int s = indexOf(key);
            if (s >= 0) {
                long stored = amounts[s];
                long n = left < stored ? left : stored;
                if (!simulate) {
                    amounts[s] = stored - n;
                    mark(s);
                }
                left -= n;
            }
        } else {
            int h = high;
            for (int i = 0; i < h; i++) {
                long stored = amounts[i];
                if (stored != 0 && keys[i] == key) {
                    long n = left < stored ? left : stored;
                    if (!simulate) {
                        amounts[i] = stored - n;
                        mark(i);
                    }
                    left -= n;
                    if (left == 0) break;
                }
            }
        }
        long n = amount - left;
        if (n > 0 && !simulate) {
            int h = high;
            if (h > 0 && amounts[h - 1] == 0) trimHigh();
            notifyChanged();
        }
        return n;
    }

    @Override
    public long spaceFor(int slot, K key) {
        return spaceAt(slot, key, true);
    }

    public long spaceForExplicit(int slot, K key) {
        return spaceAt(slot, key, false);
    }

    private long spaceAt(int slot, K key, boolean unique) {
        long stored = amounts[slot];
        if (stored != 0) {
            if (keys[slot] != key) return 0;
        } else if (!(unique ? acceptsEmpty(slot, key) : acceptsEmptyNoUnique(slot, key))) {
            return 0;
        }
        long space = limitFor(key) - stored;
        return space > 0 ? space : 0;
    }

    @Override
    public long count(K key) {
        if (uniqueKeys && index != null) {
            int s = indexOf(key);
            return s >= 0 ? amounts[s] : 0;
        }
        long total = 0;
        int h = high;
        for (int i = 0; i < h; i++) {
            if (amounts[i] != 0 && keys[i] == key) {
                long t = total + amounts[i];
                total = t < 0 ? Long.MAX_VALUE : t;
            }
        }
        return total;
    }

    public int indexOf(AEKey key) {
        if (index != null) {
            int s = index.getInt(key);
            return s >= 0 && amounts[s] != 0 && keys[s] == key ? s : -1;
        }
        int h = high;
        for (int i = 0; i < h; i++) {
            if (amounts[i] != 0 && keys[i] == key) return i;
        }
        return -1;
    }

    public boolean acceptsEmpty(int slot, AEKey key) {
        if (!acceptsEmptyNoUnique(slot, key)) return false;
        if (uniqueKeys) {
            int s = indexOf(key);
            return s < 0 || s == slot;
        }
        return true;
    }

    private boolean acceptsEmptyNoUnique(int slot, AEKey key) {
        if (key.getType() != type) return false;
        if (locked != null && slot >= 0) {
            var l = locked[slot];
            if (l != null && l != key) return false;
        }
        return filter == null || filter.matches(key);
    }

    private static boolean hasTag(AEKey key) {
        if (key instanceof AEItemKey item) return item.hasTag();
        if (key instanceof AEFluidKey fluid) return fluid.hasTag();
        return false;
    }

    private void writeKey(int slot, AEKey key) {
        // 先标记 hasTagged，避免残留同键复写提前返回时漏记标签状态
        if (!hasTagged && hasTag(key)) hasTagged = true;
        var old = keys[slot];
        var idx = index;
        if (old == key) {
            if (idx != null) {
                int prev = idx.put(key, slot);
                if (prev >= 0 && prev != slot && amounts[prev] != 0) index = null;
            }
            return;
        }
        keys[slot] = key;
        uids[slot] = key.getUid();
        if (idx != null) {
            if (old != null && idx.getInt(old) == slot) idx.removeInt(old);
            int prev = idx.put(key, slot);
            if (prev >= 0 && prev != slot && amounts[prev] != 0) index = null;
        }
    }

    private void grow(int size) {
        int n = Math.max(size, keys.length + (keys.length >> 1) + 1);
        var newAmounts = Arrays.copyOf(amounts, n);
        var newUids = Arrays.copyOf(uids, n);
        var newKeys = Arrays.copyOf(keys, n);
        if (locked != null) locked = Arrays.copyOf(locked, n);
        amounts = newAmounts;
        uids = newUids;
        keys = newKeys;
        if (index == null && uniqueKeys) rebuildIndex();
    }

    private void rebuildIndex() {
        if (uniqueKeys && (growable || keys.length >= INDEX_THRESHOLD)) {
            var idx = new AEKeyIntMap<>(keys.length);
            idx.defaultReturnValue(-1);
            int h = high;
            for (int i = 0; i < h; i++) {
                if (amounts[i] != 0 && idx.put(keys[i], i) >= 0) {
                    // Enabling anti-clog must leave existing duplicate stacks accessible.
                    index = null;
                    return;
                }
            }
            index = idx;
        } else {
            index = null;
        }
    }

    public void set(int slot, @Nullable AEKey key, long amount) {
        if (key == null || amount <= 0 || key.getType() != type) {
            amounts[slot] = 0;
            if (slot + 1 == high) trimHigh();
        } else {
            writeKey(slot, key);
            amounts[slot] = amount;
            if (slot >= high) high = slot + 1;
        }
        mark(slot);
        notifyChanged();
    }

    @ApiStatus.Internal
    public void extractQuiet(int slot, long amount) {
        mark(slot);
        if ((amounts[slot] -= amount) == 0 && slot + 1 == high) trimHigh();
    }

    @ApiStatus.Internal
    public void insertQuiet(int slot, AEKey key, long amount) {
        if (amounts[slot] == 0) {
            writeKey(slot, key);
            if (slot >= high) high = slot + 1;
        }
        amounts[slot] += amount;
        mark(slot);
    }

    private void mark(int slot) {
        var v = views;
        if (v != null) v[slot] = null;
    }

    private void markAll() {
        var v = views;
        if (v != null) Arrays.fill(v, null);
    }

    private void trimHigh() {
        var a = amounts;
        int h = high;
        while (h > 0 && a[h - 1] == 0) h--;
        high = h;
        if (h == 0) hasTagged = false;
    }

    @ApiStatus.Internal
    public void notifyChanged() {
        version++;
        changed = true;
        onChanged.run();
        availableStacksCache.markAsDirty();
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        var a = amounts;
        int h = high;
        if (out.isEmpty()) {
            int filled = 0;
            for (int i = 0; i < h; i++) {
                if (a[i] > 0) filled++;
            }
            if (filled == 0) return;
            out.ensureCapacity(filled);
        }
        var k = keys;
        for (int i = 0; i < h; i++) {
            long amount = a[i];
            if (amount > 0) out.add(k[i], amount);
        }
    }

    @Override
    public boolean forEachKey(KeyVisitor visitor) {
        var a = amounts;
        int h = high;
        var k = keys;
        for (int i = 0; i < h; i++) {
            long amount = a[i];
            if (amount > 0) {
                if (visitor.visit(k[i], amount)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean forEachKey(KeyVisitor visitor, boolean extractableOnly) {
        return forEachKey(visitor);
    }

    @Override
    public void getAvailableStacks(KeyCounter out, boolean extractableOnly) {
        getAvailableStacks(out);
    }

    @Override
    public KeyCounter getAvailableStacks() {
        return this.availableStacksCache.getAvailableStacksCache();
    }

    @Override
    public boolean containsAny(Set<AEKey> primaryKeys) {
        var a = amounts;
        var k = keys;
        int h = high;
        for (int i = 0; i < h; i++) {
            if (a[i] > 0 && primaryKeys.contains(k[i].dropSecondary())) return true;
        }
        return false;
    }

    @Override
    public boolean isEmpty() {
        return high == 0;
    }

    public void clear() {
        if (high > 0) Arrays.fill(amounts, 0, high, 0L);
        high = 0;
        hasTagged = false;
        if (index == null && uniqueKeys) rebuildIndex();
        markAll();
        notifyChanged();
    }

    public void copyFrom(KeyInventory<?> other) {
        if (growable && other.keys.length > keys.length) grow(other.keys.length);
        int n = Math.min(other.keys.length, keys.length);
        int h = 0;
        hasTagged = false;
        for (int i = 0; i < n; i++) {
            if (other.amounts[i] > 0 && other.keys[i].getType() == type) {
                writeKey(i, other.keys[i]);
                amounts[i] = other.amounts[i];
                h = i + 1;
            } else {
                amounts[i] = 0;
            }
        }
        for (int i = n; i < keys.length; i++) amounts[i] = 0;
        high = h;
        uniqueKeys = other.uniqueKeys;
        rebuildIndex();
        markAll();
        notifyChanged();
    }

    @Override
    public void writeBuffer(LogicalSide side, @NotNull FriendlyByteBuf buf) {
        buf.writeVarInt(keys.length);
        int h = high;
        for (int i = 0; i < h; i++) {
            if (amounts[i] > 0) {
                buf.writeVarInt(i + 1);
                AEKey.writeKey(buf, keys[i]);
                buf.writeVarLong(amounts[i]);
            }
        }
        buf.writeVarInt(0);
        buf.writeBoolean(uniqueKeys);
    }

    @Override
    public void readBuffer(LogicalSide side, @NotNull FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (growable && size > keys.length && size <= 1 << 16) grow(size);
        Arrays.fill(amounts, 0);
        high = 0;
        hasTagged = false;
        int s;
        while ((s = buf.readVarInt()) != 0) {
            var key = AEKey.readKey(buf);
            long amount = buf.readVarLong();
            put(s - 1, key, amount);
        }
        uniqueKeys = buf.readBoolean();
        rebuildIndex();
        markAll();
        version++;
        onChanged.run();
        availableStacksCache.markAsDirty();
    }

    @Override
    public @NotNull Object writeValue(@NotNull ValueOps ops) {
        int count = 0;
        int h = high;
        for (int i = 0; i < h; i++) {
            if (amounts[i] > 0) count++;
        }
        if (count == 0 && uniqueKeys == defaultUniqueKeys) return ops.createNull();
        return ops.createByteArray(KeyInventoryCodec.encode(this, MAGIC | FLAG_COMPACT | (uniqueKeys ? FLAG_UNIQUE : 0), count));
    }

    @Override
    public void readValue(@NotNull Object data, @NotNull ValueOps ops) {
        Arrays.fill(amounts, 0);
        high = 0;
        hasTagged = false;
        if (ops.isByteArray(data)) {
            byte[] bytes = ops.getByteArray(data);
            int header = bytes.length >= 4 ? (bytes[0] & 0xFF) << 24 | (bytes[1] & 0xFF) << 16 | (bytes[2] & 0xFF) << 8 | bytes[3] & 0xFF : 0;
            if ((header & ~0xFF) == MAGIC && (header & FLAG_COMPACT) != 0) {
                uniqueKeys = (header & FLAG_UNIQUE) != 0;
                try {
                    KeyInventoryCodec.decode(this, bytes);
                } catch (RuntimeException e) {
                    GTCEu.LOGGER.error("Failed to read key inventory", e);
                }
            }
        } else if (!isCompactKeyMap(ops, data)) {
            LegacyKeyInventoryCodec.decode(this, data, ops);
        }
        rebuildIndex();
        markAll();
        version++;
        availableStacksCache.markAsDirty();
    }

    private static boolean isCompactKeyMap(@NotNull ValueOps ops, @NotNull Object data) {
        if (!ops.isList(data)) return false;
        var list = ops.getList(data);
        return !list.isEmpty() && ops.isInt(list.getFirst()) && (ops.getInt(list, 0) & ~0xFF) == MAGIC;
    }

    public ByteArrayTag serializeNBT() {
        return new ByteArrayTag(JavaValueOps.INSTANCE.toBytes(writeValue(JavaValueOps.INSTANCE)));
    }

    public void deserializeNBT(Tag tag) {
        if (tag instanceof ByteArrayTag bytes) {
            readValue(JavaValueOps.INSTANCE.fromBytes(bytes.getAsByteArray()), GTDataFixer.OPS);
        } else if (tag instanceof CompoundTag compound) {
            readValue(ValueCodecs.COMPOUND_TAG.encode(JavaValueOps.INSTANCE, compound), JavaValueOps.INSTANCE);
        }
    }

    void put(int slot, @Nullable AEKey key, long amount) {
        if (key == null || amount <= 0 || slot < 0 || key.getType() != type) return;
        if (slot >= keys.length) {
            if (!growable || slot > 1 << 16) return;
            grow(slot + 1);
        }
        writeKey(slot, key);
        amounts[slot] = amount;
        mark(slot);
        if (slot >= high) high = slot + 1;
    }

    void legacyUniqueKeys(boolean uniqueKeys) {
        this.uniqueKeys = uniqueKeys;
    }

    @Override
    public boolean isDirectKey() {
        return true;
    }
}
