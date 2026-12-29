package com.gregtechceu.gtceu.common.machine.multiblock.electric;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.block.IFusionCasingType;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.capability.GTCapability;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableElectricMultiblockMachine;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableEnergyContainer;
import com.gregtechceu.gtceu.api.misc.EnergyContainerList;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.recipe.handler.IRecipeHandlerHolder;
import com.gregtechceu.gtceu.api.recipe.handler.RecipeHandlerUnit;
import com.gregtechceu.gtceu.api.recipe.modifier.RecipeModifier;
import com.gregtechceu.gtceu.api.tooltip.ElectricText;
import com.gregtechceu.gtceu.common.block.FusionCasingBlock;
import com.gregtechceu.gtceu.common.data.GTRecipeDataKeys;
import com.gregtechceu.gtceu.utils.GTUtil;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;

import appeng.api.stacks.AEFluidKey;
import com.gto.datasynclib.annotations.SaveToDisk;
import com.gto.datasynclib.annotations.SyncToClient;
import com.suried.gtoutils.schedule.Task;
import it.unimi.dsi.fastutil.ints.Int2ObjectArrayMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2IntAVLTreeMap;
import it.unimi.dsi.fastutil.longs.Long2IntSortedMap;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

import javax.annotation.ParametersAreNonnullByDefault;

