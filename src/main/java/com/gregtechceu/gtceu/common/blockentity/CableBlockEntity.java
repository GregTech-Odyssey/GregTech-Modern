package com.gregtechceu.gtceu.common.blockentity;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.PipeBlockEntity;
import com.gregtechceu.gtceu.api.capability.GTCapability;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.capability.IWailaDisplayProvider;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.WireProperties;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.machine.feature.IDataInfoProvider;
import com.gregtechceu.gtceu.api.misc.TickTimeMonitor;
import com.gregtechceu.gtceu.api.tooltip.ElectricText;
import com.gregtechceu.gtceu.common.block.CableBlock;
import com.gregtechceu.gtceu.common.data.GTMaterialBlocks;
import com.gregtechceu.gtceu.common.data.GTTickTimeMonitors;
import com.gregtechceu.gtceu.common.item.PortableScannerBehavior;
import com.gregtechceu.gtceu.common.pipelike.cable.*;
import com.gregtechceu.gtceu.utils.GTMath;
import com.gregtechceu.gtceu.utils.GTUtil;

import com.lowdragmc.lowdraglib.gui.texture.ResourceTexture;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import com.gto.datasynclib.annotations.SaveToDisk;
import com.gto.datasynclib.annotations.SyncToClient;
import com.suried.gtoutils.schedule.Task;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class CableBlockEntity extends PipeBlockEntity<Insulation, WireProperties> implements IDataInfoProvider, IWailaDisplayProvider {

    private WeakReference<EnergyNet> currentEnergyNet = new WeakReference<>(null);
    private static final int meltTemp = 3000;
    private static final int defaultTemp = 298;
    private final EnumMap<Direction, EnergyNetHandler> handlers = new EnumMap<>(Direction.class);
    private final PerTickLongCounter voltageCounter = new PerTickLongCounter(true);
    private final PerTickLongCounter amperageCounter = new PerTickLongCounter(false);
    private EnergyNetHandler defaultHandler;
    private int heatQueue;
    @Getter
    @SaveToDisk(defaultValue = "298")
    @SyncToClient
    private int temperature = defaultTemp;
    private final TickTimeMonitor cableMonitor = this.monitorTick(GTTickTimeMonitors.CABLE, this::update);
    private Task heatSubs;

    public CableBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        super(type, pos, blockState);
    }

    public static CableBlockEntity create(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        return new CableBlockEntity(type, pos, blockState);
    }

    @Override
    public void observe() {
        super.observe();
        EnergyNet net = getEnergyNet();
        if (net == null) return;
        net.observedTick = GTValues.SERVER_TIME;
        checkNetwork();
    }

    @Override
    @Nullable
    public <T> Object getGTCapability(Class<T> cap, @Nullable Direction side) {
        if (cap == GTCapability.ENERGY_CONTAINER) {
            var container = getEnergyContainer(side);
            if (container != null) return container;
            return GTCapability.EMPTY;
        }
        return super.getGTCapability(cap, side);
    }

    @Nullable
    private EnergyNet getEnergyNet() {
        if (!(level instanceof ServerLevel serverLevel)) return null;
        EnergyNet currentEnergyNet = this.currentEnergyNet.get();
        if (currentEnergyNet != null && currentEnergyNet.isValid() && currentEnergyNet.containsNode(getPipeLongPos())) return currentEnergyNet;
        LevelEnergyNet worldENet = LevelEnergyNet.getOrCreate(serverLevel);
        currentEnergyNet = worldENet.getNetFromPos(getBlockPos(), getPipeLongPos());
        if (currentEnergyNet != null) {
            this.currentEnergyNet = new WeakReference<>(currentEnergyNet);
        }
        return currentEnergyNet;
    }

    public void checkNetwork() {
        if (defaultHandler != null) {
            EnergyNet current = getEnergyNet();
            if (defaultHandler.getNet() != current) {
                defaultHandler.updateNetwork(current);
                for (var handler : handlers.values()) {
                    handler.updateNetwork(current);
                }
            }
        }
    }

    @Nullable
    public IEnergyContainer getEnergyContainer(@Nullable Direction side) {
        if (side != null && !isConnected(side)) return null;
        // the EnergyNetHandler can only be created on the server, so we have an empty placeholder for the client
        if (isRemote()) return IEnergyContainer.DEFAULT;
        if (handlers.isEmpty()) initHandlers();
        checkNetwork();
        var container = handlers.getOrDefault(side, defaultHandler);
        if (container == null) return IEnergyContainer.DEFAULT;
        return container;
    }

    @Override
    public boolean canHaveBlockedFaces() {
        return false;
    }

    private void initHandlers() {
        EnergyNet net = getEnergyNet();
        if (net == null) {
            return;
        }
        for (Direction facing : GTUtil.DIRECTIONS) {
            handlers.put(facing, new EnergyNetHandler(net, this, facing));
        }
        defaultHandler = new EnergyNetHandler(net, this, null);
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        if (!level.isClientSide) {
            setTemperature(temperature);
            if (temperature > defaultTemp) {
                subscribeHeat();
            }
        }
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        this.handlers.clear();
        this.defaultHandler = null;
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        unsubscribeHeat();
    }

    private void subscribeHeat() {
        this.heatSubs = subscribeServerTick(heatSubs, cableMonitor);
    }

    private void unsubscribeHeat() {
        this.heatSubs = Task.cancel(this.heatSubs);
    }

    public CableBlock getPipeBlock() {
        return (CableBlock) super.getPipeBlock();
    }

    public long getCurrentVoltage() {
        return voltageCounter.get(getOffsetTimer());
    }

    public double getCurrentAmperage() {
        return Math.round((double) amperageCounter.get(getOffsetTimer()) * 100 / CableTransfer.AMP_UNIT) / 100.0;
    }

    public long getMaxAmperage() {
        return getNodeData().getAmperage();
    }

    public long getMaxVoltage() {
        return getNodeData().getVoltage();
    }

    public void carry(long voltage, long ampUnits, long sourceVoltage) {
        int time = getOffsetTimer();
        voltageCounter.set(time, voltage);
        amperageCounter.set(time, ampUnits);
        var data = getNodeData();
        int heat = sourceVoltage > data.getVoltage() ? CableTransfer.overvoltageHeat(sourceVoltage, data.getVoltage()) : 0;
        long over = amperageCounter.get(time) - data.getAmperage() * CableTransfer.AMP_UNIT;
        if (over > 0) heat = GTMath.saturatedCast(heat + (over + CableTransfer.AMP_UNIT - 1) / CableTransfer.AMP_UNIT * CableTransfer.OVERAMP_HEAT_PER_AMP);
        if (heat > 0) applyHeat(heat);
    }

    private void applyHeat(int amount) {
        heatQueue += amount;
        if (!level.isClientSide && heatSubs == null && temperature + heatQueue > defaultTemp) {
            subscribeHeat();
        }
    }

    private void update() {
        if (heatQueue > 0) {
            // if received heat from overvolting or overamping, add heat
            setTemperature(temperature + heatQueue);
        }
        if (temperature >= meltTemp) {
            // cable melted
            level.setBlockAndUpdate(worldPosition, Blocks.FIRE.defaultBlockState());
            return;
        }
        if (temperature <= defaultTemp) {
            unsubscribeHeat();
            return;
        }
        if (getPipeType().isCable && temperature >= 1500 && GTValues.RNG.nextFloat() < 0.1) {
            // insulation melted
            uninsulate();
            return;
        }
        if (heatQueue == 0) {
            // otherwise cool down
            setTemperature((int) (temperature - Math.pow(temperature - defaultTemp, 0.35)));
        } else {
            heatQueue = 0;
        }
    }

    private void uninsulate() {
        int temp = temperature;
        setTemperature(defaultTemp);
        CableBlock newBlock = GTMaterialBlocks.CABLE_BLOCKS.get(getPipeType().bare.tagPrefix, getPipeBlock().material).get();
        level.setBlockAndUpdate(getBlockPos(), newBlock.defaultBlockState());
        CableBlockEntity newCable = (CableBlockEntity) level.getBlockEntity(getBlockPos());
        if (newCable != null) {
            // should never be null
            newCable.setTemperature(temp);
            newCable.subscribeHeat();
            for (Direction facing : GTUtil.DIRECTIONS) {
                if (isConnected(facing)) {
                    newCable.setConnection(facing, true, true);
                }
            }
            newCable.setChanged();
            // force a block rerender
            newCable.scheduleRenderUpdate();
        }
    }

    public void setTemperature(int temperature) {
        this.temperature = temperature;
        level.getLightEngine().checkBlock(worldPosition);
        if (!level.isClientSide && temperature >= meltTemp) {
            var facing = Direction.UP;
            float xPos = facing.getStepX() * 0.76F + worldPosition.getX() + 0.25F;
            float yPos = facing.getStepY() * 0.76F + worldPosition.getY() + 0.25F;
            float zPos = facing.getStepZ() * 0.76F + worldPosition.getZ() + 0.25F;
            float ySpd = facing.getStepY() * 0.1F + 0.2F + 0.1F * GTValues.RNG.nextFloat();
            float temp = GTValues.RNG.nextFloat() * 2 * (float) Math.PI;
            float xSpd = (float) Math.sin(temp) * 0.1F;
            float zSpd = (float) Math.cos(temp) * 0.1F;
            ((ServerLevel) level).sendParticles(ParticleTypes.SMOKE, xPos + GTValues.RNG.nextFloat() * 0.5F, yPos + GTValues.RNG.nextFloat() * 0.5F, zPos + GTValues.RNG.nextFloat() * 0.5F, 0, xSpd, ySpd, zSpd, 1);
        }
    }

    //////////////////////////////////////
    // ******* Interaction *******//
    //////////////////////////////////////
    @Override
    public ResourceTexture getPipeTexture(boolean isBlock) {
        return isBlock ? GuiTextures.TOOL_WIRE_CONNECT : GuiTextures.TOOL_WIRE_BLOCK;
    }

    @Override
    public List<Component> getDataInfo(PortableScannerBehavior.DisplayMode mode) {
        List<Component> list = new ArrayList<>();
        if (mode == PortableScannerBehavior.DisplayMode.SHOW_ALL || mode == PortableScannerBehavior.DisplayMode.SHOW_ELECTRICAL_INFO) {
            list.add(voltageLine(getCurrentVoltage(), getMaxVoltage()));
            list.add(amperageLine(getCurrentAmperage(), getMaxAmperage()));
            list.add(Component.translatable("gtceu.recipe.temperature", temperature));
        }
        return list;
    }

    private static Component voltageLine(long current, long max) {
        return Component.translatable("gtceu.cable.current_voltage", ElectricText.voltage(current), ElectricText.voltage(max));
    }

    private static Component amperageLine(double current, long max) {
        return Component.translatable("gtceu.cable.current_amperage", ElectricText.amps(current), ElectricText.amps(max));
    }

    @Override
    public void appendWailaTooltip(CompoundTag data, ITooltip iTooltip, BlockAccessor blockAccessor, IPluginConfig iPluginConfig) {
        if (data.contains("cableData", Tag.TAG_COMPOUND)) {
            var tag = data.getCompound("cableData");
            iTooltip.add(voltageLine(tag.getLong("currentVoltage"), tag.getLong("maxVoltage")));
            iTooltip.add(amperageLine(tag.getDouble("currentAmperage"), (long) tag.getDouble("maxAmperage")));
        }
    }

    @Override
    public void appendWailaData(CompoundTag data, BlockAccessor blockAccessor) {
        var cableData = new CompoundTag();
        cableData.putLong("maxVoltage", getMaxVoltage());
        cableData.putLong("currentVoltage", getCurrentVoltage());
        cableData.putDouble("maxAmperage", getMaxAmperage());
        cableData.putDouble("currentAmperage", getCurrentAmperage());
        data.put("cableData", cableData);
    }
}
