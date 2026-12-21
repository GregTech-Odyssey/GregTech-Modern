package com.gregtechceu.gtceu.common.item;

import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.blockentity.PipeBlockEntity;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.IWorkable;
import com.gregtechceu.gtceu.api.capability.item.IElectricItem;
import com.gregtechceu.gtceu.api.data.worldgen.bedrock.BedrockVeinEntry;
import com.gregtechceu.gtceu.api.data.worldgen.bedrock.BedrockVeinKind;
import com.gregtechceu.gtceu.api.gui.misc.ProspectorMode;
import com.gregtechceu.gtceu.api.item.component.IAddInformation;
import com.gregtechceu.gtceu.api.item.component.IInteractionItem;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.IDataInfoProvider;
import com.gregtechceu.gtceu.api.machine.feature.IMufflableMachine;
import com.gregtechceu.gtceu.api.tooltip.ElectricText;
import com.gregtechceu.gtceu.api.tooltip.Tips;
import com.gregtechceu.gtceu.api.transfer.key.Keys;
import com.gregtechceu.gtceu.common.blockentity.FluidPipeBlockEntity;
import com.gregtechceu.gtceu.common.data.GTSoundEntries;
import com.gregtechceu.gtceu.common.network.GTNetwork;
import com.gregtechceu.gtceu.common.network.packets.prospecting.SPacketProspectBedrockFluid;
import com.gregtechceu.gtceu.integration.map.team.TeamProspectingService;
import com.gregtechceu.gtceu.utils.FormattingUtil;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.fluids.FluidStack;

import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javax.annotation.Nonnull;

public class PortableScannerBehavior implements IInteractionItem, IAddInformation {

    private final int debugLevel;

    private static final String MODE_CAPTION_KEY = "behavior.portable_scanner.mode.caption";
    private static final String POSITION_KEY = "behavior.portable_scanner.position";
    private static final String BLOCK_HARDNESS_KEY = "behavior.portable_scanner.block_hardness";
    private static final String STATE_KEY = "behavior.portable_scanner.state";
    private static final String MACHINE_FRONT_FACING_KEY = "behavior.portable_scanner.machine_front_facing";
    private static final String MACHINE_UPWARDS_FACING_KEY = "behavior.portable_scanner.machine_upwards_facing";
    private static final String TANK_KEY = "behavior.portable_scanner.tank";
    private static final String ENERGY_CONTAINER_IN_KEY = "behavior.portable_scanner.energy_container_in";
    private static final String ENERGY_CONTAINER_OUT_KEY = "behavior.portable_scanner.energy_container_out";
    private static final String ENERGY_CONTAINER_STORAGE_KEY = "behavior.portable_scanner.energy_container_storage";
    private static final String MACHINE_PROGRESS_KEY = "behavior.portable_scanner.machine_progress";
    private static final String BEDROCK_FLUID_AMOUNT_KEY = "behavior.portable_scanner.bedrock_fluid.amount";
    private static final String BEDROCK_FLUID_AMOUNT_UNKNOWN_KEY = "behavior.portable_scanner.bedrock_fluid.amount_unknown";

    private static final Component DIVIDER = Component.translatable("behavior.portable_scanner.divider");
    private static final Component TANKS_EMPTY = Component.translatable("behavior.portable_scanner.tanks_empty");
    private static final Component MUFFLED = Component.translatable("behavior.portable_scanner.muffled").withStyle(ChatFormatting.GREEN);
    private static final Component MACHINE_DISABLED = Component.translatable("behavior.portable_scanner.machine_disabled").withStyle(ChatFormatting.RED);
    private static final Component BEDROCK_FLUID_NOTHING = Component.translatable("behavior.portable_scanner.bedrock_fluid.nothing");
    private static final Component NOT_ENOUGH_ENERGY = Component.translatable("behavior.prospector.not_enough_energy");
    private static final Component MODE_SWITCH_TOOLTIP = Component.translatable("metaitem.behavior.mode_switch.tooltip");

    @Getter
    public enum DisplayMode {

        SHOW_ALL("behavior.portable_scanner.mode.show_all_info"),
        SHOW_BLOCK_INFO("behavior.portable_scanner.mode.show_block_info"),
        SHOW_MACHINE_INFO("behavior.portable_scanner.mode.show_machine_info"),
        SHOW_ELECTRICAL_INFO("behavior.portable_scanner.mode.show_electrical_info"),
        SHOW_RECIPE_INFO("behavior.portable_scanner.mode.show_recipe_info"),
        SHOW_ENVIRONMENTAL_INFO("behavior.portable_scanner.mode.show_environmental_info");

