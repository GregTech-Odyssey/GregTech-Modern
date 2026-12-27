package com.gregtechceu.gtceu.common.machine.multiblock.generator;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKeys;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyTooltip;
import com.gregtechceu.gtceu.api.gui.fancy.TooltipsPanel;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockDisplayText;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableElectricMultiblockMachine;
import com.gregtechceu.gtceu.api.machine.trait.MachineTrait;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.KeyIngredient;
import com.gregtechceu.gtceu.api.recipe.handler.ActionResult;
import com.gregtechceu.gtceu.api.recipe.handler.IRecipeHandlerHolder;
import com.gregtechceu.gtceu.api.recipe.handler.RecipeHandlerUnit;
import com.gregtechceu.gtceu.api.recipe.modifier.ParallelLogic;
import com.gregtechceu.gtceu.api.recipe.modifier.RecipeModifier;
import com.gregtechceu.gtceu.api.tooltip.ElectricText;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.uiwidgets.icon.WidgetIcons;
import com.gregtechceu.gtceu.utils.FormattingUtil;
import com.gregtechceu.gtceu.utils.GTMath;

import net.minecraft.ChatFormatting;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import appeng.api.stacks.AEFluidKey;
import com.gto.datasynclib.annotations.SaveToDisk;
import com.gto.datasynclib.annotations.SyncToClient;
import com.gto.datasynclib.util.holder.ObjHolder;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class LargeCombustionEngineMachine extends WorkableElectricMultiblockMachine {

    private static final KeyIngredient LUBRICANT = KeyIngredient.exact(AEFluidKey.of(GTMaterials.Lubricant.getFluid()));
    private static final int LUBRICANT_INTERVAL = 72;
    @Getter
    private final int tier;
    private final KeyIngredient oxygen;
    private final int oxygenAmount;
    @SaveToDisk
    @Nullable
    private BlockPos inputPart;
    @SaveToDisk(defaultValue = "-1")
    private int inputIndex = -1;
    @SaveToDisk
    private final LongArrayList inputHatches = new LongArrayList(4);
    private final LongArrayList candidateHatches = new LongArrayList(4);
    @SaveToDisk(defaultValue = "false")
    @SyncToClient
    private boolean isOxygenBoosted;
    @SaveToDisk(defaultValue = "-1")
    private int lubricantTicks = -1;

    public LargeCombustionEngineMachine(MetaMachineBlockEntity holder, int tier) {
        super(holder);
        this.tier = tier;
        this.oxygen = KeyIngredient.exact(AEFluidKey.of(isExtreme() ? GTMaterials.Oxygen.getFluid(FluidStorageKeys.LIQUID) : GTMaterials.Oxygen.getFluid()));
        this.oxygenAmount = isExtreme() ? 4 : 1;
    }

    private boolean isIntakesObstructed() {
        for (int i = -1; i < 2; i++) {
            for (int j = -1; j < 2; j++) {
                // Skip the controller block itself
                if (i == 0 && j == 0) continue;
                var blockPos = RelativeDirection.offsetPos(getPos(), getFrontFacing(), getUpwardsFacing(), isFlipped(), i, j, 1);
                var blockState = this.getLevel().getBlockState(blockPos);
                if (!blockState.isAir()) return true;
            }
        }
        return false;
    }

    private boolean isExtreme() {
        return getTier() > GTValues.EV;
    }

    public boolean isBoostAllowed() {
        return getMaxVoltage() >= GTValues.V[getTier() + 1];
    }

    //////////////////////////////////////
    // ****** Recipe Logic *******//
    //////////////////////////////////////
    @Override
    public long getOverclockVoltage() {
        if (isOxygenBoosted) return GTValues.V[tier] * 2;
        else return GTValues.V[tier];
    }

    /**
     * @return EUt multiplier that should be applied to the engine's output
     */
    protected double getProductionBoost() {
        if (!isOxygenBoosted) return 1;
        return isExtreme() ? 2.0 : 1.5;
    }

    /**
     * Recipe Modifier for <b>Combustion Engine Multiblocks</b> - can be used as a valid {@link RecipeModifier}
     * <p>
     * Recipe is rejected if the machine's intakes are obstructed or if it doesn't have lubricant<br>
     * Recipe is parallelized up to {@code desiredEUt / recipeEUt} times.
     * EUt is further multiplied by the production boost of the engine.
     *
     * @param machine a {@link LargeCombustionEngineMachine}
     * @param recipe  recipe
     */
    @Nullable
    public static GTRecipe recipeModifier(IRecipeHandlerHolder machine, RecipeHandlerUnit unit, GTRecipe recipe) {
        if (!(machine instanceof LargeCombustionEngineMachine engine)) return null;
        long EUt = recipe.getOutputEUt();
        if (EUt == 0) return null;
        if (engine.isIntakesObstructed()) {
            machine.setIdleReason(Component.translatable("gtceu.issue.intake_obstructed"));
            return null;
        }
        if (engine.lubricantTicks <= 0 && !unit.consume(LUBRICANT, 1, true)) {
            machine.setIdleReason(Component.translatable("gtceu.issue.no_lubricant"));
            return null;
        }

        // ParallelLogic also reads getOverclockVoltage(). A preview must not change the running recipe.
        boolean boosted = engine.isBoostAllowed() && unit.consume(engine.oxygen, engine.oxygenAmount, true);
        boolean previous = engine.isOxygenBoosted;
        try {
            engine.isOxygenBoosted = boosted;
            long voltage = engine.getOverclockVoltage();
            long maxParallel = voltage / EUt;
            long actualParallel = ParallelLogic.getMaxParallelAmount(engine, unit, recipe, maxParallel);
            if (actualParallel == 0) {
                if (maxParallel == 0) machine.setIdleReason(Component.translatable("gtceu.issue.output_power_low", ElectricText.power(EUt), ElectricText.power(voltage)));
                return null;
            }
            recipe.modifier(actualParallel, false);
            recipe.euMultiplier(actualParallel * engine.getProductionBoost());
            return recipe;
        } finally {
            engine.isOxygenBoosted = previous;
        }
    }

    @Override
    public void beforeWorking(RecipeHandlerUnit unit, GTRecipe recipe) {
        rememberInput(unit);
        isOxygenBoosted = isBoostedRecipe(recipe);
        if (lubricantTicks < 0) lubricantTicks = 0;
        super.beforeWorking(unit, recipe);
    }

    @Override
    public void afterWorking() {
        super.afterWorking();
        isOxygenBoosted = false;
    }

    private static boolean isBoostedRecipe(GTRecipe recipe) {
        // 旧存档的配方被移除时，默认定义的发电量为零，不能据此推断增压。
        long base = recipe.definition.getOutputEUt();
        return base > 0 && recipe.getOutputEUt() > base * recipe.parallels;
    }

    private static void collectHatches(RecipeHandlerUnit unit, LongArrayList hatches) {
        hatches.clear();
        for (var handler : unit.fluidHandlers) {
            if (!(handler instanceof MachineTrait trait)) {
                hatches.clear();
                return;
            }
            hatches.add(trait.getPos().asLong());
        }
        hatches.unstableSort(null);
    }

    private void rememberInput(RecipeHandlerUnit unit) {
        collectHatches(unit, inputHatches);
        inputPart = unit.part == null ? null : unit.part.self().getPos();
        inputIndex = 0;
        var inputs = getInputUnits();
        for (int i = 0; i < inputs.size(); i++) {
            var input = inputs.get(i);
            if (input == unit) break;
            if (input.color == unit.color && input.part == unit.part) inputIndex++;
        }
    }

    @Nullable
    private RecipeHandlerUnit workingInput(GTRecipe recipe) {
        var unit = recipeLogic.getLastOriginUnit();
        if (unit != null) return unit;
        // 切换隔离会改变分组的 part 和顺序，按同色组的实际供液仓恢复，不能借用拆分后剩余的仓。
        int index = inputIndex;
        var inputs = getInputUnits();
        for (int i = 0; i < inputs.size(); i++) {
            var input = inputs.get(i);
            if (input.color != recipe.outputColor) continue;
            if (!inputHatches.isEmpty()) {
                if (input.fluidHandlers.length != inputHatches.size()) continue;
                collectHatches(input, candidateHatches);
                if (!inputHatches.equals(candidateHatches)) continue;
            } else if (inputIndex >= 0) {
                // 没有供液仓记录时沿用原部件和序号。更早的存档只有颜色，必须唯一匹配。
                if (inputPart == null ? input.part != null : input.part == null || !inputPart.equals(input.part.self().getPos())) continue;
                if (index-- != 0) continue;
            }
            if (unit != null) {
                setIdleReason(ActionResult.FAIL_NO_CAPABILITIES);
                return null;
            }
            unit = input;
        }
        if (unit == null) setIdleReason(ActionResult.FAIL_NO_CAPABILITIES);
        else if (inputHatches.isEmpty()) rememberInput(unit);
        return unit;
    }

    @Override
    public boolean handleTickRecipe(GTRecipe recipe) {
        if (lubricantTicks < 0) {
            // Older saves kept the modified EU/t and parallels, but neither boost nor lubricant time.
            isOxygenBoosted = isBoostedRecipe(recipe);
            lubricantTicks = 0;
        }
        if (isOxygenBoosted || lubricantTicks == 0) {
            if (!matchTickRecipe(recipe)) return false;
            var unit = workingInput(recipe);
            if (unit == null || !consumeWorkingFluids(unit)) return false;
        }
        if (!super.handleTickRecipe(recipe)) return false;
        lubricantTicks--;
        return true;
    }

    private boolean consumeWorkingFluids(RecipeHandlerUnit unit) {
        if (lubricantTicks == 0) {
            // Check both supplies before drawing. Only consume from slots available outside recipe inputs.
            if (isOxygenBoosted && !unit.consume(oxygen, oxygenAmount, true)) {
                setIdleReason(ActionResult.failInsufficientIn(oxygen, oxygenAmount));
                return false;
            }
            if (!unit.consume(LUBRICANT, 1, false)) {
                setIdleReason(Component.translatable("gtceu.issue.no_lubricant"));
                return false;
            }
            // Keep the paid interval if a fallible oxygen source fails to commit.
            lubricantTicks = LUBRICANT_INTERVAL;
        }
        if (isOxygenBoosted && !unit.consume(oxygen, oxygenAmount, false)) {
            setIdleReason(ActionResult.failInsufficientIn(oxygen, oxygenAmount));
            return false;
        }
        return true;
    }

    @Override
    public boolean regressWhenWaiting() {
        return false;
    }

    //////////////////////////////////////
    // ******* GUI ********//
    //////////////////////////////////////
    @Override
    public void addDisplayText(List<Component> textList) {
        MultiblockDisplayText.Builder builder = MultiblockDisplayText.builder(textList, isFormed()).setWorkingStatus(recipeLogic.isWorkingEnabled(), recipeLogic.isActive());
        if (isExtreme()) {
            builder.addEnergyProductionLine(GTValues.V[tier + 1], recipeLogic.getLastRecipe() != null ? recipeLogic.getLastRecipe().getOutputEUt() : 0);
        } else {
            builder.addEnergyProductionAmpsLine(GTValues.V[tier] * 3, 3);
        }
        if (recipeLogic.isWorking()) {
            builder.addCurrentEnergyProductionLine(recipeLogic.getLastRecipe() != null ? recipeLogic.getLastRecipe().getOutputEUt() : 0);
        }
        builder.addFuelNeededLine(getRecipeFluidInputInfo(), recipeLogic.getDuration());
        if (isFormed && recipeLogic.isWorking() && isOxygenBoosted) {
            final var key = isExtreme() ? "gtceu.multiblock.large_combustion_engine.liquid_oxygen_boosted" : "gtceu.multiblock.large_combustion_engine.oxygen_boosted";
            builder.addCustom(tl -> tl.add(Component.translatable(key).withStyle(ChatFormatting.AQUA)));
        }
        builder.addReasonLines(recipeLogic);
    }

    @Nullable
    public String getRecipeFluidInputInfo() {
        // Previous Recipe is always null on first world load, so try to acquire a new recipe
        ObjHolder<GTRecipe> recipe = new ObjHolder<>(recipeLogic.getLastRecipe());
        if (recipe.get() == null) {
            findRecipe(getRecipeType(), (u, r) -> {
                var re = r.toRuntime();
                if (matchRecipeInput(u, re)) {
                    recipe.set(re);
                    return true;
                }
                return false;
            }, recipeLogic.getLockedRecipe());
        }
        var runtime = recipe.get();
        long requiredAmount = runtime.inputAmount(runtime.fluidInputs, 0);
        long ocAmount = getMaxVoltage() / recipe.get().getOutputEUt();
        int neededAmount = GTMath.saturatedCast(ocAmount * requiredAmount);
        return ChatFormatting.RED + FormattingUtil.formatNumbers(neededAmount) + "mB";
    }

    private static final List<Component> INTAKES_OBSTRUCTED_TOOLTIP = List.of(
            Component.translatable("gtceu.multiblock.large_combustion_engine.obstructed").setStyle(Style.EMPTY.withColor(ChatFormatting.RED)));

    @Override
    public void attachTooltips(TooltipsPanel tooltipsPanel) {
        super.attachTooltips(tooltipsPanel);
        tooltipsPanel.attachTooltips(IFancyTooltip.covering("gtceu.issue.intake_obstructed", new IFancyTooltip.Basic(() -> WidgetIcons.STATUS_OBSTRUCTED, () -> INTAKES_OBSTRUCTED_TOOLTIP, this::isIntakesObstructed, () -> null)));
    }
}
