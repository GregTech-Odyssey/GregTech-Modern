package com.gregtechceu.gtceu.common.cover;

import com.gregtechceu.gtceu.api.capability.ICoverable;
import com.gregtechceu.gtceu.api.cover.CoverDefinition;
import com.gregtechceu.gtceu.api.cover.filter.FluidFilter;
import com.gregtechceu.gtceu.api.cover.filter.SimpleFluidFilter;
import com.gregtechceu.gtceu.api.transfer.key.IKeyHandler;
import com.gregtechceu.gtceu.api.transfer.key.KeyTransfer;
import com.gregtechceu.gtceu.common.cover.data.BucketMode;
import com.gregtechceu.gtceu.common.cover.data.TransferMode;
import com.gregtechceu.gtceu.uipro.LayoutStyle;
import com.gregtechceu.gtceu.uipro.UIElement;
import com.gregtechceu.gtceu.uipro.elements.Form;
import com.gregtechceu.gtceu.uipro.elements.NumberField;
import com.gregtechceu.gtceu.uiwidgets.cover.CoverUIs;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import appeng.api.stacks.AEFluidKey;
import com.gto.datasynclib.annotations.SaveToDisk;
import com.gto.datasynclib.annotations.SyncToClient;
import it.unimi.dsi.fastutil.objects.Reference2LongMaps;
import lombok.Getter;