        private final String langKey;
        public final Component name;

        DisplayMode(String langKey) {
            this.langKey = langKey;
            this.name = Component.translatable(langKey);
        }
    }

    public PortableScannerBehavior(int debugLevel) {
        this.debugLevel = debugLevel;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var stack = context.getItemInHand();
        if (!level.isClientSide() && !level.isEmptyBlock(pos) && player != null) {
            List<Component> list = new ArrayList<>();
            ProspectorMode.FluidInfo[] discoveredFluid = new ProspectorMode.FluidInfo[1];
            int energyCost = collectScannerInfo(player, level, pos, getMode(stack), list, info -> discoveredFluid[0] = info);
            if (player.isCreative()) {
                energyCost = 0;
            }
            if (energyCost > 0 && !drainEnergy(stack, energyCost, true)) {
                player.sendSystemMessage(NOT_ENOUGH_ENERGY);
                return InteractionResult.CONSUME;
            }
            drainEnergy(stack, energyCost, false);
            if (discoveredFluid[0] != null) {
                dispatchBedrockFluid(player, level, pos, discoveredFluid[0]);
            }
            for (var line : list) {
                player.sendSystemMessage(line);
            }
            GTSoundEntries.PORTABLE_SCANNER.play(level, null, player.position(), 1.0F, 1.0F);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Item item, Level level, Player player, InteractionHand usedHand) {
        ItemStack heldItem = player.getItemInHand(usedHand);
        if (player.isCrouching()) {
            if (!level.isClientSide) {
                setNextMode(heldItem);
                var mode = getMode(heldItem);
                player.sendSystemMessage(Component.translatable(MODE_CAPTION_KEY, mode.name));
            }
            return InteractionResultHolder.success(heldItem);
        }
        return IInteractionItem.super.use(item, level, player, usedHand);
    }

    protected boolean drainEnergy(@NotNull ItemStack stack, int amount, boolean simulate) {
        IElectricItem electricItem = GTCapabilityHelper.getElectricItem(stack);
        if (electricItem == null) return false;
        return electricItem.discharge(amount, Integer.MAX_VALUE, true, false, simulate) >= amount;
    }

    protected void setNextMode(ItemStack stack) {
        var tag = stack.getOrCreateTag();
        tag.putInt("Mode", (tag.getInt("Mode") + 1) % DisplayMode.values().length);
    }

    @Nonnull
    protected DisplayMode getMode(ItemStack stack) {
        if (stack == ItemStack.EMPTY) {
            return DisplayMode.SHOW_ALL;
        }
        var tag = stack.getTag();
        if (tag == null) {
            return DisplayMode.SHOW_ALL;
        }
        return DisplayMode.values()[tag.getInt("Mode") % DisplayMode.values().length];
    }

    public int addScannerInfo(Player player, Level level, BlockPos pos, DisplayMode mode, List<Component> list) {
        return collectScannerInfo(player, level, pos, mode, list, info -> dispatchBedrockFluid(player, level, pos, info));
    }

    private static void dispatchBedrockFluid(Player player, Level level, BlockPos pos, ProspectorMode.FluidInfo fluidInfo) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        GTNetwork.NETWORK.sendToPlayer(new SPacketProspectBedrockFluid(level.dimension(), pos, fluidInfo), serverPlayer);
        TeamProspectingService.onBedrockFluidDiscovered(serverPlayer, level.dimension(),
                pos.getX() >> 4, pos.getZ() >> 4, fluidInfo);
    }

