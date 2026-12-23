package com.gregtechceu.gtceu.common.blockentity;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityWatch;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.blockentity.PipeBlockEntity;
import com.gregtechceu.gtceu.api.cover.CoverBehavior;
import com.gregtechceu.gtceu.api.cover.filter.ItemFilter;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.ItemPipeProperties;
import com.gregtechceu.gtceu.api.machine.feature.IAutoOutput;
import com.gregtechceu.gtceu.api.transfer.forge.ForgeAdapters;
import com.gregtechceu.gtceu.api.transfer.key.IKeyHandler;
import com.gregtechceu.gtceu.api.transfer.key.KeyTransfer;
import com.gregtechceu.gtceu.api.transfer.key.Keys;
import com.gregtechceu.gtceu.common.block.ItemPipeBlock;
import com.gregtechceu.gtceu.common.cover.ItemFilterCover;
import com.gregtechceu.gtceu.common.pipelike.item.ItemNetHandler;
import com.gregtechceu.gtceu.common.pipelike.item.ItemPipeNet;
import com.gregtechceu.gtceu.common.pipelike.item.ItemPipeType;
import com.gregtechceu.gtceu.utils.FacingPos;
import com.gregtechceu.gtceu.utils.GTUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.EmptyHandler;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKeyTypes;
import appeng.api.storage.AEKeyFilter;
import appeng.api.storage.MEStorage;
import appeng.api.storage.MEStorageHost;
import appeng.api.storage.StorageAccess;
import appeng.capabilities.Capabilities;
import com.gto.fastcollection.fastutil.O2IOpenCacheHashMap;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.EnumMap;

public final class ItemPipeBlockEntity extends PipeBlockEntity<ItemPipeType, ItemPipeProperties> implements MEStorageHost {

    private WeakReference<ItemPipeNet> currentItemPipeNet = new WeakReference<>(null);
    private final EnumMap<Direction, ItemNetHandler> handlers = new EnumMap<>(Direction.class);
    @Getter
    private final O2IOpenCacheHashMap<FacingPos> transferred = new O2IOpenCacheHashMap<>();
    private ItemNetHandler defaultHandler;
    @SuppressWarnings("unchecked")
    private final LazyOptional<IItemHandler>[] capabilityCache = new LazyOptional[6];
    @SuppressWarnings("unchecked")
    private final LazyOptional<MEStorage>[] storageCache = new LazyOptional[6];
    @SuppressWarnings("unchecked")
    private final IKeyHandler<AEItemKey>[] exposed = new IKeyHandler[6];
    private int storageEpoch;
    private int transferredItems = 0;
    private long timer = -1;
    private long idlePeriods;

