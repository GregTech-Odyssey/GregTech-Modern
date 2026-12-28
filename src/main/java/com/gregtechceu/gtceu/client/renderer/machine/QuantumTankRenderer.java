package com.gregtechceu.gtceu.client.renderer.machine;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.item.QuantumTankMachineItem;
import com.gregtechceu.gtceu.api.machine.trait.StorageCapacity;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.machine.storage.CreativeTankMachine;
import com.gregtechceu.gtceu.common.machine.storage.QuantumTankMachine;

import com.lowdragmc.lowdraglib.client.utils.RenderBufferUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidStack;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import static com.gregtechceu.gtceu.common.machine.storage.QuantumTankMachine.TANK_CAPACITY;
import static com.gregtechceu.gtceu.utils.GTMatrixUtils.rotateMatrix;
import static com.gregtechceu.gtceu.utils.GTMatrixUtils.upwardFacingAngle;

public class QuantumTankRenderer extends StorageMachineRenderer {

    private static final float MIN = 0.16f;
    private static final float MAX = 0.84f;

    private static Item CREATIVE_FLUID_ITEM = null;

    public QuantumTankRenderer(int tier) {
        super(tier, GTCEu.id("block/machine/quantum_tank"));
    }

    public QuantumTankRenderer(int tier, ResourceLocation modelLocation) {
        super(tier, modelLocation);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public boolean hasTESR(BlockEntity blockEntity) {
        return true;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void renderItem(ItemStack stack, ItemDisplayContext transformType, boolean leftHand, PoseStack poseStack,
                           MultiBufferSource buffer, int combinedLight, int combinedOverlay, BakedModel model) {
        if (CREATIVE_FLUID_ITEM == null) CREATIVE_FLUID_ITEM = GTMachines.CREATIVE_FLUID.asItem();
        model = getItemBakedModel();
        var storedTag = stack.getTagElement("stored");
        if (model != null && storedTag != null) {
            poseStack.pushPose();
            model.getTransforms().getTransform(transformType).apply(leftHand, poseStack);
            poseStack.translate(-0.5D, -0.5D, -0.5D);

            FluidStack stored = FluidStack.loadFluidStackFromNBT(storedTag);
            long storedAmount = stack.getTag().getLong("storedAmount");
            if (storedAmount == 0 && !stored.isEmpty()) storedAmount = stored.getAmount();
            long maxAmount = 0;
            if (stack.getItem() instanceof QuantumTankMachineItem tankItem) {
                var tag = stack.getTag();
                maxAmount = StorageCapacity.limit(tag, TANK_CAPACITY.getLong(tankItem.getDefinition()));
            }
            // Don't need to handle locked fluids here since they don't get saved to the item
            renderTank(poseStack, buffer, Direction.NORTH, stored, storedAmount, maxAmount, FluidStack.EMPTY,
                    stack.is(CREATIVE_FLUID_ITEM), false);

            poseStack.popPose();
        }
        super.renderItem(stack, transformType, leftHand, poseStack, buffer, combinedLight, combinedOverlay, model);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void render(BlockEntity blockEntity, float partialTicks, PoseStack poseStack, MultiBufferSource buffer,
                       int combinedLight, int combinedOverlay) {
        if (blockEntity instanceof MetaMachineBlockEntity machineBlockEntity &&
                machineBlockEntity.getMetaMachine() instanceof QuantumTankMachine machine) {
            poseStack.pushPose();
            var frontFacing = machine.getFrontFacing();
            var upwardFacing = machine.getUpwardsFacing();
            poseStack.translate(.5, .5, .5);
            rotateMatrix(poseStack.last().pose(),
                    upwardFacingAngle(upwardFacing) + (upwardFacing.getAxis() == Direction.Axis.X ? Mth.PI : 0),
                    frontFacing.getStepX(), frontFacing.getStepY(), frontFacing.getStepZ());
            poseStack.translate(-.5, -.5, -.5);
            renderTank(poseStack, buffer, frontFacing, machine.getStored(), machine.getStoredAmount(),
                    machine.getMaxAmount(), machine.getLockedFluid(), machine instanceof CreativeTankMachine, machine.isVoiding());
            poseStack.popPose();
        }
        super.render(blockEntity, partialTicks, poseStack, buffer, combinedLight, combinedOverlay);
    }

    @OnlyIn(Dist.CLIENT)
    public void renderTank(PoseStack poseStack, MultiBufferSource buffer, Direction frontFacing, FluidStack stored,
                           long storedAmount, long maxAmount, FluidStack locked, boolean isCreative, boolean isVoiding) {
        FluidStack fluid = !stored.isEmpty() ? stored : locked;
        if (fluid.isEmpty() && !isVoiding) return;

        var facingYAxis = frontFacing.getAxis() == Direction.Axis.Y;
        if (!fluid.isEmpty()) {
            var ext = IClientFluidTypeExtensions.of(fluid.getFluid());
            var texture = ext.getStillTexture(fluid);
            var fluidTexture = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(texture);

            VertexConsumer builder = buffer.getBuffer(Sheets.translucentCullBlockSheet());
            var gas = fluid.getFluid().getFluidType().isLighterThanAir();
            var percentFull = isCreative || maxAmount <= storedAmount ? 1f : (float) storedAmount / maxAmount;
            var maxTop = gas ? MAX : MIN + percentFull * (MAX - MIN);
            var minBot = gas ? MIN + (1 - percentFull) * (MAX - MIN) : MIN;
            float minY, maxY, minZ, maxZ;
            if (facingYAxis) {
                minY = MIN;
                maxY = MAX;
                if (frontFacing == Direction.UP) {
                    minZ = minBot;
                    maxZ = maxTop;
                } else {
                    // -z is top
                    minZ = 1 - maxTop;
                    maxZ = 1 - minBot;
                }
            } else {
                minY = minBot;
                maxY = maxTop;
                minZ = MIN;
                maxZ = MAX;
            }
            RenderBufferUtils.renderCubeFace(poseStack, builder, MIN, minY, minZ, MAX, maxY, maxZ,
                    ext.getTintColor(fluid) | 0xff000000, 0xf000f0, fluidTexture);
        }

        renderStorageOverlay(poseStack, buffer, frontFacing, fluid.isEmpty() ? null :
                storageLabel(storedAmount, true, stored.isEmpty(), isCreative), isCreative, !locked.isEmpty(), isVoiding);
    }

    @OnlyIn(Dist.CLIENT)
    public float reBakeCustomQuadsOffset() {
        return 0f;
    }
}
