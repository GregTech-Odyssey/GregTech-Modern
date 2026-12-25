package com.gregtechceu.gtceu.common.cover;

import com.gregtechceu.gtceu.api.capability.ICoverable;
import com.gregtechceu.gtceu.api.cover.CoverDefinition;
import com.gregtechceu.gtceu.api.cover.filter.ItemFilter;
import com.gregtechceu.gtceu.api.cover.filter.SimpleItemFilter;
import com.gregtechceu.gtceu.api.transfer.key.IKeyHandler;
import com.gregtechceu.gtceu.api.transfer.key.IKeyHandler.StockLimit;
import com.gregtechceu.gtceu.api.transfer.key.KeyInventory;
import com.gregtechceu.gtceu.api.transfer.key.KeyTransfer;
import com.gregtechceu.gtceu.api.transfer.key.Keys;
import com.gregtechceu.gtceu.common.cover.data.TransferMode;
import com.gregtechceu.gtceu.uipro.LayoutStyle;
import com.gregtechceu.gtceu.uipro.UIElement;
import com.gregtechceu.gtceu.uipro.elements.NumberField;
import com.gregtechceu.gtceu.uipro.elements.TextLine;
import com.gregtechceu.gtceu.uipro.styletemplate.UISizes;
import com.gregtechceu.gtceu.uipro.styletemplate.UITheme;
import com.gregtechceu.gtceu.uiwidgets.cover.CoverUIs;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.KeyVisitor;
import com.gto.datasynclib.annotations.SaveToDisk;
import com.gto.datasynclib.annotations.SyncToClient;
import it.unimi.dsi.fastutil.objects.Reference2LongMaps;
import lombok.Getter;

