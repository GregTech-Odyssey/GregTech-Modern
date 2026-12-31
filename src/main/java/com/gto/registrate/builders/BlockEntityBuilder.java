package com.gto.registrate.builders;

import com.gregtechceu.gtceu.GTCEu;

import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

import com.gto.registrate.AbstractRegistrate;
import com.gto.registrate.ClientEvent;
import com.gto.registrate.util.entry.BlockEntityEntry;
import com.gto.registrate.util.entry.RegistryEntry;
import com.gto.registrate.util.nullness.NonNullFunction;
import com.gto.registrate.util.nullness.NonNullSupplier;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;

import java.util.Arrays;
import java.util.Set;
import java.util.function.Function;

/**
 * A builder for block entities, allows for customization of the valid blocks.
 * 
 * @param <T>
 *            The type of block entity being built
 * @param <P>
 *            Parent object type
 */
public class BlockEntityBuilder<T extends BlockEntity, P> extends AbstractBuilder<BlockEntityType<?>, BlockEntityType<T>, P, BlockEntityBuilder<T, P>> {

    public interface BlockEntityFactory<T extends BlockEntity> {

        public T create(BlockEntityType<T> type, BlockPos pos, BlockState state);
    }

    /**
     * Create a new {@link BlockEntityBuilder} and configure data. Used in lieu of adding side-effects to constructor,
     * so that alternate initialization strategies can be done in subclasses.
     * <p>
     * The block entity will be assigned the following data:
     * 
     * @param <T>
     *                The type of the builder
     * @param <P>
     *                Parent object type
     * @param owner
     *                The owning {@link AbstractRegistrate} object
     * @param parent
     *                The parent object
     * @param name
     *                Name of the entry being built
     * @param factory
     *                Factory to create the block entity
     * @return A new {@link BlockEntityBuilder} with reasonable default data generators.
     */
    public static <T extends BlockEntity, P> BlockEntityBuilder<T, P> create(AbstractRegistrate<?> owner, P parent, String name, BlockEntityFactory<T> factory) {
        return new BlockEntityBuilder<>(owner, parent, name, factory);
    }

    private final BlockEntityFactory<T> factory;
    private final Set<NonNullSupplier<? extends Block>> validBlocks = new ReferenceOpenHashSet<>();

    protected BlockEntityBuilder(AbstractRegistrate<?> owner, P parent, String name, BlockEntityFactory<T> factory) {
        super(owner, parent, name, ForgeRegistries.Keys.BLOCK_ENTITY_TYPES);
        this.factory = factory;
    }

    /**
     * Add a valid block for this block entity.
     * 
     * @param block
     *              A supplier for the block to add at registration time
     * @return this {@link BlockEntityBuilder}
     */
    public BlockEntityBuilder<T, P> validBlock(NonNullSupplier<? extends Block> block) {
        validBlocks.add(block);
        return this;
    }

    /**
     * Add valid blocks for this block entity.
     * 
     * @param blocks
     *               An array of suppliers for the block to add at registration time
     * @return this {@link BlockEntityBuilder}
     */
    @SafeVarargs
    public final BlockEntityBuilder<T, P> validBlocks(NonNullSupplier<? extends Block>... blocks) {
        Arrays.stream(blocks).forEach(this::validBlock);
        return this;
    }

    /**
     * Register an {@link BlockEntityRenderer} for this block entity.
     * <p>
     * 
     * @apiNote This requires the {@link Class} of the block entity object, which can only be gotten by inspecting an
     *          instance of it. Thus, the entity will be constructed to register the renderer.
     * 
     * @param renderer
     *                 A (server safe) supplier to an {@link Function} that will provide this block entity's renderer
     *                 given the renderer dispatcher
     * @return this {@link BlockEntityBuilder}
     */
    public BlockEntityBuilder<T, P> renderer(NonNullSupplier<NonNullFunction<BlockEntityRendererProvider.Context, BlockEntityRenderer<? super T>>> renderer) {
        if (GTCEu.isClientSide()) {
            ClientEvent.registerBlockEntityRenderer(asSupplier(), renderer);
        }
        return this;
    }

    @Override
    protected BlockEntityType<T> createEntry() {
        BlockEntityFactory<T> factory = this.factory;
        final var supplier = asSupplier();
        Block[] blocks = new Block[validBlocks.size()];
        int i = 0;
        for (NonNullSupplier<? extends Block> blockSupplier : validBlocks) {
            Block block = blockSupplier.get();
            if (block == null) {
                String blockId = blockSupplier instanceof RegistryEntry<?> entry && entry.getKey() != null ? entry.getId().toString() : String.valueOf(blockSupplier);
                throw new IllegalStateException("Unbound or null validBlock (" + blockId + ") while creating BlockEntityType " + getOwner().getModid() + ":" + getName());
            }
            blocks[i++] = block;
        }
        return BlockEntityType.Builder.of((pos, state) -> factory.create((BlockEntityType<T>) supplier.get(), pos, state), blocks)
                .build(null);
    }

    @Override
    protected RegistryEntry<BlockEntityType<T>> createEntryWrapper(ResourceKey<BlockEntityType<T>> key) {
        return new BlockEntityEntry<>(key);
    }

    @Override
    public BlockEntityEntry<T> register() {
        return (BlockEntityEntry<T>) super.register();
    }
}
