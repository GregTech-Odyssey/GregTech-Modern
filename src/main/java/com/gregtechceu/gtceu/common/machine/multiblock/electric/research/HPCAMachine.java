package com.gregtechceu.gtceu.common.machine.multiblock.electric.research;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.capability.ComputationContext;
import com.gregtechceu.gtceu.api.capability.IHPCAComponentHatch;
import com.gregtechceu.gtceu.api.capability.IHPCAComputationProvider;
import com.gregtechceu.gtceu.api.capability.IHPCACoolantProvider;
import com.gregtechceu.gtceu.api.capability.IOpticalComputationProvider;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.util.TimedProgressSupplier;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockDisplayText;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableElectricMultiblockMachine;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.misc.TickTimeMonitor;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import com.gregtechceu.gtceu.api.tooltip.ElectricText;
import com.gregtechceu.gtceu.api.transfer.key.IKeyHandler;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTTickTimeMonitors;
import com.gregtechceu.gtceu.uipro.UIElement;
import com.gregtechceu.gtceu.uipro.data.SyncValue;
import com.gregtechceu.gtceu.utils.FormattingUtil;
import com.gregtechceu.gtceu.utils.GTUtil;

import com.lowdragmc.lowdraglib.gui.texture.ProgressTexture;
import com.lowdragmc.lowdraglib.gui.texture.ResourceTexture;

import net.minecraft.ChatFormatting;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.fluids.FluidStack;

import appeng.api.stacks.AEFluidKey;
import com.gto.datasynclib.annotations.AdditionalHolder;
import com.gto.datasynclib.annotations.SaveToDisk;
import com.gto.datasynclib.annotations.SyncToClient;
import com.gto.datasynclib.blockentity.SaveToItem;
import com.suried.gtoutils.schedule.SchedulerRegistry;
import com.suried.gtoutils.schedule.Task;
import dev.vfyjxf.taffy.style.AlignContent;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import java.util.*;