    public ItemPipeBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        super(type, pos, blockState);
    }

    public static ItemPipeBlockEntity create(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        return new ItemPipeBlockEntity(type, pos, blockState);
    }

    public long getLevelTime() {
        return hasLevel() ? getLevel().getGameTime() : 0L;
    }

    @Override
    @NotNull
    public <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            if (side != null && isConnected(side)) {
                return ForgeCapabilities.ITEM_HANDLER.orEmpty(cap, getItemCapability(side));
            }
            return LazyOptional.empty();
        }
        if (cap == Capabilities.STORAGE) {
            return side != null && isConnected(side) ? getStorageCapability(side).cast() : LazyOptional.empty();
        }
        return super.getCapability(cap, side);
    }

    private LazyOptional<IItemHandler> getItemCapability(Direction side) {
        var cached = capabilityCache[side.ordinal()];
        if (cached != null) return cached;
        if (isRemote()) return LazyOptional.of(() -> EmptyHandler.INSTANCE);
        ensureHandlersInitialized();
        checkNetwork();
        if (this.currentItemPipeNet.get() == null) return LazyOptional.of(() -> EmptyHandler.INSTANCE);
        var handler = exposedHandler(side);
        if (handler == null) return LazyOptional.empty();
        var adapter = ForgeAdapters.items(handler);
        cached = LazyOptional.of(() -> adapter);
        capabilityCache[side.ordinal()] = cached;
        return cached;
    }

    private LazyOptional<MEStorage> getStorageCapability(Direction side) {
        var cached = storageCache[side.ordinal()];
        if (cached != null) return cached;
        var handler = exposedHandler(side);
        if (handler == null) return LazyOptional.empty();
        cached = LazyOptional.of(() -> handler);
        storageCache[side.ordinal()] = cached;
        return cached;
    }

    private @Nullable IKeyHandler<AEItemKey> exposedHandler(Direction side) {
        int i = side.ordinal();
        var handler = exposed[i];
        if (handler == null) exposed[i] = handler = getHandler(side, true);
        return handler;
    }

    @Override
    public @Nullable MEStorage getMEStorage(@Nullable Direction side) {
        return side != null && isConnected(side) ? exposedHandler(side) : null;
    }

    @Override
    public int storageEpoch() {
        return storageEpoch;
    }

    @Override
    public void onJoinedNet() {
        invalidateCapabilityCache();
        if (level != null) level.updateNeighborsAt(getBlockPos(), getBlockState().getBlock());
    }

    @Override
    public void invalidateCapabilityCache() {
        storageEpoch = storageEpoch + 1 & Integer.MAX_VALUE;
        Arrays.fill(exposed, null);
        for (int i = 0; i < 6; i++) {
            var cached = capabilityCache[i];
            if (cached != null) {
                capabilityCache[i] = null;
                cached.invalidate();
            }
            var storage = storageCache[i];
            if (storage != null) {
                storageCache[i] = null;
                storage.invalidate();
            }
        }
        BlockEntityWatch.changed(this);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        invalidateCapabilityCache();
    }

    private void ensureHandlersInitialized() {
        if (handlers.isEmpty()) initHandlers();
    }

    public void initHandlers() {
        ItemPipeNet net = getItemPipeNet();
        if (net == null) {
            return;
        }
        invalidateCapabilityCache();
        for (Direction facing : GTUtil.DIRECTIONS) {
            handlers.put(facing, new ItemNetHandler(net, this, facing));
        }
        defaultHandler = new ItemNetHandler(net, this, null);
    }

    public void checkNetwork() {
        if (defaultHandler != null) {
            ItemPipeNet current = getItemPipeNet();
            if (defaultHandler.getNet() != current) {
                defaultHandler.updateNetwork(current);
                for (ItemNetHandler handler : handlers.values()) {
                    handler.updateNetwork(current);
                }
                invalidateCapabilityCache();
            }
        }
    }

    @Nullable
    public ItemPipeNet getItemPipeNet() {
        if (level instanceof ServerLevel serverLevel && getBlockState().getBlock() instanceof ItemPipeBlock itemPipeBlock) {
            ItemPipeNet currentItemPipeNet = this.currentItemPipeNet.get();
            if (currentItemPipeNet != null && currentItemPipeNet.isValid() && currentItemPipeNet.containsNode(getPipeLongPos())) return currentItemPipeNet;
            currentItemPipeNet = itemPipeBlock.getWorldPipeNet(serverLevel).getNetFromPos(getBlockPos(), getPipeLongPos());
            if (currentItemPipeNet != null) {
                this.currentItemPipeNet = new WeakReference<>(currentItemPipeNet);
                return currentItemPipeNet;
            }
        }
        currentItemPipeNet.clear();
        return null;
    }

    /**
     * every time the transferred variable is accessed this method should be called
     * if 20 ticks passed since the last access it will reset it
     * this method is equal to
     * 
     * @code {
     *       if (++time % 20 == 0) {
     *       this.transferredItems = 0;
     *       }
     *       }
     *       <p/>
     *       if it was in a ticking TileEntity
     */
    private static final long PERIOD_TICKS = 20L;

    private void updateTransferredState() {
        long currentTime = getLevelTime();
        if (this.timer < 0 || currentTime < this.timer) {
            this.transferredItems = 0;
            this.idlePeriods = 0;
            this.timer = currentTime;
            return;
        }
        long elapsed = (currentTime - this.timer) / PERIOD_TICKS;
        if (elapsed <= 0) return;
        this.idlePeriods = addIdlePeriods(this.idlePeriods, this.transferredItems == 0 ? elapsed : elapsed - 1);
        this.transferredItems = 0;
        this.timer += elapsed * PERIOD_TICKS;
    }

    public int getProjectedTransferredItems() {
        long currentTime = getLevelTime();
        if (this.timer < 0 || currentTime < this.timer) return 0;
        return currentTime - this.timer >= PERIOD_TICKS ? 0 : this.transferredItems;
    }

    public long getProjectedIdlePeriods() {
        long currentTime = getLevelTime();
        if (this.timer < 0 || currentTime < this.timer) return 0;
        long elapsed = (currentTime - this.timer) / PERIOD_TICKS;
        if (elapsed <= 0) return this.idlePeriods;
        return addIdlePeriods(this.idlePeriods, this.transferredItems == 0 ? elapsed : elapsed - 1);
    }

    public void addTransferredItems(int amount) {
        if (amount <= 0) return;
        updateTransferredState();
        this.transferredItems += amount;
        this.idlePeriods = 0;
    }

    public void addTransferredItemsExact(int amount, int maxPerPeriod) {
        if (amount <= 0) return;
        updateTransferredState();
        this.transferredItems = settleExactTransferred(this.transferredItems, amount, maxPerPeriod);
        // 整批结算后丢弃多余闲置周期，防止长期闲置后同 tick 突发多批
        this.idlePeriods = 0;
    }

    public int getTransferredItems() {
        updateTransferredState();
        return this.transferredItems;
    }

    public long getIdlePeriods() {
        updateTransferredState();
        return this.idlePeriods;
    }

    public boolean canTransferExact(int maxPerPeriod, int exactAmount) {
        updateTransferredState();
        return hasExactQuota(this.transferredItems, this.idlePeriods, maxPerPeriod, exactAmount);
    }

    public static boolean hasExactQuota(int transferred, long idlePeriods, int maxPerPeriod, int exactAmount) {
        if (maxPerPeriod <= 0) return false;
        long neededExtra = exactAmount - ((long) maxPerPeriod - transferred);
        if (neededExtra <= 0) return true;
        long neededIdlePeriods = (neededExtra + maxPerPeriod - 1) / maxPerPeriod;
        return idlePeriods >= neededIdlePeriods;
    }

    public static int settleExactTransferred(int transferred, int amount, int maxPerPeriod) {
        if (maxPerPeriod <= 0) return transferred + amount;
        long used = (long) transferred + amount;
        if (used <= maxPerPeriod) return (int) used;
        long extra = used - maxPerPeriod;
        long periodsUsed = (extra + maxPerPeriod - 1) / maxPerPeriod;
        return (int) (extra - (periodsUsed - 1) * maxPerPeriod);
    }

    private static long addIdlePeriods(long current, long delta) {
        if (delta <= 0) return current;
        return Long.MAX_VALUE - current < delta ? Long.MAX_VALUE : current + delta;
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        this.handlers.clear();
        invalidateCapabilityCache();
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        updateAutoTransferTick();
    }

    @Override
    protected void blockedChanged(boolean isBlocked) {
        updateAutoTransferTick();
    }

    @Override
    protected void updateNetworkConnection(Direction side, boolean connected) {
        super.updateNetworkConnection(side, connected);
        invalidateCapabilityCache();
        updateAutoTransferTick();
    }

    @Override
    public void onNeighborChanged() {
        super.onNeighborChanged();
        updateAutoTransferTick();
    }

    @Override
    protected void onWorkingEnabledChanged() {
        updateAutoTransferTick();
    }

    private void updateAutoTransferTick() {
        updateTransferTick(isWorkingEnabled() && blockedSide != null && isBlocked(blockedSide), this::autoTransfer);
    }

    private void autoTransfer() {
        if (!isWorkingEnabled()) {
            // a paused pipe releases its tick, it is restarted once the pipe is resumed
            updateTransferTick(false, this::autoTransfer);
            return;
        }
        ensureHandlersInitialized();
        checkNetwork();
        if (this.currentItemPipeNet.get() == null) return;
        boolean hasHandler = false;
        int throughput = (int) ((getNodeData().getTransferRate() * 64) + 0.5);
        autoTransfer = true;
        for (Direction facing : GTUtil.DIRECTIONS) {
            if (facing != blockedSide && isConnected(facing)) {
                var be = getNeighborBlockEntity(facing);
                if (be == null || be instanceof PipeBlockEntity<?, ?>) continue;
                // the neighbour pushes into the pipe on its own, so do not pull from it as well
                if (be instanceof MetaMachineBlockEntity machineBlock && machineBlock.metaMachine instanceof IAutoOutput autoOutput && autoOutput.isAutoOutputtingItems(facing.getOpposite())) {
                    continue;
                }
                @SuppressWarnings("unchecked")
                var handler = (IKeyHandler<AEItemKey>) blockEntityDirectionCache.getAdjacentKeyHandler(be, facing, AEKeyTypes.ITEMS, StorageAccess.EXTRACT);
                if (handler != null) {
                    hasHandler = true;
                    throughput -= (int) KeyTransfer.transfer(handler, handlers.getOrDefault(facing, defaultHandler), throughput, getCoverContainer().getCoverAtSide(facing) instanceof ItemFilterCover filterCover ? itemFilter(filterCover.getItemFilter()) : null);
                    if (throughput <= 0) break;
                }
            }
        }
        autoTransfer = false;
        if (!hasHandler) {
            transferSubs.cancel();
            transferSubs = null;
        }
    }

    private static AEKeyFilter itemFilter(ItemFilter filter) {
        return key -> key instanceof AEItemKey itemKey && filter.test(Keys.displayStack(itemKey));
    }

    @Nullable
    public IKeyHandler<AEItemKey> getHandler(@Nullable Direction side, boolean useCoverCapability) {
        if (isRemote()) return null;
        ensureHandlersInitialized();
        checkNetwork();
        if (this.currentItemPipeNet.get() == null) return null;
        ItemNetHandler handler = handlers.getOrDefault(side, defaultHandler);
        if (!useCoverCapability || side == null) return handler;
        CoverBehavior cover = getCoverContainer().getCoverAtSide(side);
        return cover != null ? cover.getItemHandlerCap(handler) : handler;
    }
}
