package com.gregtechceu.gtceu.utils.cache;

import com.gregtechceu.gtceu.api.transfer.key.IKeyHandler;
import com.gregtechceu.gtceu.api.transfer.key.KeyTarget;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import appeng.api.stacks.AEKeyType;
import appeng.api.storage.StorageAccess;
import com.suried.gtoutils.level.LoadedChunks;
import org.jetbrains.annotations.Nullable;

public class BlockEntityDirectionCache extends DirectionCache<BlockEntity> {

    private final KeyTarget[] targets = new KeyTarget[6];

    public static BlockEntityDirectionCache create() {
        return new BlockEntityDirectionCache();
    }

    public final BlockEntity getAdjacentBlockEntity(Level level, BlockPos pos, Direction direction) {
        var cache = getCache(direction);
        if (cache == null) {
            return set(level, pos, direction);
        } else {
            if (cache == NULL) return null;
            var blockEntity = (BlockEntity) cache;
            if (blockEntity.isRemoved()) {
                return set(level, pos, direction);
            }
            return blockEntity;
        }
    }

    private BlockEntity set(Level level, BlockPos pos, Direction direction) {
        var neighbor = pos.relative(direction);
        if (LoadedChunks.chunk(level, neighbor) == null) {
            remove(direction);
            return null;
        }
        var blockEntity = level.getBlockEntity(neighbor);
        setCache(direction, blockEntity == null ? NULL : blockEntity);
        if (blockEntity == null) {
            var t = targets[direction.ordinal()];
            if (t != null) t.clear();
        }
        return blockEntity;
    }

    @Override
    public void remove(@Nullable Direction direction) {
        super.remove(direction);
        if (direction != null) {
            var t = targets[direction.ordinal()];
            if (t != null) t.clear();
        }
    }

    @Override
    public void clearCache() {
        super.clearCache();
        for (var t : targets) {
            if (t != null) t.clear();
        }
    }

    public final boolean hasAdjacentTarget(Level level, BlockPos pos, Direction facing, AEKeyType type, StorageAccess access) {
        var blockEntity = getAdjacentBlockEntity(level, pos, facing);
        return blockEntity != null && target(facing).has(blockEntity, facing.getOpposite(), type, access);
    }

    // 已加载的空位置也有缓存。邻块暂不可读时保留订阅，实际传输仍须拿到有效目标。
    public final boolean shouldSubscribeToAdjacent(Level level, BlockPos pos, Direction facing, AEKeyType type, StorageAccess access) {
        return hasAdjacentTarget(level, pos, facing, type, access) || !has(facing);
    }

    public final @Nullable IKeyHandler<?> getAdjacentKeyHandler(Level level, BlockPos pos, Direction facing, AEKeyType type, StorageAccess access) {
        var blockEntity = getAdjacentBlockEntity(level, pos, facing);
        return blockEntity == null ? null : target(facing).find(blockEntity, facing.getOpposite(), type, access);
    }

    public final @Nullable IKeyHandler<?> getAdjacentKeyHandler(BlockEntity neighbour, Direction facing, AEKeyType type, StorageAccess access) {
        return target(facing).find(neighbour, facing.getOpposite(), type, access);
    }

    private KeyTarget target(Direction facing) {
        int i = facing.ordinal();
        var t = targets[i];
        if (t == null) targets[i] = t = new KeyTarget();
        return t;
    }
}
