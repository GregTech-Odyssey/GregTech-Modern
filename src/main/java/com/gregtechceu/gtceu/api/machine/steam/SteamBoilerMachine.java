package com.gregtechceu.gtceu.api.machine.steam;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.IWailaDisplayProvider;
import com.gregtechceu.gtceu.api.capability.annotation.WailaDisplaySync;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.widget.TankWidget;
import com.gregtechceu.gtceu.api.machine.feature.IAutoOutput;
import com.gregtechceu.gtceu.api.machine.feature.IDataInfoProvider;
import com.gregtechceu.gtceu.api.machine.feature.IExplosionMachine;
import com.gregtechceu.gtceu.api.machine.feature.IFancyUIMachine;
import com.gregtechceu.gtceu.api.machine.feature.IInteractedMachine;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableInventory;
import com.gregtechceu.gtceu.api.machine.trait.SteamContainer;
import com.gregtechceu.gtceu.api.misc.TickTimeMonitor;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.recipe.handler.IRecipeHandlerHolder;
import com.gregtechceu.gtceu.api.recipe.handler.RecipeHandlerUnit;
import com.gregtechceu.gtceu.api.transfer.forge.ForgeFluidAdapter;
import com.gregtechceu.gtceu.common.data.GTTickTimeMonitors;
import com.gregtechceu.gtceu.common.item.PortableScannerBehavior;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.uipro.styletemplate.MachineEra;
import com.gregtechceu.gtceu.uipro.styletemplate.UISizes;
import com.gregtechceu.gtceu.uipro.window.MachineWindow;
import com.gregtechceu.gtceu.uiwidgets.recipe.RecipeMachinePage;
import com.gregtechceu.gtceu.utils.FormattingUtil;
import com.gregtechceu.gtceu.utils.GTUtil;

import com.lowdragmc.lowdraglib.gui.modular.ModularUI;
import com.lowdragmc.lowdraglib.gui.texture.ProgressTexture;
import com.lowdragmc.lowdraglib.gui.widget.ImageWidget;
import com.lowdragmc.lowdraglib.gui.widget.ProgressWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import com.lowdragmc.lowdraglib.syncdata.ISubscription;

import net.minecraft.ChatFormatting;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.FluidUtil;