import java.util.List;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class FluidRegulatorCover extends PumpCover implements KeyTransfer.Remainder<AEFluidKey> {

    private static final String PENDING_FLUID = "gtceu:pending_fluid";
    @SaveToDisk
    private FluidStack pendingFluid = FluidStack.EMPTY;

    private static final int MAX_STACK_SIZE = 2048000000; // Capacity of quantum tank IX
    @Getter
    @SaveToDisk
    @SyncToClient
    private TransferMode transferMode = TransferMode.TRANSFER_ANY;
    @Getter
    @SaveToDisk
    @SyncToClient
    private BucketMode transferBucketMode = BucketMode.MILLI_BUCKET;
    @Getter
    @SaveToDisk
    @SyncToClient
    protected int globalTransferLimit;
    protected int fluidTransferBuffered = 0;

    public FluidRegulatorCover(CoverDefinition definition, ICoverable coverHolder, Direction attachedSide, int tier, int maxTransferRate) {
        super(definition, coverHolder, attachedSide, tier, maxTransferRate);
    }

    public FluidRegulatorCover(CoverDefinition definition, ICoverable coverHolder, Direction attachedSide, int tier) {
        this(definition, coverHolder, attachedSide, tier, PUMP_SCALING.applyAsInt(tier));
    }

    @Override
    public void onAttached(ItemStack itemStack, ServerPlayer player) {
        super.onAttached(itemStack, player);
        var tag = attachItem.getTagElement(PENDING_FLUID);
        if (tag != null) {
            pendingFluid = FluidStack.loadFluidStackFromNBT(tag);
            attachItem.removeTagKey(PENDING_FLUID);
        }
    }

    @Override
    public ItemStack getPickItem() {
        if (pendingFluid.isEmpty()) return super.getPickItem();
        var stack = super.getPickItem().copy();
        stack.addTagElement(PENDING_FLUID, pendingFluid.writeToNBT(new CompoundTag()));
        return stack;
    }

    @Override
    public void recover(AEFluidKey key, long amount) {
        pendingFluid = key.toStack((int) amount);
        coverHolder.onChanged();
    }

    @Override
    public boolean failed() {
        return !pendingFluid.isEmpty();
    }

    //////////////////////////////////////
    // ***** Transfer Logic ******//
    //////////////////////////////////////
    @Override
    protected int doTransferFluidsInternal(IKeyHandler<AEFluidKey> source, IKeyHandler<AEFluidKey> destination, int platformTransferLimit) {
        // 目标在扣料后拒收且来源不能回填时，先送完已扣的余量，再开始下一批。
        if (!pendingFluid.isEmpty()) {
            int amount = pendingFluid.getAmount();
            if (!filterHandler.test(pendingFluid)) return 0;
            if (platformTransferLimit < amount - fluidTransferBuffered) {
                fluidTransferBuffered += platformTransferLimit;
                return platformTransferLimit;
            }
            int moved = (int) destination.insertBundle(AEFluidKey.of(pendingFluid), amount, false);
            if (moved == 0) return 0;
            pendingFluid.shrink(moved);
            coverHolder.onChanged();
            int charged = Math.max(0, moved - fluidTransferBuffered);
            fluidTransferBuffered = 0;
            return charged;
        }
        return switch (transferMode) {
            case TRANSFER_ANY -> transferAny(source, destination, platformTransferLimit);
            case TRANSFER_EXACT -> transferExact(source, destination, platformTransferLimit);
            case KEEP_EXACT -> keepExact(source, destination, platformTransferLimit);
        };
    }

    private int transferExact(IKeyHandler<AEFluidKey> source, IKeyHandler<AEFluidKey> destination, int platformTransferLimit) {
        int fluidLeftToTransfer = platformTransferLimit;
        for (var entry : Reference2LongMaps.fastIterable(enumerateDistinctFluids(source))) {
            if (fluidLeftToTransfer <= 0) break;
            AEFluidKey key = entry.getKey();
            int supplyAmount = getFilteredFluidAmount(key.getReadOnlyStack());
            if (supplyAmount <= 0) continue;
            // If the remaining transferrable amount in this operation is not enough to transfer the full stack size,
            // the remaining amount for this operation will be buffered and added to the next operation's maximum.
            if (fluidLeftToTransfer < supplyAmount - fluidTransferBuffered) {
                this.fluidTransferBuffered += fluidLeftToTransfer;
                fluidLeftToTransfer = 0;
                break;
            }
            if (source.extract(key, supplyAmount, true) != supplyAmount) continue;
            long moved = destination.transferFrom(source, -1, key, supplyAmount, true, KeyTransfer.storageIdentity(source), this);
            if (moved > 0) {
                fluidLeftToTransfer -= Math.max(0, (int) moved - fluidTransferBuffered);
                fluidTransferBuffered = 0;
            }
            if (failed()) break;
        }
        return platformTransferLimit - fluidLeftToTransfer;
    }

    private int keepExact(IKeyHandler<AEFluidKey> source, IKeyHandler<AEFluidKey> destination, int platformTransferLimit) {
        int fluidLeftToTransfer = platformTransferLimit;
        for (var entry : Reference2LongMaps.fastIterable(enumerateDistinctFluids(source))) {
            if (fluidLeftToTransfer <= 0) break;
            AEFluidKey key = entry.getKey();
            int amountToKeep = getFilteredFluidAmount(key.getReadOnlyStack());
            if (amountToKeep <= 0) continue;
            long amountInDest = destination.count(key);
            if (amountInDest >= amountToKeep) continue;
            long toMove = Math.min(fluidLeftToTransfer, amountToKeep - amountInDest);
            if (toMove <= 0) continue;
            fluidLeftToTransfer -= (int) KeyTransfer.transferKey(source, destination, key, toMove);
        }
        return platformTransferLimit - fluidLeftToTransfer;
    }

    private void setTransferBucketMode(BucketMode transferBucketMode) {
        this.transferBucketMode = transferBucketMode;
    }

    private void setTransferMode(TransferMode transferMode) {
        this.transferMode = transferMode;
        if (!this.isRemote()) {
            configureFilter();
        }
    }

    @Override
    protected void configureFilter() {
        if (filterHandler.getFilter() instanceof SimpleFluidFilter filter) {
            filter.setMaxStackSize(transferMode == TransferMode.TRANSFER_ANY ? 1 : MAX_STACK_SIZE);
        }
    }

    public int getFilteredFluidAmount(FluidStack fluidStack) {
        if (!filterHandler.isFilterPresent()) return globalTransferLimit;
        FluidFilter filter = filterHandler.getFilter();
        if (filter.supportsAmounts()) return filter.testFluidAmount(fluidStack);
        return filter.test(fluidStack) ? globalTransferLimit : 0;
    }

    ///////////////////////////
    // ***** GUI ******//
    ///////////////////////////
    private static final String KEEP_AMOUNT_KEY = "cover.fluid_regulator.ui.keep_amount";
    private static final String SUPPLY_AMOUNT_KEY = "cover.fluid_regulator.ui.supply_amount";
    private static final Component AMOUNT_FROM_FILTER = Component.translatable("cover.fluid_regulator.ui.amount_from_filter");
    private static final Component AMOUNT_UNUSED = Component.translatable("cover.fluid_regulator.ui.amount_unused");
    private static final Component REGULATION_SECTION = Component.translatable("cover.fluid_regulator.ui.regulation");
    private static final Component TRANSFER_MODE_TITLE = Component.translatable("cover.fluid_regulator.ui.transfer_mode");
    private static final Component[] TRANSFER_MODE_TOOLTIPS = {
            Component.translatable("cover.fluid_regulator.transfer_mode.description.0"),
            Component.translatable("cover.fluid_regulator.transfer_mode.description.1"),
            Component.translatable("cover.fluid_regulator.transfer_mode.description.2")
    };

    @Override
    protected void buildAdditionalUI(UIElement page) {
        var field = NumberField.ofInt(LayoutStyle.AUTO, this::getCurrentBucketModeTransferSize, this::setCurrentBucketModeTransferSize,
                () -> 0, () -> MAX_STACK_SIZE / transferBucketMode.multiplier);
        var amount = fluidAmountRow(this::getTransferSizeLabel, List.of(BucketMode.values()), this::getTransferBucketMode,
                this::setTransferBucketMode, field)
                .disabled(this::isTransferSizeFromFilter, AMOUNT_FROM_FILTER);
        var amountRow = UIElement.column(LayoutStyle.AUTO).addChild(amount)
                .disabled(() -> transferMode == TransferMode.TRANSFER_ANY, AMOUNT_UNUSED);
        page.addChild(Form.section(REGULATION_SECTION).addChildren(
                CoverUIs.enumRow(TRANSFER_MODE_TITLE, List.of(TransferMode.values()), this::getTransferMode, this::setTransferMode,
                        TRANSFER_MODE_TOOLTIPS),
                amountRow));
    }

    private Component getTransferSizeLabel() {
        var unit = transferBucketMode.name;
        return transferMode == TransferMode.KEEP_EXACT ? Component.translatable(KEEP_AMOUNT_KEY, unit) :
                Component.translatable(SUPPLY_AMOUNT_KEY, unit);
    }

    private int getCurrentBucketModeTransferSize() {
        return this.globalTransferLimit / this.transferBucketMode.multiplier;
    }

    private void setCurrentBucketModeTransferSize(int transferSize) {
        this.globalTransferLimit = Math.min(Math.max(transferSize * this.transferBucketMode.multiplier, 0), MAX_STACK_SIZE);
    }

    private boolean isTransferSizeFromFilter() {
        return this.filterHandler.isFilterPresent() && this.filterHandler.getFilter().supportsAmounts();
    }
}