import javax.annotation.ParametersAreNonnullByDefault;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class HPCAMachine extends WorkableElectricMultiblockMachine implements IOpticalComputationProvider {

    private static final double IDLE_TEMPERATURE = 200;
    private static final double DAMAGE_TEMPERATURE = 1000;
    private static final double SAFE_TEMPERATURE = (IDLE_TEMPERATURE + DAMAGE_TEMPERATURE) / 2;
    private static final int TEMPERATURE_DISPLAY_UPDATE_INTERVAL = 20;
    private final Fluid[] coolantQuery = new Fluid[1];
    private final long[] coolantAmount = new long[1];

    @AdditionalHolder
    @Getter
    private final HPCAGridHandler hpcaHandler;
    @SaveToDisk
    private double temperature = IDLE_TEMPERATURE; // start at idle temperature
    private double displayedTemperature = IDLE_TEMPERATURE;
    @SaveToDisk
    private boolean overheated;
    @SaveToDisk(defaultValue = "0")
    @SaveToItem(saveOnClone = false)
    private long unpaidEU;
    private final TimedProgressSupplier progressSupplier;
    @Nullable
    private final TickTimeMonitor researchMonitor = holder.monitorTick(GTTickTimeMonitors.COMPUTATION, this::tick);
    protected Task tickSubs;

    public HPCAMachine(MetaMachineBlockEntity holder, Object... args) {
        super(holder, args);
        this.progressSupplier = new TimedProgressSupplier(200, 47, false);
        this.hpcaHandler = new HPCAGridHandler();
    }

    @Override
    public boolean supportLockRecipe() {
        return false;
    }

    @Override
    public boolean hasBatchConfig() {
        return false;
    }

    @Override
    protected void onStructureFormedAfter() {
        super.onStructureFormedAfter();
        updateTickSubscription();
    }

    @Override
    public void onStructureFormed() {
        super.onStructureFormed();
        refreshHPCAComponents();
    }

    public void refreshHPCAComponents() {
        this.hpcaHandler.onStructureForm(getParts(IHPCAComponentHatch.class));
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (getLevel() instanceof ServerLevel serverLevel) {
            SchedulerRegistry.of(serverLevel).schedule(this::updateTickSubscription);
        }
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (tickSubs != null) {
            tickSubs.cancel();
            tickSubs = null;
        }
    }

    protected void updateTickSubscription() {
        if (isFormed) {
            tickSubs = subscribeServerTick(tickSubs, researchMonitor);
        } else if (tickSubs != null) {
            tickSubs.cancel();
            tickSubs = null;
        }
    }

    @Override
    public void onStructureInvalid() {
        super.onStructureInvalid();
        updateTickSubscription();
        this.hpcaHandler.reset();
    }

    @Override
    public long requestCWU(long cwu, boolean simulate) {
        return ComputationContext.request(this, cwu, simulate);
    }

    @Override
    public long requestCWU(long cwu, boolean simulate, ComputationContext context) {
        if (cwu <= 0) return 0;
        if (overheated || unpaidEU > 0 || !isWorkingEnabled() || !getRecipeLogic().isWorking()) {
            context.markUnavailable();
            return 0;
        }
        long granted = hpcaHandler.allocateCWUt(getOffsetTimer(), cwu, simulate, context);
        if (!simulate && granted > 0 && granted == hpcaHandler.allocatedCWUt) onChanged();
        return granted;
    }

    @Override
    public boolean canBridge() {
        return !isFormed() || hpcaHandler.numBridges > 0;
    }

    public void tick() {
        if (isWorkingEnabled()) {
            long previousEUt = hpcaHandler.cachedEUt;
            hpcaHandler.tick(getOffsetTimer());
            // 本刻先于扣电失败发出的算力也要结算。重试只追缴已交付的费用，不累加空载费。
            long previousDebt = unpaidEU;
            long previousBuffer = energyBuffer;
            if (hpcaHandler.cachedCWUt > 0) unpaidEU += hpcaHandler.cachedEUt;
            if (unpaidEU > 0) hpcaHandler.cachedEUt = unpaidEU;
            if (useEnergy(hpcaHandler.cachedEUt, false)) {
                unpaidEU = 0;
                getRecipeLogic().setStatus(RecipeLogic.WORKING);
            } else if (!getRecipeLogic().isWaiting() || previousEUt != hpcaHandler.cachedEUt) {
                // 等待期间结转的负载会改变欠费，只刷新提示，不重复触发部件的 onWaiting。
                long requiredEUt = hpcaHandler.cachedEUt;
                setIdleReason(() -> Component.translatable("gtceu.issue.eu_short", ElectricText.power(requiredEUt)));
                getRecipeLogic().setWaiting(null);
            }
            if (hpcaHandler.cachedCWUt > 0 || previousDebt != unpaidEU || previousBuffer != energyBuffer) onChanged();
            // forcibly use active coolers at full rate if temperature is half-way to damaging temperature
            double temperatureChange = hpcaHandler.calculateTemperatureChange(this, overheated || temperature >= SAFE_TEMPERATURE);
            temperatureChange /= (overheated && temperatureChange < 0) ? 8.0 : 2.0;
            if (temperature + temperatureChange <= IDLE_TEMPERATURE) {
                temperature = IDLE_TEMPERATURE;
            } else {
                temperature += temperatureChange;
            }
            updateOverheatState();
        } else {
            temperature = Math.max(IDLE_TEMPERATURE, temperature - 0.25);
            updateOverheatState();
        }
        updateDisplayedTemperature();
    }

    private void updateDisplayedTemperature() {
        if (getOffsetTimer() % TEMPERATURE_DISPLAY_UPDATE_INTERVAL == 0) {
            displayedTemperature = temperature;
        }
    }

    private void updateOverheatState() {
        if (overheated) {
            if (temperature <= SAFE_TEMPERATURE) {
                overheated = false;
            }
        } else if (temperature >= DAMAGE_TEMPERATURE) {
            overheated = true;
            hpcaHandler.damageHPCAComponent();
        }
    }

    private int inputCoolant(int maximumAmount) {
        Fluid coolant = hpcaHandler.getCoolant();
        coolantQuery[0] = coolant;
        coolantAmount[0] = 0;
        getFluidAmount(true, coolantQuery, coolantAmount);
        int amount = (int) Math.min(maximumAmount, coolantAmount[0]);
        return amount > 0 && inputFluid(coolant, amount) ? amount : 0;
    }

    @Override
    public UIElement createUIWidget() {
        displayedTemperature = temperature;
        // 状态显示窗下方单独一行居中放 3×3 组件格（原来按绝对坐标叠在显示屏上）
        var page = (UIElement) super.createUIWidget();
        page.addChild(UIElement.row(HpcaGrid.SIZE).layout(l -> l.justifyContent(AlignContent.CENTER)).addChild(new HpcaGrid()));
        if (getLevel().isClientSide) {
            if (isFormed) {
                hpcaHandler.tryGatherClientComponents(this.getLevel(), this.getPos(), this.getFrontFacing(), this.getUpwardsFacing(), this.isFlipped);
            } else {
                hpcaHandler.clearClientComponents();
            }
        }
        return page;
    }

    @Override
    public void addDisplayText(List<Component> textList) {
        // transform into two-state system for
        // display
        // Energy Usage
        // Provided Computation
        MultiblockDisplayText.builder(textList, isFormed()).setWorkingStatus(true, hpcaHandler.cachedCWUt > 0).setWorkingStatusKeys("gtceu.multiblock.idling", "gtceu.multiblock.idling", "gtceu.multiblock.data_bank.providing").addCustom(tl -> {
            if (isFormed()) {
                tl.add(Component.translatable("gtceu.multiblock.hpca.energy", ElectricText.power(hpcaHandler.cachedEUt), ElectricText.power(hpcaHandler.maximumEUt), ElectricText.tier(GTUtil.getTierByVoltage(hpcaHandler.maximumEUt))).withStyle(ChatFormatting.GRAY));
                Component cwutInfo = Component.literal(hpcaHandler.cachedCWUt + " / " + hpcaHandler.maxCWUt + " CWU/t").withStyle(ChatFormatting.AQUA);
                tl.add(Component.translatable("gtceu.multiblock.hpca.computation", cwutInfo).withStyle(ChatFormatting.GRAY));
                Component temperatureInfo = Component.literal(FormattingUtil.formatNumbers(displayedTemperature))
                        .withStyle(overheated ? ChatFormatting.RED :
                                displayedTemperature >= SAFE_TEMPERATURE ? ChatFormatting.YELLOW : ChatFormatting.GREEN);
                tl.add(Component.translatable("gtceu.multiblock.hpca.temperature", temperatureInfo).withStyle(ChatFormatting.GRAY));
            }
        }).addWorkingStatusLine();
    }

    private final class HpcaGrid extends UIElement {

        private static final int SIZE = 47;
        private static final int CELL = 13;
        private static final int CELL_PITCH = 15;
        private static final int CELL_OFFSET = 2;

        private final SyncValue<Integer> progress;
        private final ProgressTexture outline = new ProgressTexture(GuiTextures.HPCA_COMPONENT_OUTLINE.getSubTexture(0.0, 0.0, 1.0, 0.5),
                GuiTextures.HPCA_COMPONENT_OUTLINE.getSubTexture(0.0, 0.5, 1.0, 0.5)).setFillDirection(ProgressTexture.FillDirection.LEFT_TO_RIGHT);

        private HpcaGrid() {
            layout(l -> l.size(SIZE, SIZE));
            progress = addSyncValue(SyncValue.ofInt(() -> hpcaHandler.cachedCWUt > 0 ? (int) Math.round(progressSupplier.getAsDouble() * 1000) : 0, 0));
            bindTooltips(() -> {
                var lines = new ArrayList<Component>();
                addHPCAInfo(lines);
                return lines;
            });
        }

        @Override
        @OnlyIn(Dist.CLIENT)
        public void drawInBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
            int x = getPositionX(), y = getPositionY();
            outline.setProgress(progress.getValue() / 1000.0);
            outline.draw(graphics, mouseX, mouseY, x, y, SIZE, SIZE);
            for (int i = 0; i < 9; i++) {
                hpcaHandler.getComponentTexture(i).draw(graphics, mouseX, mouseY, x + CELL_OFFSET + CELL_PITCH * (i % 3),
                        y + CELL_OFFSET + CELL_PITCH * (i / 3), CELL, CELL);
            }
            super.drawInBackground(graphics, mouseX, mouseY, partialTicks);
        }
    }

    private void addHPCAInfo(List<Component> textList) {
        hpcaHandler.addInfo(textList);
        if (overheated) {
            textList.add(Component.translatable("gtceu.multiblock.hpca.info_overheated",
                    FormattingUtil.formatNumbers(SAFE_TEMPERATURE)).withStyle(ChatFormatting.RED));
        }
    }

    @Getter
    public static class HPCAGridHandler {

        // structure info
        private final List<IHPCAComponentHatch> components = new ArrayList<>();
        private final Set<IHPCACoolantProvider> coolantProviders = new ReferenceOpenHashSet<>();
        private final Set<IHPCAComputationProvider> computationProviders = new ReferenceOpenHashSet<>();
        private int numBridges;
        private long maxCWUt;
        private long upkeepEUt;
        private long maximumEUt;
        private int maxCoolingDemand;
        // 本刻实扣时按当时的组件计价，刷新和拆换组件不能重算已交付的部分。
        private int lastTimeStamp = Integer.MIN_VALUE;
        private boolean allocationClosed;
        @SaveToDisk(defaultValue = "0")
        @SaveToItem(saveOnClone = false)
        private long allocatedCWUt;
        @SaveToDisk(defaultValue = "0")
        @SaveToItem(saveOnClone = false)
        private long allocatedEUt;
        @SaveToDisk(defaultValue = "0")
        @SaveToItem(saveOnClone = false)
        private int allocatedHeat;
        // 首次实扣可能先于机器 tick 跨刻。暂停期间保留已结束、尚未结算的负载。
        @SaveToDisk(defaultValue = "0")
        @SaveToItem(saveOnClone = false)
        private long pendingCWUt;
        @SaveToDisk(defaultValue = "0")
        @SaveToItem(saveOnClone = false)
        private long pendingEU;
        @SaveToDisk(defaultValue = "0")
        @SaveToItem(saveOnClone = false)
        private int pendingHeat;
        // cached gui info
        // holding these values past the computation clear because GUI is too "late" to read the state in time
        @SyncToClient
        private long cachedEUt;
        @SyncToClient
        private long cachedCWUt;

        public HPCAGridHandler() {}

        public void onStructureForm(IHPCAComponentHatch[] components) {
            reset();
            for (var component : components) {
                this.components.add(component);
                if (component instanceof IHPCACoolantProvider coolantProvider) {
                    this.coolantProviders.add(coolantProvider);
                }
                if (component instanceof IHPCAComputationProvider computationProvider) {
                    if (this.computationProviders.add(computationProvider)) maxCoolingDemand += computationProvider.getCoolingPerTick();
                    maxCWUt += computationProvider.getCWUPerTick();
                }
                if (component.isBridge()) {
                    this.numBridges++;
                }
                upkeepEUt += component.getUpkeepEUt();
                maximumEUt += component.getMaxEUt();
            }
        }

        private void reset() {
            components.clear();
            coolantProviders.clear();
            computationProviders.clear();
            numBridges = 0;
            allocationClosed = allocatedCWUt > 0;
            cachedCWUt = 0;
            cachedEUt = 0;
            maxCWUt = 0;
            maxCoolingDemand = 0;
            upkeepEUt = 0;
            maximumEUt = 0;
        }

        public void tick(int timer) {
            // 本刻的首次实扣可能先于机器 tick。能耗和发热都只结算已结束的上一刻。
            rollover(timer);
            cachedCWUt = pendingCWUt;
            cachedEUt = pendingCWUt > 0 ? pendingEU : upkeepEUt;
            pendingCWUt = 0;
            pendingEU = 0;
        }

        private void rollover(int timer) {
            if (lastTimeStamp != timer) {
                lastTimeStamp = timer;
                pendingCWUt += allocatedCWUt;
                pendingEU += allocatedEUt;
                pendingHeat += allocatedHeat;
                allocatedCWUt = 0;
                allocatedEUt = 0;
                allocatedHeat = 0;
                allocationClosed = false;
            }
        }

        private double calculateTemperatureChange(HPCAMachine machine, boolean forceCoolWithActive) {
            int heat = pendingHeat;
            pendingHeat = 0;
            return calculateTemperatureChange(machine, null, forceCoolWithActive, heat);
        }

        /**
         * Calculate the temperature differential this tick given active computation and consume coolant.
         *
         * @param coolantTank         The tank to drain coolant from.
         * @param forceCoolWithActive Whether active coolers should forcibly cool even if temperature is already
         *                            decreasing due to passive coolers. Used when the HPCA is running very hot.
         * @return The temperature change, can be positive or negative.
         */
        public double calculateTemperatureChange(IKeyHandler<AEFluidKey> coolantTank, boolean forceCoolWithActive) {
            return calculateTemperatureChange(null, coolantTank, forceCoolWithActive, allocatedHeat);
        }

        private double calculateTemperatureChange(@Nullable HPCAMachine machine, @Nullable IKeyHandler<AEFluidKey> coolantTank,
                                                  boolean forceCoolWithActive, int temperatureIncrease) {
            // calculate temperature decrease
            long maxPassiveCooling = 0;
            long maxActiveCooling = 0;
            int maxCoolantDrain = 0;
            for (var coolantProvider : coolantProviders) {
                if (coolantProvider.isActiveCooler()) {
                    maxActiveCooling += coolantProvider.getCoolingAmount();
                    maxCoolantDrain += coolantProvider.getMaxCoolantPerTick();
                } else {
                    maxPassiveCooling += coolantProvider.getCoolingAmount();
                }
            }
            double temperatureChange = temperatureIncrease - maxPassiveCooling;
            // quick exit if no active cooling/coolant drain is present
            if (maxActiveCooling == 0 && maxCoolantDrain == 0) {
                return temperatureChange;
            }
            if (forceCoolWithActive || maxActiveCooling <= temperatureChange) {
                // try to fully utilize active coolers
                int coolantDrained = drainCoolant(machine, coolantTank, maxCoolantDrain);
                if (coolantDrained > 0) {
                    if (coolantDrained == maxCoolantDrain) {
                        // coolant requirement was fully met
                        temperatureChange -= maxActiveCooling;
                    } else {
                        // coolant requirement was only partially met, cool proportional to fluid amount drained
                        // a * (b / c)
                        temperatureChange -= maxActiveCooling * (1.0 * coolantDrained / maxCoolantDrain);
                    }
                }
            } else if (temperatureChange > 0) {
                // try to partially utilize active coolers to stabilize to zero
                double temperatureToDecrease = Math.min(temperatureChange, maxActiveCooling);
                int coolantToDrain = Math.max(1, (int) (maxCoolantDrain * (temperatureToDecrease / maxActiveCooling)));
                int coolantDrained = drainCoolant(machine, coolantTank, coolantToDrain);
                if (coolantDrained > 0) {
                    if (coolantDrained == coolantToDrain) {
                        // successfully stabilized to zero
                        return 0;
                    } else {
                        // coolant requirement was only partially met, cool proportional to fluid amount drained
                        // a * (b / c)
                        temperatureChange -= temperatureToDecrease * (1.0 * coolantDrained / coolantToDrain);
                    }
                }
            }
            return temperatureChange;
        }

        private int drainCoolant(@Nullable HPCAMachine machine, @Nullable IKeyHandler<AEFluidKey> coolantTank, int amount) {
            if (machine != null) {
                return machine.inputCoolant(amount);
            }
            if (coolantTank == null) return 0;
            return (int) coolantTank.extract(AEFluidKey.of(getCoolant()), amount, false);
        }

        /**
         * Get the coolant stack for this HPCA. Eventually this could be made more diverse with different
         * coolants from different Active Cooler components, but currently it is just a fixed Fluid.
         */
        public FluidStack getCoolantStack(int amount) {
            return new FluidStack(getCoolant(), amount);
        }

        private Fluid getCoolant() {
            return GTMaterials.PCBCoolant.getFluid();
        }

        /**
         * Randomly damages one currently functional HPCA component.
         */
        public void damageHPCAComponent() {
            List<IHPCAComponentHatch> candidates = new ArrayList<>();
            for (var component : components) {
                if (component.canBeDamaged() && !component.isDamaged()) {
                    candidates.add(component);
                }
            }
            if (!candidates.isEmpty()) {
                candidates.get(GTValues.RNG.nextInt(candidates.size())).setDamaged(true);
            }
        }

        /**
         * Allocate computation on a given request. Allocates for one tick.
         */
        public long allocateCWUt(int timer, long cwu, boolean simulate) {
            return allocateCWUt(timer, cwu, simulate, null);
        }

        /**
         * Context-aware allocation: simulated queries never mutate rollover or live allocation fields.
         */
        public long allocateCWUt(int timer, long cwu, boolean simulate, @Nullable ComputationContext context) {
            if (cwu <= 0 || (allocationClosed && lastTimeStamp == timer)) return 0;
            if (simulate) {
                long allocated = lastTimeStamp == timer ? allocatedCWUt : 0;
                long available = maxCWUt - allocated;
                if (available <= 0) return 0;
                return context != null ? context.simulateAllocate(this, available, cwu) : Math.min(cwu, available);
            }
            rollover(timer);
            long available = maxCWUt - allocatedCWUt;
            if (available <= 0) return 0;
            long toAllocate = Math.min(cwu, available);
            this.allocatedCWUt += toAllocate;
            if (allocatedCWUt == maxCWUt) {
                allocatedEUt = maximumEUt;
                allocatedHeat = maxCoolingDemand;
            } else {
                allocatedEUt = upkeepEUt + (maximumEUt - upkeepEUt) * allocatedCWUt / maxCWUt;
                allocatedHeat = (int) Math.round((double) maxCoolingDemand * allocatedCWUt / maxCWUt);
            }
            return toAllocate;
        }

        /**
         * The current EU/t this HPCA should use, considering passive drain, current computation, etc..
         */
        public long getCurrentEUt() {
            return allocatedCWUt > 0 ? allocatedEUt : upkeepEUt;
        }

        /**
         * How much cooling this HPCA can provide. NOT related to coolant fluid consumption.
         */
        public int getMaxCoolingAmount() {
            int maxCooling = 0;
            for (var coolantProvider : coolantProviders) {
                maxCooling += coolantProvider.getCoolingAmount();
            }
            return maxCooling;
        }

        /**
         * How much cooling this HPCA can require. NOT related to coolant fluid consumption.
         */
        public int getMaxCoolingDemand() {
            return maxCoolingDemand;
        }

        /**
         * How much coolant this HPCA can consume in a tick, in mB/t.
         */
        public int getMaxCoolantDemand() {
            int maxCoolant = 0;
            for (var coolantProvider : coolantProviders) {
                maxCoolant += coolantProvider.getMaxCoolantPerTick();
            }
            return maxCoolant;
        }

        public void addInfo(List<Component> textList) {
            // Max Computation
            MutableComponent data = Component.literal(Long.toString(maxCWUt)).withStyle(ChatFormatting.AQUA);
            textList.add(Component.translatable("gtceu.multiblock.hpca.info_max_computation", data).withStyle(ChatFormatting.GRAY));
            // Cooling
            ChatFormatting coolingColor = getMaxCoolingAmount() < getMaxCoolingDemand() ? ChatFormatting.RED : ChatFormatting.GREEN;
            data = Component.literal(Integer.toString(getMaxCoolingDemand())).withStyle(coolingColor);
            textList.add(Component.translatable("gtceu.multiblock.hpca.info_max_cooling_demand", data).withStyle(ChatFormatting.GRAY));
            data = Component.literal(Integer.toString(getMaxCoolingAmount())).withStyle(coolingColor);
            textList.add(Component.translatable("gtceu.multiblock.hpca.info_max_cooling_available", data).withStyle(ChatFormatting.GRAY));
            // Coolant Required
            if (getMaxCoolantDemand() > 0) {
                data = Component.translatable("gtceu.universal.liters", getMaxCoolantDemand()).withStyle(ChatFormatting.YELLOW).append(" ");
                Component coolantName = Component.translatable("gtceu.multiblock.hpca.info_coolant_name").withStyle(ChatFormatting.YELLOW);
                data.append(coolantName);
            } else {
                data = Component.literal("0").withStyle(ChatFormatting.GREEN);
            }
            textList.add(Component.translatable("gtceu.multiblock.hpca.info_max_coolant_required", data).withStyle(ChatFormatting.GRAY));
            // Bridging
            if (numBridges > 0) {
                textList.add(Component.translatable("gtceu.multiblock.hpca.info_bridging_enabled").withStyle(ChatFormatting.GREEN));
            } else {
                textList.add(Component.translatable("gtceu.multiblock.hpca.info_bridging_disabled").withStyle(ChatFormatting.RED));
            }
        }

        public ResourceTexture getComponentTexture(int index) {
            if (components.size() <= index) {
                return GuiTextures.BLANK_TRANSPARENT;
            }
            return components.get(index).getComponentIcon();
        }

        public void tryGatherClientComponents(Level world, BlockPos pos, Direction frontFacing, Direction upwardsFacing, boolean flip) {
            components.clear();
            Direction relativeUp = RelativeDirection.UP.getRelative(frontFacing, upwardsFacing, flip);
            BlockPos testPos = pos.relative(frontFacing.getOpposite(), 3).relative(relativeUp, 3);
            for (int i = 0; i < 3; i++) {
                for (int j = 0; j < 3; j++) {
                    BlockPos tempPos = testPos.relative(frontFacing, j).relative(relativeUp.getOpposite(), i);
                    BlockEntity be = world.getBlockEntity(tempPos);
                    if (be instanceof IHPCAComponentHatch hatch) {
                        components.add(hatch);
                    } else if (be instanceof MetaMachineBlockEntity machineBE) {
                        MetaMachine machine = machineBE.getMetaMachine();
                        if (machine instanceof IHPCAComponentHatch hatch) {
                            components.add(hatch);
                        }
                    }
                    // if here without a hatch, something went wrong, better to skip than add a null into the mix.
                }
            }
        }

        public void clearClientComponents() {
            components.clear();
        }
    }
}
