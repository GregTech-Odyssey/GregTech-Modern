package com.gregtechceu.gtceu.client.renderer.machine;

import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.IStorageAppearance;
import com.gregtechceu.gtceu.core.mixins.GuiGraphicsAccessor;
import com.gregtechceu.gtceu.uiwidgets.icon.WidgetIcons;
import com.gregtechceu.gtceu.utils.FormattingUtil;

import com.lowdragmc.lowdraglib.client.utils.RenderUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import it.unimi.dsi.fastutil.HashCommon;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Retextures casing quads with the selected storage appearance. */
public class StorageMachineRenderer extends TieredHullMachineRenderer {

    private static final int LABEL_CACHE_BITS = 10;
    private static final int LABEL_CACHE_SIZE = 1 << LABEL_CACHE_BITS;
    private static final AmountLabelCache ITEM_LABELS = new AmountLabelCache();
    private static final AmountLabelCache FLUID_LABELS = new AmountLabelCache();
    private static final Reference2ObjectOpenHashMap<BakedModel, List<BakedQuad>> ITEM_FACES = new Reference2ObjectOpenHashMap<>();
    private static BakedModel cachedMissingModel;

    @OnlyIn(Dist.CLIENT)
    protected static boolean distantItem(BlockEntity entity) {
        var minecraft = Minecraft.getInstance();
        return entity.getLevel() == minecraft.level && !entity.getBlockPos().closerToCenterThan(
                minecraft.gameRenderer.getMainCamera().getPosition(), 12);
    }

    @OnlyIn(Dist.CLIENT)
    protected static boolean renderFlatItem(PoseStack pose, MultiBufferSource buffer, ItemStack stack,
                                            Direction front, float x, float y, float z, float size) {
        if (stack.isEmpty() || stack.getItem() instanceof BlockItem || stack.hasFoil()) return false;
        var minecraft = Minecraft.getInstance();
        var renderer = minecraft.getItemRenderer();
        var model = renderer.getItemModelShaper().getItemModel(stack);
        if (model.getClass() != SimpleBakedModel.class || model.isGui3d() || model.getOverrides() != ItemOverrides.EMPTY) return false;
        // 模型切换后由渲染线程清理，避免在图集准备阶段并发修改缓存。
        var missing = minecraft.getModelManager().getMissingModel();
        if (missing != cachedMissingModel) {
            ITEM_FACES.clear();
            cachedMissingModel = missing;
        }
        var faces = ITEM_FACES.computeIfAbsent(model, StorageMachineRenderer::generatedFaces);
        if (faces.isEmpty()) return false;
        pose.pushPose();
        pose.translate(x, y, z);
        RenderUtils.rotateToFace(pose, front, front.getAxis() == Direction.Axis.Y ?
                (front == Direction.UP ? Direction.SOUTH : Direction.NORTH) : null);
        pose.scale(size, -size, size);
        pose.translate(-.5, -.5, -8.5 / 16);
        for (var type : model.getRenderTypes(stack, true)) {
            renderer.renderQuadList(pose, buffer.getBuffer(type), faces, stack, 0xf000f0, OverlayTexture.NO_OVERLAY);
        }
        pose.popPose();
        return true;
    }

    @OnlyIn(Dist.CLIENT)
    private static List<BakedQuad> generatedFaces(BakedModel model) {
        // ItemModelGenerator extrudes each sprite between 7.5/16 and 8.5/16.
        var random = RandomSource.create(42);
        for (var side : Direction.values()) {
            if (!model.getQuads(null, side, random).isEmpty()) return Collections.emptyList();
        }
        ArrayList<BakedQuad> faces = null;
        int backs = 0;
        for (var quad : model.getQuads(null, null, random)) {
            var direction = quad.getDirection();
            if (direction.getAxis() != Direction.Axis.Z) continue;
            var vertices = quad.getVertices();
            float depth = direction == Direction.SOUTH ? 8.5f / 16 : 7.5f / 16;
            for (int i = 2; i < vertices.length; i += vertices.length / 4) {
                if (Float.intBitsToFloat(vertices[i]) != depth) return Collections.emptyList();
            }
            if (direction == Direction.SOUTH) {
                if (faces == null) faces = new ArrayList<>(2);
                faces.add(quad);
            } else backs++;
        }
        return faces != null && faces.size() == backs ? faces : Collections.emptyList();
    }

