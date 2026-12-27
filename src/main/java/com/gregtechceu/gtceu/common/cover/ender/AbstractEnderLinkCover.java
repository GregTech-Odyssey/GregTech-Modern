package com.gregtechceu.gtceu.common.cover.ender;

import com.gregtechceu.gtceu.api.capability.IControllable;
import com.gregtechceu.gtceu.api.capability.ICoverable;
import com.gregtechceu.gtceu.api.cover.CoverBehavior;
import com.gregtechceu.gtceu.api.cover.CoverDefinition;
import com.gregtechceu.gtceu.api.cover.IUICover;
import com.gregtechceu.gtceu.api.cover.filter.FilterHandler;
import com.gregtechceu.gtceu.api.gui.widget.EnumSelectorWidget;
import com.gregtechceu.gtceu.api.machine.ConditionalSubscriptionHandler;
import com.gregtechceu.gtceu.api.machine.MachineCoverContainer;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.misc.virtualregistry.EntryTypes;
import com.gregtechceu.gtceu.api.misc.virtualregistry.VirtualEnderRegistry;
import com.gregtechceu.gtceu.api.misc.virtualregistry.VirtualEntry;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.common.cover.data.ManualIOMode;
import com.gregtechceu.gtceu.uipro.elements.StatusPanel;
import com.gregtechceu.gtceu.uiwidgets.icon.WidgetIcons;

import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.widget.Widget;

import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import com.gto.datasynclib.annotations.SaveToDisk;
import com.gto.datasynclib.annotations.SyncToClient;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

@SuppressWarnings("SameParameterValue")
public abstract class AbstractEnderLinkCover<T extends VirtualEntry> extends CoverBehavior implements IUICover, IControllable {

    public static final Pattern COLOR_INPUT_PATTERN = Pattern.compile("^[0-9a-fA-F]{0,8}$");
    protected final ConditionalSubscriptionHandler subscriptionHandler;
    // 覆盖板自身的存盘数据可能是快照。解绑时只使用服务端实际登记过的实例和原所属人。
    private VirtualEntry linkedEntry;
    private UUID linkedOwner;
    private String linkedName;
    @SaveToDisk(defaultValue = "FFFFFFFF")
    @SyncToClient
    protected String colorStr = VirtualEntry.DEFAULT_COLOR;
    @Getter
    @SaveToDisk(defaultValue = "PUBLIC")
    @SyncToClient
    protected Permissions permission = Permissions.PUBLIC;
    @Getter
    @SaveToDisk(defaultValue = "true")
    protected boolean isWorkingEnabled = true;
    @Getter
    @SaveToDisk(defaultValue = "DISABLED")
    @SyncToClient
    protected ManualIOMode manualIOMode = ManualIOMode.DISABLED;
    @Getter
    @SaveToDisk(defaultValue = "OUT")
    @SyncToClient(scheduleUpdate = true)
    protected IO io = IO.OUT;

    public AbstractEnderLinkCover(CoverDefinition definition, ICoverable coverHolder, Direction attachedSide) {
        super(definition, coverHolder, attachedSide);
        // 不用 tick 耗时监控：同一个方块实体上可能挂多个 cover，按 entry 缓存的监控器会互相顶掉（先注册的
        // task 生效），这里保持各自的 Runnable。
        subscriptionHandler = new ConditionalSubscriptionHandler(coverHolder, this::update, 20, this::isSubscriptionActive);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (!isRemote()) setVirtualEntry();
        subscriptionHandler.initialize(coverHolder.getLevel());
    }

    @Override
    public boolean canAttach() {
        return super.canAttach() && MetaMachine.getMachine(coverHolder.holder()) != null;
    }

    @Override
    public void onAttached(@NotNull ItemStack itemStack, @NotNull ServerPlayer player) {
        super.onAttached(itemStack, player);
    }

    @Override
    public void onRemoved() {
        super.onRemoved();
        subscriptionHandler.unsubscribe();
        releaseChannel();
    }

    @Override
    public void onUnload() {
        super.onUnload();
        subscriptionHandler.unsubscribe();
        releaseChannel();
    }

    @Override
    public void setWorkingEnabled(boolean isWorkingAllowed) {
        if (this.isWorkingEnabled != isWorkingAllowed) {
            this.isWorkingEnabled = isWorkingAllowed;
            if (!isWorkingAllowed) onTransferStopped();
            subscriptionHandler.updateSubscription();
            coverHolder.onChanged();
        }
    }

    /**
     * 傳輸停止時（切換 IO 模式、或關閉工作開關）呼叫。
     * update() 之後不會再跑，子類別必須在這裡清掉自己殘留的輸出與頻道值，否則會被永久凍結在最後一次的狀態。
     */
    protected void onTransferStopped() {}