    private int collectScannerInfo(Player player, Level level, BlockPos pos, DisplayMode mode, List<Component> list,
                                   Consumer<ProspectorMode.FluidInfo> onBedrockFluid) {
        BlockEntity tileEntity = level.getBlockEntity(pos);
        int energyCost = 0;
        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();
        // General information
        if (mode == DisplayMode.SHOW_ALL || mode == DisplayMode.SHOW_BLOCK_INFO) {
            // Coordinates of the block
            list.add(Tips.heading(Component.translatable(POSITION_KEY, Component.literal(FormattingUtil.formatNumbers(pos.getX())).withStyle(ChatFormatting.AQUA), Component.literal(FormattingUtil.formatNumbers(pos.getY())).withStyle(ChatFormatting.AQUA), Component.literal(FormattingUtil.formatNumbers(pos.getZ())).withStyle(ChatFormatting.AQUA), Component.literal(level.dimension().location().toString()).withStyle(ChatFormatting.AQUA))));
            // Hardness and blast resistance
            list.add(Tips.stat(Component.translatable(BLOCK_HARDNESS_KEY, Component.literal(FormattingUtil.formatNumbers(block.defaultDestroyTime())).withStyle(ChatFormatting.YELLOW), Component.literal(FormattingUtil.formatNumbers(block.getExplosionResistance())).withStyle(ChatFormatting.YELLOW))));
            // Possible block states
            if (debugLevel > 2) {
                state.getProperties().forEach(property -> list.add(Tips.stat(Component.translatable(STATE_KEY, Component.literal(property.getName()), Component.literal(state.getValue(property).toString()).withStyle(ChatFormatting.AQUA)))));
            }
        }
        switch (tileEntity) {
            case MetaMachineBlockEntity machineBlockEntity -> {
                MetaMachine machine = machineBlockEntity.getMetaMachine();
                list.add(Tips.heading(Component.translatable(state.getBlock().getDescriptionId()).withStyle(ChatFormatting.BLUE)));
                // General machine information
                if (mode == DisplayMode.SHOW_ALL || mode == DisplayMode.SHOW_MACHINE_INFO) {
                    if (machine.getOwner() != null) {
                        machine.getOwner().displayInfo(list);
                    }
                    if (machine.getDefinition().isAllowExtendedFacing()) {
                        list.add(Tips.plain(DIVIDER));
                        list.add(Tips.stat(Component.translatable(MACHINE_FRONT_FACING_KEY, machine.getFrontFacing().getSerializedName())));
                        list.add(Tips.stat(Component.translatable(MACHINE_UPWARDS_FACING_KEY, machineBlockEntity.getBlockState().getValue(MetaMachineBlock.UPWARDS_FACING_PROPERTY).getSerializedName())));
                    }
                    // Fluid tanks
                    var fluidHandler = machine.getFluidHandlerCap(null, true);
                    if (fluidHandler != null) {
                        list.add(Tips.plain(DIVIDER));
                        boolean allTanksEmpty = true;
                        for (int i = 0; i < fluidHandler.size(); i++) {
                            var fluidKey = fluidHandler.keyAt(i);
                            long fluidAmount = fluidHandler.amountAt(i);
                            if (fluidKey == null || fluidAmount <= 0) {
                                continue;
                            }
                            energyCost += 500;
                            allTanksEmpty = false;
                            list.add(Tips.stat(Component.translatable(TANK_KEY, i, Component.literal(FormattingUtil.formatNumbers(fluidAmount)).withStyle(ChatFormatting.GREEN), Component.literal(FormattingUtil.formatNumbers(fluidHandler.slotLimit(i))).withStyle(ChatFormatting.YELLOW), Component.translatable(Keys.displayFluid(fluidKey).getTranslationKey()).withStyle(ChatFormatting.GOLD))));
                        }
                        if (allTanksEmpty) {
                            list.add(Tips.feature(TANKS_EMPTY));
                        }
                    }
                    // Sound muffling
                    if (machine instanceof IMufflableMachine mufflableMachine) {
                        energyCost += 500;
                        if (mufflableMachine.isMuffled()) {
                            list.add(Tips.plain(DIVIDER));
                            list.add(Tips.supported(MUFFLED));
                        }
                    }
                }
                // Energy related information
                if (mode == DisplayMode.SHOW_ALL || mode == DisplayMode.SHOW_ELECTRICAL_INFO) {
                    // Energy container
                    var energyContainer = GTCapabilityHelper.getEnergyContainer(tileEntity, null);
                    if (energyContainer != null) {
                        if (energyContainer.getInputVoltage() > 0) {
                            list.add(Tips.plain(DIVIDER));
                            list.add(Tips.stat(Component.translatable(ENERGY_CONTAINER_IN_KEY, ElectricText.voltage(energyContainer.getInputVoltage()), ElectricText.amps(energyContainer.getInputAmperage()))));
                        }
                        if (energyContainer.getOutputVoltage() > 0) {
                            list.add(Tips.plain(DIVIDER));
                            list.add(Tips.stat(Component.translatable(ENERGY_CONTAINER_OUT_KEY, ElectricText.voltage(energyContainer.getOutputVoltage()), ElectricText.amps(energyContainer.getOutputAmperage()))));
                        }
                        list.add(Tips.stat(Component.translatable(ENERGY_CONTAINER_STORAGE_KEY, ElectricText.chargeExact(energyContainer.getEnergyStored(), energyContainer.getEnergyCapacity()))));
                    }
                }
                // Recipe related information
                if (mode == DisplayMode.SHOW_ALL || mode == DisplayMode.SHOW_RECIPE_INFO) {
                    // Workable progress info
                    if (machine instanceof IWorkable workableMachine) {
                        energyCost += 400;
                        if (!workableMachine.isWorkingEnabled()) {
                            list.add(Tips.plain(DIVIDER));
                            list.add(Tips.attention(MACHINE_DISABLED));
                        }
                        if (workableMachine.getMaxProgress() > 0) {
                            list.add(Tips.plain(DIVIDER));
                            list.add(Tips.stat(Component.translatable(MACHINE_PROGRESS_KEY, Component.literal(FormattingUtil.formatNumbers(workableMachine.getProgress())).withStyle(ChatFormatting.GREEN), Component.literal(FormattingUtil.formatNumbers(workableMachine.getMaxProgress())).withStyle(ChatFormatting.YELLOW))));
                        }
                    }
                }
                // machine-specific info
                IDataInfoProvider provider = null;
                if (tileEntity instanceof IDataInfoProvider) provider = (IDataInfoProvider) tileEntity;
                else if (machine instanceof IDataInfoProvider) provider = (IDataInfoProvider) machine;
                if (provider != null) {
                    list.add(Tips.plain(DIVIDER));
                    list.addAll(provider.getDataInfo(mode));
                }
            }
            case PipeBlockEntity<?, ?> pipe -> {
                // Pipes need special name handling
                list.add(Tips.heading(pipe.getPipeBlock().getName().withStyle(ChatFormatting.BLUE)));
                // Pipe-specific info
                if (tileEntity instanceof IDataInfoProvider dataInfoProvider) {
                    list.add(Tips.plain(DIVIDER));
                    list.addAll(dataInfoProvider.getDataInfo(mode));
                }
                if (tileEntity instanceof FluidPipeBlockEntity) {
                    // Getting fluid info always costs 500
                    energyCost += 500;
                }
            }
            case IDataInfoProvider dataInfoProvider -> {
                list.add(Tips.plain(DIVIDER));
                list.addAll(dataInfoProvider.getDataInfo(mode));
            }
            case null, default -> list.add(Tips.heading(Component.translatable(state.getBlock().getDescriptionId()).withStyle(ChatFormatting.BLUE)));
        }
        // Environmental information
        if (mode == DisplayMode.SHOW_ALL || mode == DisplayMode.SHOW_ENVIRONMENTAL_INFO) {
            // Bedrock fluids
            if (level instanceof ServerLevel serverLevel) {
                list.add(Tips.plain(DIVIDER));
                var entry = BedrockVeinKind.FLUID.data(serverLevel).entry(pos.getX() >> 4, pos.getZ() >> 4);
                var definition = entry.definition();
                if (definition != null) {
                    FluidStack stack = new FluidStack(definition.fluid(), entry.operationsRemaining());
                    double fluidPercent = stack.getAmount() * 100.0 / BedrockVeinEntry.MAX_OPERATIONS;
                    var fluidInfo = ProspectorMode.FluidInfo.fromVeinWorldEntry(entry);
                    if (fluidInfo != null) {
                        onBedrockFluid.accept(fluidInfo);
                    }
                    if (player.isCreative()) {
                        list.add(Tips.stat(Component.translatable(BEDROCK_FLUID_AMOUNT_KEY, Component.translatable(stack.getTranslationKey()).withStyle(ChatFormatting.GOLD), Component.literal(String.valueOf(entry.yield())).withStyle(ChatFormatting.GOLD), Component.literal(String.valueOf(fluidPercent)).withStyle(ChatFormatting.YELLOW))));
                    } else {
                        list.add(Tips.stat(Component.translatable(BEDROCK_FLUID_AMOUNT_UNKNOWN_KEY, Component.literal(String.valueOf(fluidPercent)).withStyle(ChatFormatting.YELLOW))));
                    }
                } else {
                    list.add(Tips.stat(BEDROCK_FLUID_NOTHING));
                }
            }
        }
        // Add optional debug info
        if (tileEntity instanceof IDataInfoProvider dataInfoProvider) {
            List<Component> debugInfo = dataInfoProvider.getDebugInfo(player, debugLevel, mode);
            if (debugInfo != null) {
                list.addAll(debugInfo);
            }
        }
        return energyCost;
    }

    @Override
    public void appendTooltips(ItemStack stack, @Nullable Level level, List<Component> tooltipComponents, TooltipFlag isAdvanced) {
        tooltipComponents.add(Tips.rightClick(MODE_SWITCH_TOOLTIP));
        tooltipComponents.add(Tips.stat(Component.translatable(MODE_CAPTION_KEY, getMode(stack).name.copy().withStyle(ChatFormatting.AQUA))));
    }
}