    @OnlyIn(Dist.CLIENT)
    private ConcurrentHashMap<Block, ConcurrentHashMap<BakedQuad, BakedQuad>> appearanceQuads;

    public StorageMachineRenderer(int tier, ResourceLocation modelLocation) {
        super(tier, modelLocation);
    }

    @OnlyIn(Dist.CLIENT)
    protected static String storageLabel(long amount, boolean tank, boolean empty, boolean creative) {
        if (creative) return "∞";
        if (empty) return "*";
        var labels = tank ? FLUID_LABELS : ITEM_LABELS;
        return labels.get(amount, tank);
    }

    private static final class AmountLabelCache {

        private final long[] amounts = new long[LABEL_CACHE_SIZE];
        private final String[] labels = new String[LABEL_CACHE_SIZE];

        private String get(long amount, boolean tank) {
            // Keep consecutive amounts adjacent and spread full containers aligned to 1024.
            long block = amount >>> LABEL_CACHE_BITS;
            int index = (int) (amount + block + HashCommon.mix(block >>> LABEL_CACHE_BITS)) & (LABEL_CACHE_SIZE - 1);
            var label = labels[index];
            if (label != null && amounts[index] == amount) return label;
            label = FormattingUtil.formatNumberReadable(amount, tank);
            amounts[index] = amount;
            labels[index] = label;
            return label;
        }
    }