    @Override
    public Widget createUIWidget() {
        return EnderLinkUI.create(this);
    }

    public void setIo(IO io) {
        if (io == IO.IN || io == IO.OUT) {
            if (this.io != io) onTransferStopped();
            this.io = io;
            subscriptionHandler.updateSubscription();
        }
    }

    public UUID getOwner() {
        if (permission == Permissions.PRIVATE && coverHolder instanceof MachineCoverContainer mcc) {
            var owner = mcc.getMachine().getOwner();
            return owner != null ? owner.getPlayerUUID() : null;
        }
        return null;
    }

    protected boolean isSubscriptionActive() {
        return isWorkingEnabled && linkedEntry != null;
    }

    protected abstract String identifier();

    protected abstract VirtualEntry getEntry();

    protected abstract void setEntry(VirtualEntry entry);

    protected final String getChannelName() {
        return linkedName == null ? identifier() + colorStr : linkedName;
    }

    protected void setChannelName(String name) {
        if (isRemote()) return;
        // 仅手动选取或输入频道时匹配旧键。重载时即使空频道已清理，也要按存盘的大小写重建。
        var prefix = identifier();
        var key = VirtualEnderRegistry.getInstance().resolveChannelName(getOwner(), getEntryType(), prefix, name);
        colorStr = key.substring(prefix.length());
        setVirtualEntry();
        coverHolder.onChanged();
    }

    protected final String getChannelName(VirtualEntry entry) {
        return entry == linkedEntry ? linkedName : identifier() + entry.getColorStr();
    }

    protected void setPermission(Permissions permission) {
        if (isRemote()) return;
        this.permission = permission;
        setVirtualEntry();
        coverHolder.onChanged();
    }

    protected void setVirtualEntry() {
        var owner = getOwner();
        var registry = VirtualEnderRegistry.getInstance();
        var name = identifier() + colorStr;
        var entry = registry.getOrCreateEntry(owner, getEntryType(), name);
        if (entry == linkedEntry) return;

        entry.setColor(colorStr);
        // 红石覆盖板在 setEntry 中退出旧频道，随后才能判断旧频道是否可删。
        setEntry(entry);
        entry.linkCover();
        releaseChannel();
        linkedEntry = entry;
        linkedOwner = owner;
        linkedName = name;
    }

    private void releaseChannel() {
        if (linkedEntry == null) return;
        linkedEntry.unlinkCover();
        if (linkedEntry.canRemove()) {
            VirtualEnderRegistry.getInstance().deleteEntryIf(linkedOwner, getEntryType(), linkedName, entry -> entry == linkedEntry);
        }
        linkedEntry = null;
        linkedName = null;
        linkedOwner = null;
    }

    protected abstract EntryTypes<T> getEntryType();

    protected void update() {
        if (isSubscriptionActive() && !isRemote()) {
            var owner = getOwner();
            if (!Objects.equals(owner, linkedOwner) || VirtualEnderRegistry.getInstance().getEntry(owner, getEntryType(), linkedName) != linkedEntry) {
                setVirtualEntry();
            }
            transfer();
        }
        subscriptionHandler.updateSubscription();
    }

    protected abstract void transfer();

    protected void setManualIOMode(ManualIOMode manualIOMode) {
        this.manualIOMode = manualIOMode;
        subscriptionHandler.updateSubscription();
    }

    @Nullable
    protected FilterHandler<?, ?> getFilterHandler() {
        return null;
    }

    protected boolean hasManualIO() {
        return true;
    }

    private static final Component IO_TOOLTIP = Component.translatable("cover.ender_link.ui.io.tooltip");

    protected Component ioTooltip() {
        return IO_TOOLTIP;
    }

    protected abstract void addEntryStatus(StatusPanel panel, BooleanSupplier visible);

    protected abstract Component describeEntry(T entry);

    @SuppressWarnings("unchecked")
    final Component summaryOf(VirtualEntry entry) {
        return describeEntry((T) entry);
    }

    protected int getColor() {
        return VirtualEntry.parseColor(this.colorStr);
    }

    @Getter
    protected enum Permissions implements EnumSelectorWidget.SelectableEnum {

        PUBLIC("cover.ender_link.permission.public", WidgetIcons.ACCESS_PUBLIC),
        PRIVATE("cover.ender_link.permission.private", WidgetIcons.ACCESS_PRIVATE);

        private final String tooltip;
        private final IGuiTexture icon;

        Permissions(String tooltip, IGuiTexture icon) {
            this.tooltip = tooltip;
            this.icon = icon;
        }
    }
}
