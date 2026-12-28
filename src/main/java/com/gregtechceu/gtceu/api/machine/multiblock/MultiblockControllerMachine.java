package com.gregtechceu.gtceu.api.machine.multiblock;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.feature.IMachineLife;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiModule;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.machine.multiblockpro.assembly.StructureIssue;
import com.gregtechceu.gtceu.api.misc.TickTimeSampler;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.MultiblockWorldData;
import com.gregtechceu.gtceu.utils.GTUtil;
import com.gregtechceu.gtceu.utils.cache.ClassInstanceCache;

import net.minecraft.ChatFormatting;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import com.gto.datasynclib.LogicalSide;
import com.gto.datasynclib.annotations.RemoteCall;
import com.gto.datasynclib.annotations.SyncToClient;
import com.suried.gtoutils.level.LevelStore;
import com.suried.gtoutils.level.LoadedChunks;
import com.suried.gtoutils.schedule.SchedulerRegistry;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import it.unimi.dsi.fastutil.objects.ReferenceSet;
import it.unimi.dsi.fastutil.objects.ReferenceSets;
import lombok.Getter;
import org.jetbrains.annotations.MustBeInvokedByOverriders;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class MultiblockControllerMachine extends MetaMachine implements IMultiController, IMachineLife {

    protected volatile MultiblockState multiblockState;
    protected IMultiPart[] parts = new IMultiPart[0];
    protected final List<IMultiModule<?>> modules = new ArrayList<>();
    protected final ClassInstanceCache<IMultiPart> partByClass = new ClassInstanceCache<>(() -> Arrays.asList(parts));

    @Getter
    @SyncToClient(listener = "onPartsUpdated")
    protected BlockPos[] partPositions = new BlockPos[0];
    @Getter
    @SyncToClient(scheduleUpdate = true)
    protected boolean isFormed;

    @Getter
    @SyncToClient
    protected boolean isFlipped;

    protected volatile boolean checking;

    protected volatile int waitingTime;

    protected boolean toldNotFormed = false;

    /**
     * 结构检查的耗时（按刻摊销，Jade 用）：{@link #asyncCheckPattern} 里的两段扫描都计进来。
     *
     * <p>
     * 窗口取 200 刻而不是默认 40：异步检查是每 2 秒（40 刻）一次，窗口太短会每次都在开 / 停之间来回跳。
     *
     * <p>
     * 开了 {@link TickTimeSampler#alwaysRecord()}：检查是后台自己跑的（没人看也在跑），等玩家打开 Jade 再开窗的话，
     * 看到的永远是上一次甚至 0；一直记录才能随时看到最新的值。
     */
    @Getter
    protected final TickTimeSampler structureCheckSampler = new TickTimeSampler(200).alwaysRecord();

    /**
     * Cache for rendering highlight boxes on client side.
     * rendering is done in GTOCore
     */
    public static final Multimap<UUID, Component> MESSAGE_CACHE = HashMultimap.create();
    private static final LevelStore<LongSet> HIGHLIGHT_CACHE = LevelStore.create(LongOpenHashSet::new);
    public static boolean sendMessage;

    public static LongSet getHighlightCache(@Nullable Level level) {
        return level == null ? LongSets.emptySet() : HIGHLIGHT_CACHE.get(level);
    }

    public MultiblockControllerMachine(MetaMachineBlockEntity holder) {
        super(holder);
    }

    @Override
    public MultiblockMachineDefinition getDefinition() {
        return (MultiblockMachineDefinition) definition;
    }

    @Override
    @MustBeInvokedByOverriders
    public void onLoad() {
        super.onLoad();
        if (getLevel() instanceof ServerLevel serverLevel) {
            multiblockState = new MultiblockState(this, getLevel(), getPos());
            MultiblockWorldData.getOrCreate(serverLevel).addAsyncLogic(this);
        } else if (isFormed) {
            onStructureFormedClient();
        } else {
            getHighlightCache(getLevel()).add(getPos().asLong());
        }
    }

    @Override
    @MustBeInvokedByOverriders
    public void onUnload() {
        super.onUnload();
        if (getLevel() instanceof ServerLevel serverLevel) {
            var state = getMultiblockState();
            var data = MultiblockWorldData.getOrCreate(serverLevel);
            data.removeAsyncLogic(this);
            checking = false;
            state.removeShared();
            // 区块卸载只解绑运行中的关联，不能走解体逻辑重置配方进度。
            if (isFormed) detachParts();
            // 清理必须在宿主移除后仍能执行，且只能移除本次加载的状态。
            SchedulerRegistry.of(serverLevel).schedule(() -> data.removeMapping(state));
        } else {
            getHighlightCache(getLevel()).remove(getPos().asLong());
            onStructureInvalidClient();
        }
    }

    @Override
    public void onMachinePlaced(@Nullable LivingEntity player, ItemStack stack) {
        toldNotFormed = true; // newly placed machine won't tell invalid structure
    }

    @Override
    public MultiblockState getMultiblockState() {
        if (multiblockState == null) {
            multiblockState = new MultiblockState(this, getLevel(), getPos());
        }
        return multiblockState;
    }

    protected void onPartsUpdated(BlockPos[] newValue, BlockPos[] oldValue) {
        var list = new ArrayList<IMultiPart>();
        for (var pos : newValue) {
            if (getMachine(getLevel(), pos) instanceof IMultiPart part) {
                if (part instanceof IMultiModule<?> module) continue;
                list.add(part);
            }
        }
        parts = list.toArray(new IMultiPart[0]);
        partByClass.clear();
    }

    protected void updatePartPositions() {
        this.partPositions = new BlockPos[this.parts.length];
        for (int i = 0; i < this.parts.length; i++) {
            this.partPositions[i] = this.parts[i].self().getPos();
        }
    }

    @Override
    public <T> T[] getParts(Class<T> type) {
        resolveMissingParts();
        return partByClass.getInstance(type);
    }

    @Override
    public IMultiPart[] getParts() {
        resolveMissingParts();
        return this.parts;
    }

    // for the client side: part block entities may load after partPositions arrives, or the chunk unloaded
    private void resolveMissingParts() {
        if (parts.length != this.partPositions.length) {
            onPartsUpdated(this.partPositions, this.partPositions);
        }
    }

    //////////////////////////////////////
    // *** Multiblock LifeCycle ***//
    //////////////////////////////////////
    @Getter
    private final Lock patternLock = new ReentrantLock();

    @Override
    public boolean checkPattern() {
        if (waitingTime < 1) {
            var structure = getDefinition().getStructure();
            var state = getMultiblockState();
            state.clearCache();
            boolean result = false;
            if (structure != null) {
                result = structure.match(state, false);
                if (result && !state.blockEntityCache.isEmpty() && getLevel() instanceof ServerLevel serverLevel) {
                    var c = state.blockEntityCache.longStream().mapToObj(BlockPos::of).toList();
                    SchedulerRegistry.of(serverLevel).schedule(0, holder, () -> {
                        if (state == multiblockState) c.forEach(pos -> serverLevel.getChunkAt(pos).removeBlockEntityTicker(pos));
                    });
                }
                state.clearCache();
            }
            if (result) {
                state.addShared();
                state.freeze();
                waitingTime = 0;
                return true;
            } else if (!isIssue(state.getIssue(), StructureIssue.UNLOADED) && hasCheckButton()) {
                waitingTime = 10;
            } else {
                waitingTime = 1;
            }
        } else {
            waitingTime--;
        }
        return false;
    }

    @Override
    public void asyncCheckPattern(MultiblockWorldData data) {
        if (checking || isRemoved()) return;
        if (getLevel() instanceof ServerLevel serverLevel) {
            // 结构检查的耗时：这一段跑在 MultiblockWorldData 的异步线程上，Jade 在服务端线程读（见 TickTimeSampler）
            structureCheckSampler.insertStart(holder.getOffsetTimer());
            boolean scheduled = false;
            checking = true;
            var state = getMultiblockState();
            try {
                boolean matched = checkPatternWithTryLock();
                if (state != multiblockState || isRemoved()) return;
                if (matched) {
                    SchedulerRegistry.of(serverLevel).schedule(0, holder, () -> {
                        // 同一个方块实体也可能已重新加载，旧回调不能改写新一轮的 checking。
                        if (state != multiblockState) return;
                        // 延时到服务端线程上的那次检查（requiresServerCheck 时是第二遍完整扫描）
                        structureCheckSampler.insertStart(holder.getOffsetTimer());
                        try {
                            if (LoadedChunks.blockEntity(serverLevel, getPos()) != holder) {
                                state.removeShared();
                                return;
                            }
                            if ((requiresServerCheck() || hasRemovedParts()) && !checkPatternWithLock()) return;
                            isFlipped = state.isNeededFlip();
                            onStructureFormed();
                            requestSync();
                            if (!isFormed || state != multiblockState) return;
                            data.addMapping(state);
                            data.removeAsyncLogic(this);
                        } finally {
                            if (state == multiblockState) checking = false;
                            structureCheckSampler.insertEnd();
                        }
                    });
                    scheduled = true;
                } else {
                    if (sendMessage && state.getReportedIssue() != null && !toldNotFormed && getOwner() != null) {
                        SchedulerRegistry.of(serverLevel).schedule(0, holder, () -> getOwner().getMembers().forEach(uuid -> {
                            Player p = serverLevel.getPlayerByUUID(uuid);
                            Component m = Component.translatable("gtocore.multiblock.invalid.message",
                                    getDefinition().get().getName().withStyle(ChatFormatting.YELLOW),
                                    Component.literal(getPos().toShortString()).withStyle(ChatFormatting.AQUA));
                            if (p != null) p.sendSystemMessage(m); // this player is online
                            else MESSAGE_CACHE.put(uuid, m); // cache message for offline player
                        }));
                        toldNotFormed = true;
                    }
                }
            } catch (RuntimeException | Error e) {
                // 匹配可能已经登记了独占部件，但服务端回调还没有接管。
                state.removeShared();
                throw e;
            } finally {
                if (!scheduled && state == multiblockState) checking = false;
                structureCheckSampler.insertEnd();
            }
        }
    }

    private static boolean isIssue(@Nullable StructureIssue issue, StructureIssue.Type type) {
        return issue != null && issue.getType() == type;
    }

    private boolean hasRemovedParts() {
        for (var part : getAssembly().getParts()) {
            if (part.self().isRemoved()) return true;
        }
        return false;
    }

    @OnlyIn(Dist.CLIENT)
    public void setFormed() {
        isFormed = true;
    }

    @RemoteCall(side = LogicalSide.CLIENT)
    @MustBeInvokedByOverriders
    public void onStructureFormedClient() {
        var level = getLevel();
        if (level == null) return;
        getHighlightCache(level).remove(holder.longPos);
    }

    @MustBeInvokedByOverriders
    protected void onStructureFormedAfter() {
        remoteCall("onStructureFormedClient");
    }

    @Override
    @MustBeInvokedByOverriders
    public void onStructureFormed() {
        if (getLevel() instanceof ServerLevel serverLevel) {
            var state = multiblockState;
            SchedulerRegistry.of(serverLevel).schedule(0, holder, () -> {
                if (isFormed && state == multiblockState) onStructureFormedAfter();
            });
        }
        isFormed = true;
        var assemblyParts = getAssembly().getParts();
        // 洁净室缩层复检成功时不会先解体，覆盖旧列表前只解绑退出结构的实例。
        detachMissingParts(assemblyParts);
        modules.clear();
        var list = new ArrayList<IMultiPart>(assemblyParts.size());
        for (IMultiPart part : assemblyParts) {
            if (shouldAddPartToController(part)) {
                if (part instanceof IMultiModule<?> module) {
                    modules.add(module);
                } else {
                    list.add(part);
                }
                part.addedToController(this);
            }
        }
        parts = list.toArray(new IMultiPart[0]);
        var sorter = getPartSorter();
        if (sorter != null) {
            Arrays.sort(parts, sorter);
        }
        partByClass.clear();
        updatePartPositions();
    }

    @RemoteCall(side = LogicalSide.CLIENT)
    @MustBeInvokedByOverriders
    public void onStructureInvalidClient() {
        var level = GTUtil.getClientLevel();
        if (level == null || isRemoved()) return;
        getHighlightCache(level).add(holder.longPos);
    }

    protected void onStructureInvalidAfter() {
        remoteCall("onStructureInvalidClient");
    }

    @Override
    @MustBeInvokedByOverriders
    public void onStructureInvalid() {
        getMultiblockState().removeShared();
        detachParts();
        if (getLevel() instanceof ServerLevel serverLevel) {
            SchedulerRegistry.of(serverLevel).schedule(0, holder, this::onStructureInvalidAfter);
        }
    }

    private void detachParts() {
        isFormed = false;
        detachMissingParts(ReferenceSets.emptySet());
        modules.clear();
        this.parts = new IMultiPart[0];
        partByClass.clear();
        updatePartPositions();
    }

    private void detachMissingParts(ReferenceSet<IMultiPart> assemblyParts) {
        for (var module : modules) {
            if (assemblyParts.contains(module) && shouldAddPartToController(module)) continue;
            if (module.getController() == this) module.removedFromController(this);
        }
        for (var part : parts) {
            if (assemblyParts.contains(part) && shouldAddPartToController(part)) continue;
            if (part.getControllers().contains(this)) part.removedFromController(this);
        }
    }

    @Override
    public void onRotated(Direction oldFacing, Direction newFacing) {
        super.onRotated(oldFacing, newFacing);
        if (oldFacing != newFacing) {
            requestCheck();
        }
    }

    public boolean allowFlip() {
        return getDefinition().isAllowFlip();
    }

    @Override
    public void setUpwardsFacing(Direction upwardsFacing) {
        if (!getDefinition().isAllowExtendedFacing()) {
            return;
        }
        if (upwardsFacing.getAxis() == Direction.Axis.Y) {
            GTCEu.LOGGER.error("Tried to set upwards facing to invalid facing {}! Skipping", upwardsFacing);
            return;
        }
        var blockState = getBlockState();
        if (blockState.getBlock() instanceof MetaMachineBlock && blockState.getValue(MetaMachineBlock.UPWARDS_FACING_PROPERTY) != upwardsFacing) {
            getLevel().setBlockAndUpdate(getPos(), blockState.setValue(MetaMachineBlock.UPWARDS_FACING_PROPERTY, upwardsFacing));
            if (getLevel() != null && !getLevel().isClientSide) {
                notifyNeighborsUpdate();
                onChanged();
                requestCheck();
            }
        }
    }

    @Override
    protected InteractionResult onWrenchClick(Player playerIn, InteractionHand hand, Direction gridSide, BlockHitResult hitResult) {
        if (gridSide == getFrontFacing() && allowExtendedFacing()) {
            setUpwardsFacing(playerIn.isShiftKeyDown() ? getUpwardsFacing().getCounterClockWise() : getUpwardsFacing().getClockWise());
            return InteractionResult.sidedSuccess(playerIn.level().isClientSide);
        }
        if (playerIn.isShiftKeyDown()) {
            if (gridSide == getFrontFacing() || !isFacingValid(gridSide)) {
                return InteractionResult.FAIL;
            }
            if (!isRemote()) {
                setFrontFacing(gridSide);
            }
            return InteractionResult.sidedSuccess(playerIn.level().isClientSide);
        }
        return super.onWrenchClick(playerIn, hand, gridSide, hitResult);
    }

    @Override
    public void setFrontFacing(Direction facing) {
        super.setFrontFacing(facing);
        if (getLevel() != null && !getLevel().isClientSide) {
            requestCheck();
        }
    }

    @Override
    public void requestCheck() {
        if (!checking && isFormed && getLevel() instanceof ServerLevel serverLevel) {
            patternLock.lock();
            try {
                if (isFormed) {
                    if (requiresServerCheck() && checkPatternWithLock()) {
                        isFlipped = getMultiblockState().isNeededFlip();
                        onStructureFormed();
                        if (isFormed) {
                            requestSync();
                            return;
                        }
                    }
                    isFlipped = false;
                    if (isFormed) onStructureInvalid();
                    requestSync();
                    var mwsd = MultiblockWorldData.getOrCreate(serverLevel);
                    mwsd.removeMapping(getMultiblockState());
                    mwsd.addAsyncLogic(this);
                }
            } finally {
                patternLock.unlock();
            }
        }
    }

    @Override
    public void setWaitingTime(int time) {
        waitingTime = time;
    }

    @Override
    public int getWaitingTime() {
        return waitingTime;
    }

    @Override
    public boolean checking() {
        return checking;
    }

    @Override
    public MultiblockControllerMachine self() {
        return this;
    }
}