    @OnlyIn(Dist.CLIENT)
    protected static void renderStorageOverlay(PoseStack pose, MultiBufferSource buffer, Direction front,
                                               @Nullable String label, boolean creative, boolean locked, boolean voiding) {
        var minecraft = Minecraft.getInstance();
        pose.pushPose();
        pose.translate(-front.getStepX() / 16f, -front.getStepY() / 16f, -front.getStepZ() / 16f);
        RenderUtils.moveToFace(pose, 0, 0, 0, front);
        RenderUtils.rotateToFace(pose, front, front.getAxis() == Direction.Axis.Y ?
                (front == Direction.UP ? Direction.SOUTH : Direction.NORTH) : null);
        // Keep the overlay just in front of the recessed glass.
        pose.translate(0, 0, 1f / 1024);
        pose.scale(1f / 64, 1f / 64, 1f / 64);
        pose.translate(-32, -32, 0);
        if (label != null) {
            // Preserve the original 64 x 28 text box and its scale pivot.
            if (creative) {
                pose.pushPose();
                pose.translate(32, 38, 0);
                pose.scale(3, 3, 1);
                pose.translate(-32, -38, 0);
            }
            var font = minecraft.font;
            font.drawInBatch(label, (64 - font.width(label)) / 2, 24 + (28 - font.lineHeight) / 2, 0xffffff, false,
                    pose.last().pose(), buffer, Font.DisplayMode.POLYGON_OFFSET, 0, 0xf000f0);
            if (creative) pose.popPose();
        }
        if (locked || voiding) {
            // Icons must write depth before the translucent fluid batch is drawn.
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            var graphics = GuiGraphicsAccessor.create(minecraft, pose,
                    MultiBufferSource.immediate(Tesselator.getInstance().getBuilder()));
            if (locked) WidgetIcons.ACCESS_PRIVATE.draw(graphics, 0, 0, 40, 40, 16, 16);
            if (voiding) WidgetIcons.VOID_OVERFLOW.draw(graphics, 0, 0, 40, 24, 16, 16);
            RenderSystem.disableBlend();
        }
        pose.popPose();
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public boolean shouldRender(BlockEntity blockEntity, Vec3 cameraPos) {
        if (blockEntity instanceof MetaMachineBlockEntity machineBlockEntity) {
            var front = machineBlockEntity.getMetaMachine().getFrontFacing();
            var pos = blockEntity.getBlockPos();
            // The camera must be outside the front face, including for vertical facings.
            double frontDistance = (cameraPos.x - pos.getX() - 0.5) * front.getStepX() +
                    (cameraPos.y - pos.getY() - 0.5) * front.getStepY() +
                    (cameraPos.z - pos.getZ() - 0.5) * front.getStepZ();
            if (frontDistance <= 0.5) return false;
        }
        return super.shouldRender(blockEntity, cameraPos);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void renderBaseModel(List<BakedQuad> quads, MachineDefinition definition, @Nullable MetaMachine machine,
                                ModelState modelState, @Nullable Direction side, RandomSource random) {
        var base = getRotatedModel(modelState).getQuads(definition.defaultBlockState(), side, random);
        Block block = machine instanceof IStorageAppearance storage ? storage.getStorageAppearance().getBlock() : Blocks.AIR;
        if (block == Blocks.AIR) {
            quads.addAll(base);
            return;
        }
        if (appearanceQuads == null) appearanceQuads = new ConcurrentHashMap<>();
        var cache = appearanceQuads.computeIfAbsent(block, k -> new ConcurrentHashMap<>());
        for (var quad : base) {
            var texture = quad.getSprite().contents().name();
            if (!texture.equals(override.get("side")) && !texture.equals(override.get("top")) && !texture.equals(override.get("bottom"))) {
                quads.add(quad);
                continue;
            }
            var replacement = cache.get(quad);
            if (replacement == null) {
                replacement = retexture(quad, block, random);
                cache.put(quad, replacement);
            }
            quads.add(replacement);
        }
    }

    @OnlyIn(Dist.CLIENT)
    private static BakedQuad retexture(BakedQuad quad, Block block, RandomSource random) {
        var minecraft = Minecraft.getInstance();
        var state = block.defaultBlockState();
        var model = minecraft.getBlockRenderer().getBlockModel(state);
        var faces = model.getQuads(state, quad.getDirection(), random);
        if (faces.isEmpty()) faces = model.getQuads(state, null, random);
        BakedQuad source = null;
        for (var face : faces) {
            if (face.getDirection() == quad.getDirection()) {
                source = face;
                break;
            }
        }
        var sprite = source == null ? model.getParticleIcon() : source.getSprite();
        int color = source != null && source.isTinted() ? minecraft.getBlockColors().getColor(state, null, null, source.getTintIndex()) : -1;
        int abgr = 0xff000000 | (color & 255) << 16 | color & 0xff00 | (color >> 16 & 255);
        var vertices = quad.getVertices().clone();
        int stride = vertices.length / 4;
        var original = quad.getSprite();
        for (int i = 0; i < 4; i++) {
            int offset = i * stride;
            vertices[offset + 3] = abgr;
            vertices[offset + 4] = Float.floatToRawIntBits(sprite.getU(original.getUOffset(Float.intBitsToFloat(vertices[offset + 4]))));
            vertices[offset + 5] = Float.floatToRawIntBits(sprite.getV(original.getVOffset(Float.intBitsToFloat(vertices[offset + 5]))));
        }
        return new BakedQuad(vertices, -1, quad.getDirection(), sprite, quad.isShade(), quad.hasAmbientOcclusion());
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void onPrepareTextureAtlas(ResourceLocation atlasName, Consumer<ResourceLocation> register) {
        super.onPrepareTextureAtlas(atlasName, register);
        if (atlasName.equals(TextureAtlas.LOCATION_BLOCKS)) {
            if (appearanceQuads != null) appearanceQuads.clear();
        }
    }
}