import java.util.List;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class RobotArmCover extends ConveyorCover {

    private static final Component SUPPLY_AMOUNT = Component.translatable("cover.robotic_arm.ui.supply_amount");
    private static final Component KEEP_AMOUNT = Component.translatable("cover.robotic_arm.ui.keep_amount");
    private static final Component AMOUNT_TOOLTIP = Component.translatable("cover.robotic_arm.ui.amount.tooltip");
    private static final Component AMOUNT_FROM_FILTER = Component.translatable("cover.conveyor.ui.amount_from_filter");
    private static final Component AMOUNT_UNUSED = Component.translatable("cover.robotic_arm.ui.amount_unused");
    private static final Component TRANSFER_MODE_TITLE = Component.translatable("cover.robotic_arm.ui.transfer_mode");
    private static final Component[] TRANSFER_MODE_TOOLTIPS = {
            Component.translatable("cover.robotic_arm.transfer_mode.description.0"),
            Component.translatable("cover.robotic_arm.transfer_mode.description.1"),
            Component.translatable("cover.robotic_arm.transfer_mode.description.2")
    };

    @Getter
    @SaveToDisk
    @SyncToClient
    protected TransferMode transferMode;
    @Getter
    @SaveToDisk
    protected int globalTransferLimit;
    protected int itemsTransferBuffered;
    private final StockLimit<AEItemKey> keepLimit = this::missing;
    private Item countedItem;
    private long countedAmount;
    private final KeyVisitor countVariants = (key, amount) -> {
        if (amount > 0 && key instanceof AEItemKey item && item.getItem() == countedItem) {
            countedAmount = Keys.add(countedAmount, amount);
        }
        return false;
    };

    public RobotArmCover(CoverDefinition definition, ICoverable coverHolder, Direction attachedSide, int tier, int maxTransferRate) {
        super(definition, coverHolder, attachedSide, tier, maxTransferRate);
        setTransferMode(TransferMode.TRANSFER_ANY);
    }

    public RobotArmCover(CoverDefinition definition, ICoverable coverHolder, Direction attachedSide, int tier) {
        this(definition, coverHolder, attachedSide, tier, CONVEYOR_SCALING.applyAsInt(tier));
    }

    @Override
    protected int doTransferItems(IKeyHandler<AEItemKey> itemHandler, IKeyHandler<AEItemKey> myItemHandler, int maxTransferAmount) {
        return switch (transferMode) {
            case TRANSFER_ANY -> moveInventoryItems(itemHandler, myItemHandler, maxTransferAmount);
            case TRANSFER_EXACT -> doTransferExact(itemHandler, myItemHandler, maxTransferAmount);
            case KEEP_EXACT -> doKeepExact(itemHandler, myItemHandler, maxTransferAmount);
        };
    }

    protected int doTransferExact(IKeyHandler<AEItemKey> sourceInventory, IKeyHandler<AEItemKey> targetInventory, int maxTransferAmount) {
        if (KeyTransfer.storageIdentity(sourceInventory) == KeyTransfer.storageIdentity(targetInventory)) return 0;
        long maxTotalTransferAmount = (long) maxTransferAmount + itemsTransferBuffered;
        // 唯一可能有货的槽是首槽时，直接检查整批，省去按键汇总和遍历。
        if (sourceInventory instanceof KeyInventory<AEItemKey> inventory && inventory.high() <= 1) {
            if (inventory.high() == 0) return 0;
            var key = inventory.keyAt(0);
            int batch = getFilteredItemAmount(key);
            if (batch <= 0 || inventory.amountAt(0) < batch) return 0;
            if (maxTotalTransferAmount < batch) {
                itemsTransferBuffered += maxTransferAmount;
                return 0;
            }
            int moved = moveInventoryItemsExact(sourceInventory, targetInventory, key, batch);
            if (moved > 0) itemsTransferBuffered = 0;
            return Math.min(moved, maxTransferAmount);
        }
        var sourceItemAmounts = countInventoryItems(sourceInventory);
        int itemsTransferred = 0;
        boolean notEnoughTransferRate = false;
        for (var it = Reference2LongMaps.fastIterator(sourceItemAmounts); it.hasNext();) {
            var entry = it.next();
            AEItemKey key = entry.getKey();
            int itemToMoveAmount = getFilteredItemAmount(key);
            if (itemToMoveAmount <= 0 || entry.getLongValue() < itemToMoveAmount) {
                continue;
            }
            if (maxTotalTransferAmount >= itemToMoveAmount) {
                int transferred = moveInventoryItemsExact(sourceInventory, targetInventory, key, itemToMoveAmount);
                itemsTransferred += transferred;
                maxTotalTransferAmount -= transferred;
            } else {
                notEnoughTransferRate = true;
            }
        }
        if (itemsTransferred > 0) {
            itemsTransferBuffered = 0;
        } else if (notEnoughTransferRate) {
            itemsTransferBuffered += maxTransferAmount;
        }
        return Math.min(itemsTransferred, maxTransferAmount);
    }

    protected int doKeepExact(IKeyHandler<AEItemKey> sourceInventory, IKeyHandler<AEItemKey> targetInventory, int maxTransferAmount) {
        if (maxTransferAmount <= 0) return 0;
        return (int) targetInventory.stockFrom(sourceInventory, maxTransferAmount, keepLimit);
    }

    public long missing(IKeyHandler<AEItemKey> target, AEItemKey key) {
        int want = getFilteredItemAmount(key);
        return want > 0 ? want - countStored(target, key) : 0;
    }

    public long countStored(IKeyHandler<AEItemKey> target, AEItemKey key) {
        if (!(filterHandler.getFilter() instanceof SimpleItemFilter simple && simple.isIgnoreNbt())) return target.count(key);
        // getAvailableStacks() 的快照可能整刻复用，连续补货必须能看到本刻刚写入的物品。
        countedItem = key.getItem();
        countedAmount = 0;
        target.forEachKey(countVariants);
        return countedAmount;
    }

    public int getFilteredItemAmount(AEItemKey key) {
        if (!filterHandler.isFilterPresent()) return globalTransferLimit;
        ItemFilter filter = filterHandler.getFilter();
        var stack = key.getReadOnlyStack();
        if (filter.supportsAmounts()) return filter.testItemCount(stack);
        return filter.test(stack) ? globalTransferLimit : 0;
    }

    public int getBuffer() {
        return itemsTransferBuffered;
    }

    public void buffer(int amount) {
        itemsTransferBuffered += amount;
    }

    public void clearBuffer() {
        itemsTransferBuffered = 0;
    }

    //////////////////////////////////////
    // *********** GUI ***********//
    //////////////////////////////////////
    @Override
    protected void buildAdditionalUI(UIElement section) {
        var amountLabel = TextLine.of(LayoutStyle.AUTO, () -> transferMode == TransferMode.KEEP_EXACT ? KEEP_AMOUNT : SUPPLY_AMOUNT)
                .bindClientColor(UITheme::panelText);
        amountLabel.tooltips(AMOUNT_TOOLTIP);
        var amount = NumberField.ofInt(LayoutStyle.AUTO, () -> globalTransferLimit, this::setGlobalTransferLimit,
                () -> 1, () -> transferMode.maxStackSize);
        amount.disabled(() -> transferMode != TransferMode.TRANSFER_ANY && isAmountFromFilter(), AMOUNT_FROM_FILTER);
        var amountRow = UIElement.column(LayoutStyle.AUTO).layout(l -> l.gapAll(UISizes.GAP)).addChildren(amountLabel, amount)
                .disabled(() -> transferMode == TransferMode.TRANSFER_ANY, AMOUNT_UNUSED);
        section.addChildren(
                CoverUIs.enumRow(TRANSFER_MODE_TITLE, List.of(TransferMode.values()), this::getTransferMode, this::setTransferMode,
                        TRANSFER_MODE_TOOLTIPS),
                amountRow);
    }

    private void setTransferMode(TransferMode transferMode) {
        this.transferMode = transferMode;
        if (!this.isRemote()) {
            configureFilter();
        }
    }

    public void setGlobalTransferLimit(int globalTransferLimit) {
        this.globalTransferLimit = globalTransferLimit;
        coverHolder.onChanged();
    }

    @Override
    protected void configureFilter() {
        if (filterHandler.getFilter() instanceof SimpleItemFilter filter) {
            filter.setMaxStackSize(filter.isBlackList() ? 1 : transferMode.maxStackSize);
        }
    }

    private boolean isAmountFromFilter() {
        return this.filterHandler.isFilterPresent() && this.filterHandler.getFilter().supportsAmounts();
    }
}
