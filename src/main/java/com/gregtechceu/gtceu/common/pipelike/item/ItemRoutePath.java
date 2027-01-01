package com.gregtechceu.gtceu.common.pipelike.item;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.ItemPipeProperties;
import com.gregtechceu.gtceu.api.pipenet.IRoutePath;
import com.gregtechceu.gtceu.api.transfer.key.IKeyHandler;
import com.gregtechceu.gtceu.api.transfer.key.Keys;
import com.gregtechceu.gtceu.common.blockentity.ItemPipeBlockEntity;
import com.gregtechceu.gtceu.utils.FacingPos;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKeyTypes;
import appeng.api.storage.StorageAccess;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Predicate;

public final class ItemRoutePath implements IRoutePath<IKeyHandler<AEItemKey>> {

    @Getter
    private final ItemPipeBlockEntity targetPipe;
    @NotNull
    private final Direction targetFacing;
    @Getter
    private final int distance;
    @Getter
    private final ItemPipeProperties properties;
    @Getter
    private final boolean restrictive;
    @Nullable
    private final Predicate<ItemStack>[] filters;
    private final FacingPos facingPos;

    public ItemRoutePath(ItemPipeBlockEntity targetPipe, @NotNull Direction facing, int distance, ItemPipeProperties properties, List<Predicate<ItemStack>> filters) {
        this(targetPipe, facing, distance, properties, false, filters);
    }

    @SuppressWarnings("unchecked")
    public ItemRoutePath(ItemPipeBlockEntity targetPipe, @NotNull Direction facing, int distance, ItemPipeProperties properties, boolean restrictive, List<Predicate<ItemStack>> filters) {
        this.targetPipe = targetPipe;
        this.targetFacing = facing;
        this.distance = distance;
        this.properties = properties;
        this.restrictive = restrictive;
        this.filters = filters.isEmpty() ? null : filters.toArray(new Predicate[0]);
        this.facingPos = new FacingPos(targetPipe.getPipePos(), facing);
    }

    @Override
    @NotNull
    public BlockPos getTargetPipePos() {
        return targetPipe.getPipePos();
    }

    @Override
    @Nullable
    @SuppressWarnings("unchecked")
    public IKeyHandler<AEItemKey> getHandler(Level world) {
        // a paused pipe must not push anything into its neighbours
        if (!targetPipe.isWorkingEnabled()) return null;
        return (IKeyHandler<AEItemKey>) targetPipe.blockEntityDirectionCache.getAdjacentKeyHandler(world, getTargetPipePos(), targetFacing, AEKeyTypes.ITEMS, StorageAccess.INSERT);
    }

    public boolean hasFilters() {
        return filters != null;
    }

    public boolean matchesFilters(AEItemKey key) {
        var fs = filters;
        if (fs == null) return true;
        var stack = Keys.displayStack(key);
        for (var filter : fs) {
            if (!filter.test(stack)) return false;
        }
        return true;
    }

    public FacingPos toFacingPos() {
        return facingPos;
    }

    @NotNull
    public Direction getTargetFacing() {
        return this.targetFacing;
    }
}
