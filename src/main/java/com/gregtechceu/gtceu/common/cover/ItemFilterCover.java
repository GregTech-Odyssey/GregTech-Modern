package com.gregtechceu.gtceu.common.cover;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.blockentity.PipeBlockEntity;
import com.gregtechceu.gtceu.api.capability.ICoverable;
import com.gregtechceu.gtceu.api.cover.CoverBehavior;
import com.gregtechceu.gtceu.api.cover.CoverDefinition;
import com.gregtechceu.gtceu.api.cover.IUICover;
import com.gregtechceu.gtceu.api.cover.filter.ItemFilter;
import com.gregtechceu.gtceu.api.cover.filter.SimpleItemFilter;
import com.gregtechceu.gtceu.api.cover.filter.SmartItemFilter;
import com.gregtechceu.gtceu.api.machine.MachineCoverContainer;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.transfer.key.IKeyHandler;
import com.gregtechceu.gtceu.api.transfer.key.KeyHandlerView;
import com.gregtechceu.gtceu.common.cover.data.FilterMode;
import com.gregtechceu.gtceu.common.cover.data.ManualIOMode;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.uipro.UIElement;
import com.gregtechceu.gtceu.uipro.elements.Form;
import com.gregtechceu.gtceu.uiwidgets.cover.CoverUIs;

import com.lowdragmc.lowdraglib.gui.widget.Widget;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKeyTypes;
import com.gto.datasynclib.annotations.SaveToDisk;
import com.gto.datasynclib.annotations.SyncToClient;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class ItemFilterCover extends CoverBehavior implements IUICover {

    protected ItemFilter itemFilter;
    private ItemStack loadedFilterStack;
    @Getter
    @SaveToDisk
    @SyncToClient
    protected FilterMode filterMode = FilterMode.FILTER_INSERT;
    private FilteredItemHandlerWrapper itemFilterWrapper;
    @Getter
    @SaveToDisk
    protected ManualIOMode allowFlow = ManualIOMode.DISABLED;

    public ItemFilterCover(CoverDefinition definition, ICoverable coverHolder, Direction attachedSide) {
        super(definition, coverHolder, attachedSide);
    }

    public ItemFilter getItemFilter() {
        if (itemFilter == null || loadedFilterStack != attachItem) {
            var loader = ItemFilter.FILTERS.get(attachItem.getItem());
            if (loader == null) {
                GTCEu.LOGGER.warn("Unregistered item filter stack {} on cover at {} {}; replacing it with the default item filter", attachItem, coverHolder.getPos(), attachedSide);
                attachItem = GTItems.ITEM_FILTER.asStack();
                if (!coverHolder.isRemote()) coverHolder.onChanged();
                itemFilter = SimpleItemFilter.loadFilter(attachItem);
            } else {
                itemFilter = loader.apply(attachItem);
            }
            loadedFilterStack = attachItem;
            if (itemFilter instanceof SmartItemFilter smart && coverHolder instanceof MachineCoverContainer mcc) {
                var machine = MetaMachine.getMachine(mcc.holder());
                if (machine != null) smart.setModeFromMachine(machine.getDefinition().getName());
            }
            itemFilter.setOnUpdated(filter -> coverHolder.onChanged());
        }
        return itemFilter;
    }

    public void setFilterMode(FilterMode filterMode) {
        this.filterMode = filterMode;
        coverHolder.onChanged();
        if (coverHolder.holder() instanceof PipeBlockEntity<?, ?> pipe) {
            var net = pipe.getPipeNet();
            if (net != null) net.onPipeConnectionsUpdate();
        }
    }

    public void setAllowFlow(ManualIOMode allowFlow) {
        this.allowFlow = allowFlow;
        coverHolder.onChanged();
    }

    public boolean test(IO io, ItemStack stack) {
        if (!filterMode.filters(io) && allowFlow != ManualIOMode.FILTERED) {
            return allowFlow == ManualIOMode.UNFILTERED;
        }
        return getItemFilter().test(stack);
    }

    @Override
    public boolean canAttach() {
        return super.canAttach() && coverHolder.acceptsFilter(attachedSide, AEKeyTypes.ITEMS);
    }

    @Override
    @Nullable
    public IKeyHandler<AEItemKey> getItemHandlerCap(IKeyHandler<AEItemKey> defaultValue) {
        if (defaultValue == null) {
            return null;
        }
        if (itemFilterWrapper == null || itemFilterWrapper.getDelegate() != defaultValue) {
            this.itemFilterWrapper = new FilteredItemHandlerWrapper(defaultValue);
        }
        return itemFilterWrapper;
    }

    @Override
    public void onAttached(ItemStack itemStack, ServerPlayer player) {
        super.onAttached(itemStack, player);
        filterMode = FilterMode.defaultFor(coverHolder);
    }

    private static final Component FILTER_MODE_TITLE = Component.translatable("cover.filter.mode.title");
    private static final Component MANUAL_IO_TITLE = Component.translatable("cover.ui.manual_io");
    private static final Component[] MANUAL_IO_TOOLTIPS = {
            Component.translatable("cover.universal.manual_import_export.mode.description.0"),
            Component.translatable("cover.universal.manual_import_export.mode.description.1"),
            Component.translatable("cover.universal.manual_import_export.mode.description.2")
    };

    @Override
    public Widget createUIWidget() {
        var modes = UIElement.section().addChildren(
                CoverUIs.enumRow(FILTER_MODE_TITLE, List.of(FilterMode.VALUES), this::getFilterMode, this::setFilterMode),
                CoverUIs.enumRow(MANUAL_IO_TITLE, List.of(ManualIOMode.VALUES), this::getAllowFlow, this::setAllowFlow,
                        MANUAL_IO_TOOLTIPS));
        return Form.page().addChildren(modes, UIElement.section().addChild(getItemFilter().createConfigUI()));
    }

    private class FilteredItemHandlerWrapper extends KeyHandlerView<AEItemKey> {

        public FilteredItemHandlerWrapper(IKeyHandler<AEItemKey> delegate) {
            super(delegate);
        }

        @Override
        protected boolean canInsert(AEItemKey key) {
            return test(IO.IN, key.getReadOnlyStack());
        }

        @Override
        protected boolean canExtract(AEItemKey key) {
            return test(IO.OUT, key.getReadOnlyStack());
        }
    }
}