import static com.gregtechceu.gtceu.api.GTValues.*;
import static com.gregtechceu.gtceu.common.data.GTBlocks.*;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class FusionReactorMachine extends WorkableElectricMultiblockMachine {

    // Max EU -> Tier map, used to find minimum tier needed for X EU to start
    private static final Long2IntSortedMap FUSION_ENERGY = new Long2IntAVLTreeMap();
    // Tier -> Suffix map, i.e. LuV -> MKI
    public static final Int2ObjectMap<String> FUSION_NAMES = new Int2ObjectArrayMap<>(4);
    // Minimum registered fusion reactor tier
    public static int MINIMUM_TIER = MAX;
    @Getter
    private final int tier;
    /** @deprecated Use the inherited input energy container. */
    @Deprecated
    @Nullable
    protected EnergyContainerList inputEnergyContainers;
    @SaveToDisk
    protected long heat = 0;
    /** Internal startup-energy buffer; input hatches are held by the parent field. */
    @SaveToDisk
    protected final NotifiableEnergyContainer energyContainer;
    @Getter
    @SyncToClient
    private int color = -1;
    @Nullable
    private GTRecipe colorRecipe;
    @Nullable
    protected Task preHeatSubs;
    private final Supplier<Component> startupReason;

    public FusionReactorMachine(MetaMachineBlockEntity holder, int tier) {
        super(holder);
        this.tier = tier;
        this.energyContainer = createEnergyContainer();
        this.startupReason = () -> startEnergyShort(missingStartEnergy(), energyContainer.getEnergyStored());
    }

    private long missingStartEnergy() {
        var recipe = recipeLogic.getLastRecipe();
        return recipe == null ? 0 : recipe.data.getLong(GTRecipeDataKeys.EU_TO_START) - heat;
    }

    @Override
    protected Runnable recipeHandlerListener() {
        return () -> {
            if (!recipeLogic.isWaiting() || missingStartEnergy() <= energyContainer.getEnergyStored()) {
                recipeLogic.updateTickSubscription();
            }
        };
    }

    public NotifiableEnergyContainer createEnergyContainer() {
        // create an internal energy container for temp storage. its capacity is decided when the structure formed.
        // it doesn't provide any capability of all sides, but null for the goggles mod to check it storages.
        var container = new NotifiableEnergyContainer(this, 0, 0, 0, 0, 0);
        container.setCapabilityValidator(Objects::isNull);
        return container;
    }

    @Override
    public boolean hasBatchConfig() {
        return false;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (!isRemote()) {
            updatePreHeatSubscription();
        }
    }

    @Override
    public void onStructureFormed() {
        super.onStructureFormed();
        this.inputEnergyContainers = super.energyContainer;
        int energyInputCount = getCapabilitiesFlat(IO.IN, GTCapability.ENERGY_CONTAINER).length;
        energyContainer.resetBasicInfo(calculateEnergyStorageFactor(getTier(), energyInputCount), 0, 0, 0, 0);
        for (var handlerList : getCapabilitiesProxy(IO.IN)) {
            this.addSubscription(handlerList.subscribe(this::updatePreHeatSubscription, GTCapability.ENERGY_CONTAINER));
        }
        updatePreHeatSubscription();
    }

    @Override
    public void onStructureInvalid() {
        super.onStructureInvalid();
        this.inputEnergyContainers = null;
        heat = 0;
        energyContainer.resetBasicInfo(0, 0, 0, 0, 0);
        energyContainer.setEnergyStored(0);
        updatePreHeatSubscription();
    }

    //////////////////////////////////////
    // ***** Recipe Logic ******//
    //////////////////////////////////////
    protected void updatePreHeatSubscription() {
        // do preheat logic for heat cool down and charge internal energy container
        if (heat > 0 || (super.energyContainer.getEnergyStored() > 0 &&
                energyContainer.getEnergyStored() < energyContainer.getEnergyCapacity())) {
            preHeatSubs = subscribeServerTick(preHeatSubs, this::updateHeat);
        } else if (preHeatSubs != null) {
            preHeatSubs.cancel();
            preHeatSubs = null;
        }
    }

    @Nullable
    public static GTRecipe recipeModifier(IRecipeHandlerHolder machine, RecipeHandlerUnit unit, GTRecipe recipe) {
        if (!(machine instanceof FusionReactorMachine fusionReactorMachine)) {
            return null;
        }
        var eu = recipe.data.getLong(GTRecipeDataKeys.EU_TO_START);
        if (eu > fusionReactorMachine.energyContainer.getEnergyCapacity()) {
            machine.setIdleReason(Component.translatable("gtceu.issue.start_energy_capacity", ElectricText.energyExact(eu), ElectricText.energyExact(fusionReactorMachine.energyContainer.getEnergyCapacity())));
            return null;
        }
        long heatDiff = eu - fusionReactorMachine.heat;
        if (heatDiff > 0) {
            if (fusionReactorMachine.energyContainer.getEnergyStored() < heatDiff) {
                machine.setIdleReason(startEnergyShort(heatDiff, fusionReactorMachine.energyContainer.getEnergyStored()));
                return null;
            }
        }
        return RecipeModifier.perfectOverclocking(machine, unit, recipe);
    }

    @Override
    public void beforeWorking(RecipeHandlerUnit unit, GTRecipe recipe) {
        long startup = recipe.data.getLong(GTRecipeDataKeys.EU_TO_START);
        if (startup > heat) {
            heat += energyContainer.removeEnergy(startup - heat);
            updatePreHeatSubscription();
        }
        super.beforeWorking(unit, recipe);
    }

    private static Component startEnergyShort(long need, long stored) {
        long percent = stored <= 0 ? 0 : stored >= need ? 100 : stored < Long.MAX_VALUE / 100 ? stored * 100 / need : stored / (need / 100);
        long shown = need / 100 * percent + need % 100 * percent / 100;
        return Component.translatable("gtceu.issue.start_energy_short", ElectricText.energyExact(need), ElectricText.energyExact(shown));
    }

    @Override
    public boolean handleTickRecipe(GTRecipe recipe) {
        long missing = recipe.data.getLong(GTRecipeDataKeys.EU_TO_START) - heat;
        if (missing > 0 && energyContainer.getEnergyStored() < missing) {
            setIdleReason(startupReason);
            return false;
        }
        if (!super.handleTickRecipe(recipe)) return false;
        if (missing > 0) {
            heat += energyContainer.removeEnergy(missing);
            updatePreHeatSubscription();
        }
        return true;
    }

    @Override
    public boolean regressWhenWaiting() {
        // 暂停冷却后先等启动储能补足，运行耗电不足仍按原规则回退。
        return missingStartEnergy() <= energyContainer.getEnergyStored() && super.regressWhenWaiting();
    }

    @Override
    public void onWorking() {
        super.onWorking();
        GTRecipe recipe = recipeLogic.getLastRecipe();
        assert recipe != null;
        if (recipe != colorRecipe) {
            colorRecipe = recipe;
            if (!recipe.fluidOutputs.isEmpty() && recipe.fluidOutputs.outputKey(0) instanceof AEFluidKey fluidKey) {
                int newColor = -16777216 | GTUtil.getFluidColor(fluidKey.getFluid());
                if (color != newColor) {
                    color = newColor;
                }
            }
        }
    }

    public void updateHeat() {
        // Drain heat when the reactor is not active, is paused via soft mallet, or does not have enough energy and has
        // fully wiped recipe progress
        // Don't drain heat when there is not enough energy and there is still some recipe progress, as that makes it
        // doubly hard to complete the recipe
        // (Will have to recover heat and recipe progress)
        if ((getRecipeLogic().isIdle() || !isWorkingEnabled() || (getRecipeLogic().isWaiting() && getRecipeLogic().getProgress() == 0)) && heat > 0) {
            heat = heat <= 10000 ? 0 : (heat - 10000);
        }
        // charge the internal energy storage
        long stored = energyContainer.getEnergyStored();
        long leftStorage = energyContainer.getEnergyCapacity() - stored;
        if (leftStorage > 0) {
            long added = energyContainer.addEnergy(super.energyContainer.removeEnergy(leftStorage));
            if (recipeLogic.isWaiting()) {
                long missing = missingStartEnergy();
                if (missing > stored + added) {
                    setIdleReason(startupReason);
                } else if (missing > stored) {
                    recipeLogic.updateTickSubscription();
                }
            }
        }
        updatePreHeatSubscription();
    }

    @Override
    public long getMaxVoltage() {
        return Math.min(GTValues.V[tier], super.getMaxVoltage());
    }

    @Override
    public long getOverclockVoltage() {
        return super.getMaxVoltage();
    }

    //////////////////////////////////////
    // ******** GUI *********//
    //////////////////////////////////////
    @Override
    public void addDisplayText(List<Component> textList) {
        super.addDisplayText(textList);
        if (isFormed()) {
            textList.add(Component.translatable("gtceu.multiblock.fusion_reactor.energy", this.energyContainer.getEnergyStored(), this.energyContainer.getEnergyCapacity()));
            textList.add(Component.translatable("gtceu.multiblock.fusion_reactor.heat", heat));
        }
    }

    //////////////////////////////////////
    // ******** MISC *********//
    //////////////////////////////////////
    public static void registerFusionTier(int tier, String name) {
        long maxEU = calculateEnergyStorageFactor(tier, 16);
        FUSION_ENERGY.put(maxEU, tier);
        FUSION_NAMES.put(tier, name);
        MINIMUM_TIER = Math.min(tier, MINIMUM_TIER);
    }

    public static int findCeilingTier(long euToStart) {
        long key;
        // tail = submap where all keys are >= EU to start
        // if tail is empty, then EU is greater than all the EU values, so we choose the last key
        // otherwise we want the first key in the tail map
        var tail = FUSION_ENERGY.tailMap(euToStart);
        if (tail.isEmpty()) key = FUSION_ENERGY.lastLongKey();
        else key = tail.firstLongKey();
        return FUSION_ENERGY.get(key);
    }

    public static long calculateEnergyStorageFactor(int tier, int energyInputAmount) {
        return energyInputAmount * (long) Math.pow(2, tier - LuV) * 10000000L;
    }

    public static Block getCasingState(int tier) {
        return switch (tier) {
            case LuV -> FUSION_CASING.get();
            case ZPM -> FUSION_CASING_MK2.get();
            default -> FUSION_CASING_MK3.get();
        };
    }

    public static Block getCoilState(int tier) {
        if (tier == GTValues.LuV) return SUPERCONDUCTING_COIL.get();
        return FUSION_COIL.get();
    }

    public static IFusionCasingType getCasingType(int tier) {
        return switch (tier) {
            case ZPM -> FusionCasingBlock.CasingType.FUSION_CASING_MK2;
            case UV -> FusionCasingBlock.CasingType.FUSION_CASING_MK3;
            default -> FusionCasingBlock.CasingType.FUSION_CASING;
        };
    }
}