import appeng.api.stacks.AEFluidKey;
import com.gto.datasynclib.annotations.SaveToDisk;
import com.gto.datasynclib.annotations.SyncToClient;
import com.suried.gtoutils.schedule.Schedulers;
import com.suried.gtoutils.schedule.Task;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public abstract class SteamBoilerMachine extends SteamWorkableMachine implements IFancyUIMachine, IExplosionMachine, IDataInfoProvider, IWailaDisplayProvider, IInteractedMachine, IAutoOutput {

    @SaveToDisk
    public final NotifiableInventory<AEFluidKey> waterTank;
    @Getter
    @SaveToDisk(defaultValue = "0")
    @SyncToClient
    private int currentTemperature;
    @Getter
    @SaveToDisk(defaultValue = "0")
    private int timeBeforeCoolingDown;
    @Getter
    @WailaDisplaySync
    private boolean hasNoWater;
    @Nullable
    private final TickTimeMonitor steamMonitor = holder.monitorTick(GTTickTimeMonitors.STEAM, this::updateCurrentTemperature);
    protected Task temperatureSubs;
    @Nullable
    protected Task autoOutputSubs;
    protected final TickTimeMonitor autoOutputMonitor = holder.monitorTick(GTTickTimeMonitors.AUTO_OUTPUT, this::autoOutput);
    @Nullable
    protected ISubscription steamTankSubs;
    public static final int BOILER_CONTENT_HEIGHT = 62;

    @WailaDisplaySync
    public int fillAmount;

    public SteamBoilerMachine(MetaMachineBlockEntity holder, boolean isHighPressure, Object... args) {
        super(holder, isHighPressure, args);
        this.waterTank = createWaterTank(args);
        this.waterTank.setFilter(key -> key instanceof AEFluidKey fluid && fluid.getFluid() == Fluids.WATER);
    }

    @Override
    protected SteamContainer createSteamTank(Object... args) {
        return new SteamContainer(this, getSteamCapacity(), getSteamPressureOutput(), IO.OUT);
    }

    /**
     * 锅炉产出蒸汽的压力。单方块小锅炉固定为超低压（100 kPa），多方块锅炉另行覆盖。
     */
    public long getSteamPressureOutput() {
        return SteamPressure.ULTRA_LOW_PRESSURE;
    }

    @Override
    public IO getSteamFluidIO() {
        // 锅炉只把蒸汽作为流体输出，不接受管道倒灌
        return IO.OUT;
    }

    protected NotifiableInventory<AEFluidKey> createWaterTank(@SuppressWarnings("unused") Object... args) {
        return NotifiableInventory.fluids(this, 1, 16 * FluidType.BUCKET_VOLUME, IO.IN);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (getLevel() instanceof ServerLevel serverLevel) {
            Schedulers.of(serverLevel).schedule(this::updateAutoOutputSubscription);
            updateSteamSubscription();
            steamTankSubs = steamTank.addChangedListener(this::updateAutoOutputSubscription);
        }
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (steamTankSubs != null) {
            steamTankSubs.unsubscribe();
            steamTankSubs = null;
        }
    }

    @Override
    public void setOutputFacing(Direction outputFacing) {
        // no op - boilers do not have output facings
    }

    //////////////////////////////////////
    // ******* Auto Output *******//
    //////////////////////////////////////
    @Override
    public void onNeighborChanged(Block block, BlockPos fromPos, boolean isMoving) {
        super.onNeighborChanged(block, fromPos, isMoving);
        updateAutoOutputSubscription();
    }

    protected Direction getSteamVentFacing() {
        return getFrontFacing();
    }

    protected void updateAutoOutputSubscription() {
        boolean hasTarget = false;
        var cache = holder.blockEntityDirectionCache;
        var level = getLevel();
        var pos = getPos();
        var directions = GTUtil.DIRECTIONS;
        for (int i = 0; i < directions.length; i++) {
            var side = directions[i];
            if (side == getSteamVentFacing() || side == Direction.DOWN) continue;
            var blockEntity = cache.getAdjacentBlockEntity(level, pos, side);
            if (blockEntity != null && GTCapabilityHelper.getSteamContainer(blockEntity, side.getOpposite()) != null) {
                hasTarget = true;
                break;
            }
        }
        if (hasTarget) {
            autoOutputSubs = subscribeServerTick(autoOutputSubs, autoOutputMonitor, 20);
        } else if (autoOutputSubs != null) {
            autoOutputSubs.cancel();
            autoOutputSubs = null;
        }
    }

    protected void autoOutput() {
        SteamTransfer.pushAllExcept(steamTank, this, getSteamVentFacing(), true);
        updateAutoOutputSubscription();
    }

    @Override
    public boolean isAutoOutputtingFluids(Direction side) {
        // steam is pushed to every side except the front and the bottom
        return side != getSteamVentFacing() && side != Direction.DOWN;
    }

    //////////////////////////////////////
    // ****** Recipe Logic ******//
    //////////////////////////////////////
    protected void updateSteamSubscription() {
        if (currentTemperature > 0) {
            temperatureSubs = subscribeServerTick(temperatureSubs, steamMonitor);
        } else if (temperatureSubs != null) {
            temperatureSubs.cancel();
            temperatureSubs = null;
        }
    }

    protected void updateCurrentTemperature() {
        if (recipeLogic.isWorking()) {
            if (getOffsetTimer() % 12 == 0) {
                if (currentTemperature < getMaxTemperature()) if (isHighPressure) {
                    currentTemperature++;
                } else if (getOffsetTimer() % 24 == 0) {
                    currentTemperature++;
                }
            }
        } else if (timeBeforeCoolingDown == 0) {
            if (currentTemperature > 0) {
                currentTemperature -= getCoolDownRate();
                timeBeforeCoolingDown = getCooldownInterval();
            }
        } else--timeBeforeCoolingDown;
        if (getOffsetTimer() % 10 == 0) {
            fillAmount = 0;
            if (currentTemperature >= 100) {
                fillAmount = (int) (getBaseSteamOutput() * ((float) currentTemperature / getMaxTemperature()) / 2);
                var water = waterTank.storage.keyAt(0);
                boolean hasDrainedWater = water != null && waterTank.storage.extract(0, water, 1, false) > 0;
                var filledSteam = 0L;
                if (hasDrainedWater) {
                    filledSteam = steamTank.addFluid(getSteamPressureOutput(), fillAmount, false);
                }
                if (this.hasNoWater && hasDrainedWater) {
                    doExplosion(2.0F);
                } else this.hasNoWater = !hasDrainedWater;
                if (filledSteam == 0 && hasDrainedWater && getLevel() instanceof ServerLevel serverLevel) {
                    final float x = getPos().getX() + 0.5F;
                    final float y = getPos().getY() + 0.5F;
                    final float z = getPos().getZ() + 0.5F;
                    serverLevel.sendParticles(ParticleTypes.CLOUD, x + getSteamVentFacing().getStepX() * 0.6, y + getSteamVentFacing().getStepY() * 0.6, z + getSteamVentFacing().getStepZ() * 0.6, 7 + GTValues.RNG.nextInt(3), getSteamVentFacing().getStepX() / 2.0, getSteamVentFacing().getStepY() / 2.0, getSteamVentFacing().getStepZ() / 2.0, 0.1);
                    if (ConfigHolder.INSTANCE.machines.machineSounds) {
                        getLevel().playSound(null, x, y, z, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 1.0F);
                    }
                    // bypass capability check for special case behavior
                    steamTank.removeFluid(steamTank.getPressure(), FluidType.BUCKET_VOLUME * 4L, false);
                }
            } else this.hasNoWater = false;
        }
        updateSteamSubscription();
    }

    protected int getCooldownInterval() {
        return isHighPressure ? 40 : 45;
    }

    protected int getCoolDownRate() {
        return 1;
    }

    public int getMaxTemperature() {
        return isHighPressure ? 1000 : 500;
    }

    private double getTemperaturePercent() {
        return currentTemperature / (getMaxTemperature() * 1.0);
    }

    protected abstract long getBaseSteamOutput();

    @Override
    public void onWorking() {
        super.onWorking();
        if (currentTemperature < getMaxTemperature()) {
            currentTemperature = Math.max(1, currentTemperature);
            updateSteamSubscription();
        }
    }

    @Override
    public void afterWorking() {
        super.afterWorking();
        this.timeBeforeCoolingDown = getCooldownInterval();
    }

    @Nullable
    public static GTRecipe recipeModifier(IRecipeHandlerHolder holder, RecipeHandlerUnit unit, GTRecipe recipe) {
        if (!(holder instanceof SteamBoilerMachine boilerMachine)) {
            return null;
        }
        if (boilerMachine.isHighPressure) recipe.durationMultiplier(0.5);
        return recipe;
    }

    //////////////////////////////////////
    // ******* Interaction *******//
    //////////////////////////////////////
    @Override
    protected InteractionResult onSoftMalletClick(Player playerIn, InteractionHand hand, Direction gridSide, BlockHitResult hitResult) {
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResult onUse(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand,
                                   BlockHitResult hit) {
        if (!isRemote()) {
            if (FluidUtil.interactWithFluidHandler(player, hand, new ForgeFluidAdapter(waterTank))) {
                return InteractionResult.SUCCESS;
            }
        }
        return IInteractedMachine.super.onUse(state, world, pos, player, hand, hit);
    }

    //////////////////////////////////////
    // ********** GUI ***********//
    //////////////////////////////////////
    @Override
    public ModularUI createUI(Player entityPlayer) {
        return MachineWindow.createUI(this, this, entityPlayer);
    }

    @Override
    public ResourceLocation getWindowSkin() {
        return MachineEra.steam(isHighPressure).getSkin();
    }

    @Override
    public Widget createUIWidget() {
        var group = new WidgetGroup(0, 0, UISizes.CONTENT_WIDTH, BOILER_CONTENT_HEIGHT);
        group.addWidget(new ProgressWidget(this::getTemperaturePercent, 89, 4, 10, 54).setProgressTexture(GuiTextures.PROGRESS_BAR_BOILER_EMPTY.get(isHighPressure), GuiTextures.PROGRESS_BAR_BOILER_HEAT).setFillDirection(ProgressTexture.FillDirection.DOWN_TO_UP).setDynamicHoverTips(pct -> Component.translatable("gtceu.multiblock.large_boiler.temperature", currentTemperature + 274, getMaxTemperature() + 274).getString()));
        group.addWidget(new TankWidget(new ForgeFluidAdapter(waterTank.storage), 76, 4, 10, 54, false, true).setShowAmount(false).setFillDirection(ProgressTexture.FillDirection.DOWN_TO_UP).setBackground(GuiTextures.PROGRESS_BAR_BOILER_EMPTY.get(isHighPressure)));
        group.addWidget(new ProgressWidget(this::getSteamFillPercent, 63, 4, 10, 54).setProgressTexture(GuiTextures.PROGRESS_BAR_BOILER_EMPTY.get(isHighPressure), GuiTextures.PROGRESS_BAR_BOILER_HEAT).setFillDirection(ProgressTexture.FillDirection.DOWN_TO_UP).setDynamicHoverTips(pct -> getSteamTooltip()));
        group.addWidget(new ImageWidget(36, 22, 18, 18, GuiTextures.CANISTER_OVERLAY_STEAM.get(isHighPressure)));
        addBoilerWidgets(group);
        return RecipeMachinePage.page(group);
    }

    protected void addBoilerWidgets(WidgetGroup group) {}

    private double getSteamFillPercent() {
        long capacity = steamTank.getCapacity();
        return capacity <= 0 ? 0 : (double) steamTank.getFluidStored() / capacity;
    }

    private String getSteamTooltip() {
        String amount = Component.translatable("gtceu.gui.steam.amount",
                FormattingUtil.formatNumbers(steamTank.getFluidStored()),
                FormattingUtil.formatNumbers(steamTank.getCapacity())).getString();
        long pressure = steamTank.getPressure();
        if (pressure <= 0) return amount;
        return amount + " · " + SteamPressure.of(pressure).getDisplayName().getString();
    }

    //////////////////////////////////////
    // ********* Client *********//
    //////////////////////////////////////
    @Override
    public void animateTick(RandomSource random) {
        if (isActive()) {
            final BlockPos pos = getPos();
            float x = pos.getX() + 0.5F;
            float z = pos.getZ() + 0.5F;
            final var facing = getFrontFacing();
            final float horizontalOffset = random.nextFloat() * 0.6F - 0.3F;
            final float y = pos.getY() + random.nextFloat() * 0.375F;
            if (facing.getAxis() == Direction.Axis.X) {
                if (facing.getAxisDirection() == Direction.AxisDirection.POSITIVE) x += 0.52F;
                else x -= 0.52F;
                z += horizontalOffset;
            } else if (facing.getAxis() == Direction.Axis.Z) {
                if (facing.getAxisDirection() == Direction.AxisDirection.POSITIVE) z += 0.52F;
                else z -= 0.52F;
                x += horizontalOffset;
            }
            randomDisplayTick(random, x, y, z);
        }
    }

    protected void randomDisplayTick(RandomSource random, float x, float y, float z) {
        getLevel().addParticle(isHighPressure ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE, x, y, z, 0, 0, 0);
        getLevel().addParticle(ParticleTypes.FLAME, x, y, z, 0, 0, 0);
    }

    @Override
    public List<Component> getDataInfo(PortableScannerBehavior.DisplayMode mode) {
        if (mode == PortableScannerBehavior.DisplayMode.SHOW_ALL || mode == PortableScannerBehavior.DisplayMode.SHOW_MACHINE_INFO) {
            return Collections.singletonList(Component.translatable("gtceu.machine.steam_boiler.heat_amount", FormattingUtil.formatNumbers((int) (getTemperaturePercent() * 100))));
        }
        return new ArrayList<>();
    }

    @Override
    public void appendWailaTooltip(CompoundTag data, ITooltip iTooltip, BlockAccessor blockAccessor, IPluginConfig iPluginConfig) {
        var producing = !hasNoWater && currentTemperature >= 100;
        if (getRecipeLogic().isWorking()) {
            iTooltip.add(Component.translatable("gtceu.machine.boiler.info.heating.up",
                    producing ? Component.translatable("gtceu.machine.boiler.info.producing.steam") : ""));
            var fillAmount = this.fillAmount / 10;
            if (fillAmount > 0) {
                iTooltip.add(Component.translatable("gtceu.multiblock.large_boiler.steam_output", fillAmount).withStyle(ChatFormatting.GREEN));
            }
        } else if (currentTemperature > 0) {
            iTooltip.add(Component.translatable("gtceu.machine.boiler.info.cooling.down",
                    producing ? Component.translatable("gtceu.machine.boiler.info.producing.steam") : ""));
        }
    }
}
