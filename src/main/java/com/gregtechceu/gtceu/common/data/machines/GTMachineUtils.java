package com.gregtechceu.gtceu.common.data.machines;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTCEuAPI;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.block.SuperStorageBlock;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidPipeProperties;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.fluids.PropertyFluidFilter;
import com.gregtechceu.gtceu.api.item.DrumMachineItem;
import com.gregtechceu.gtceu.api.item.QuantumTankMachineItem;
import com.gregtechceu.gtceu.api.item.SuperStorageItem;
import com.gregtechceu.gtceu.api.machine.*;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IRotorHolderMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.machine.multiblockpro.Piece;
import com.gregtechceu.gtceu.api.machine.multiblockpro.Structure;
import com.gregtechceu.gtceu.api.machine.multiblockpro.Symbols;
import com.gregtechceu.gtceu.api.machine.steam.SimpleSteamMachine;
import com.gregtechceu.gtceu.api.machine.steam.SteamPressure;
import com.gregtechceu.gtceu.api.pattern.Predicates;
import com.gregtechceu.gtceu.api.pattern.TraceabilityPredicate;
import com.gregtechceu.gtceu.api.pattern.predicates.SimplePredicate;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.handler.IO;
import com.gregtechceu.gtceu.api.recipe.info.FluidRecipeInfo;
import com.gregtechceu.gtceu.api.recipe.modifier.RecipeModifier;
import com.gregtechceu.gtceu.api.registry.registrate.MachineBuilder;
import com.gregtechceu.gtceu.api.registry.registrate.MultiblockMachineBuilder;
import com.gregtechceu.gtceu.api.tooltip.ElectricText;
import com.gregtechceu.gtceu.api.tooltip.StatKind;
import com.gregtechceu.gtceu.api.tooltip.TipSpec;
import com.gregtechceu.gtceu.api.tooltip.Tips;
import com.gregtechceu.gtceu.client.renderer.machine.*;
import com.gregtechceu.gtceu.common.block.BoilerFireboxType;
import com.gregtechceu.gtceu.common.data.*;
import com.gregtechceu.gtceu.common.machine.electric.BatteryBufferMachine;
import com.gregtechceu.gtceu.common.machine.electric.ChargerMachine;
import com.gregtechceu.gtceu.common.machine.electric.TransformerMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.generator.LargeCombustionEngineMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.generator.LargeSteamTurbineMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.generator.LargeTurbineMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.LaserHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.SteamTankValvePartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.TankValvePartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.primitive.MultiblockTankMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.steam.CoolingTowerMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.steam.LargeBoilerMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.steam.LargeBoilerSpec;
import com.gregtechceu.gtceu.common.machine.multiblock.steam.SteamTankMachine;
import com.gregtechceu.gtceu.common.machine.storage.CrateMachine;
import com.gregtechceu.gtceu.common.machine.storage.DrumMachine;
import com.gregtechceu.gtceu.common.machine.storage.QuantumChestMachine;
import com.gregtechceu.gtceu.common.machine.storage.QuantumTankMachine;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.utils.FormattingUtil;

import com.lowdragmc.lowdraglib.utils.BlockInfo;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidType;

import it.unimi.dsi.fastutil.Pair;
import it.unimi.dsi.fastutil.ints.Int2IntFunction;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import static com.gregtechceu.gtceu.api.GTValues.*;
import static com.gregtechceu.gtceu.api.pattern.Predicates.*;
import static com.gregtechceu.gtceu.api.pattern.util.RelativeDirection.*;
import static com.gregtechceu.gtceu.api.recipe.handler.IO.IN;
import static com.gregtechceu.gtceu.common.data.GTBlocks.ALL_FIREBOXES;
import static com.gregtechceu.gtceu.common.data.GTRecipeTypes.DUMMY_RECIPES;
import static com.gregtechceu.gtceu.common.machine.storage.QuantumChestMachine.CHEST_CAPACITY;
import static com.gregtechceu.gtceu.common.machine.storage.QuantumTankMachine.TANK_CAPACITY;
import static com.gregtechceu.gtceu.common.registry.GTRegistration.REGISTRATE;
import static com.gregtechceu.gtceu.utils.FormattingUtil.toEnglishName;

public class GTMachineUtils {

    public static final int[] ALL_TIERS = GTValues.tiersBetween(ULV, GTCEuAPI.isHighTier() ? MAX : UHV);
    public static final int[] ELECTRIC_TIERS = GTValues.tiersBetween(LV, GTCEuAPI.isHighTier() ? OpV : UV);
    public static final int[] LOW_TIERS = GTValues.tiersBetween(LV, EV);
    public static final int[] ULTRA_LOW_TIERS = GTValues.tiersBetween(ULV, EV);
    public static final int[] HIGH_TIERS = GTValues.tiersBetween(IV, GTCEuAPI.isHighTier() ? OpV : UHV);
    public static final int[] MULTI_HATCH_TIERS = GTValues.tiersBetween(EV, GTCEuAPI.isHighTier() ? MAX : UHV);

    public static final Int2IntFunction defaultTankSizeFunction = tier -> (tier <= GTValues.LV ? 8 :
            tier == GTValues.MV ? 12 : tier == GTValues.HV ? 16 : tier == GTValues.EV ? 32 : 64) *
            FluidType.BUCKET_VOLUME;
    public static final Int2IntFunction hvCappedTankSizeFunction = tier -> (tier <= GTValues.LV ? 8 :
            tier == GTValues.MV ? 12 : 16) * FluidType.BUCKET_VOLUME;
    public static final Int2IntFunction largeTankSizeFunction = tier -> (tier <= GTValues.LV ? 32 :
            tier == GTValues.MV ? 48 : 64) * FluidType.BUCKET_VOLUME;
    public static final Int2IntFunction steamGeneratorTankSizeFunction = tier -> Math.min(16 * (1 << (tier - 1)), 64) *
            FluidType.BUCKET_VOLUME;
    public static final Int2IntFunction genericGeneratorTankSizeFunction = tier -> Math.min(4 * (1 << (tier - 1)),
            16) * FluidType.BUCKET_VOLUME;

    public static Reference2IntOpenHashMap<MachineDefinition> DRUM_CAPACITY = new Reference2IntOpenHashMap<>();

    public static MachineDefinition[] registerSimpleMachines(String name, GTRecipeType recipeType,
                                                             Int2IntFunction tankScalingFunction,
                                                             boolean hasPollutionDebuff) {
        return registerSimpleMachines(name, recipeType, tankScalingFunction, hasPollutionDebuff, ELECTRIC_TIERS);
    }

    public static MachineDefinition[] registerSimpleMachines(String name, GTRecipeType recipeType,
                                                             Int2IntFunction tankScalingFunction) {
        return registerSimpleMachines(name, recipeType, tankScalingFunction, false);
    }

    public static MachineDefinition[] registerSimpleMachines(String name, GTRecipeType recipeType) {
        return registerSimpleMachines(name, recipeType, defaultTankSizeFunction);
    }

    public static MachineDefinition[] registerSimpleMachines(String name,
                                                             GTRecipeType recipeType,
                                                             Int2IntFunction tankScalingFunction,
                                                             boolean hasPollutionDebuff,
                                                             int... tiers) {
        return registerTieredMachines(name,
                (holder, tier) -> new SimpleTieredMachine(holder, tier, tankScalingFunction), (tier, builder) -> {
                    builder.recipeModifier(RecipeModifier.OVERCLOCKING);
                    return builder
                            .langValue("%s %s%s".formatted(VLVH[tier], toEnglishName(name), VLVT[tier]))
                            .editableUI(SimpleTieredMachine.EDITABLE_UI_CREATOR.apply(GTCEu.id(name), recipeType))
                            .nonYAxisRotation()
                            .recipeType(recipeType)
                            .workableTieredHullRenderer(GTCEu.id("block/machines/" + name))
                            .tips(workableTiered(tier, GTValues.V[tier], GTValues.V[tier] << 6, recipeType,
                                    tankScalingFunction.applyAsInt(tier), true))
                            .register();
                },
                tiers);
    }

    public static MachineDefinition[] registerTieredMachines(String name,
                                                             BiFunction<MetaMachineBlockEntity, Integer, MetaMachine> factory,
                                                             BiFunction<Integer, MachineBuilder<MachineDefinition>, MachineDefinition> builder,
                                                             int... tiers) {
        MachineDefinition[] definitions = new MachineDefinition[GTValues.TIER_COUNT];
        for (int tier : tiers) {
            var register = REGISTRATE
                    .machine(GTValues.VN[tier].toLowerCase(Locale.ROOT) + "_" + name,
                            holder -> factory.apply(holder, tier))
                    .tier(tier);
            definitions[tier] = builder.apply(tier, register);
        }
        return definitions;
    }

    public static Pair<MachineDefinition, MachineDefinition> registerSteamMachines(String name,
                                                                                   BiFunction<MetaMachineBlockEntity, Boolean, MetaMachine> factory,
                                                                                   BiFunction<Boolean, MachineBuilder<MachineDefinition>, MachineDefinition> builder) {
        MachineDefinition lowTier = builder.apply(false,
                REGISTRATE.machine("lp_%s".formatted(name), holder -> factory.apply(holder, false))
                        .langValue("Low Pressure " + FormattingUtil.toEnglishName(name))
                        .tier(0)
                        .tips(Tips.stat(steamPressureOnlyTip(SteamPressure.ULTRA_LOW_PRESSURE))));
        MachineDefinition highTier = builder.apply(true,
                REGISTRATE.machine("hp_%s".formatted(name), holder -> factory.apply(holder, true))
                        .langValue("High Pressure " + FormattingUtil.toEnglishName(name))
                        .tier(1)
                        .tips(Tips.stat(steamPressureOnlyTip(SteamPressure.ULTRA_LOW_PRESSURE))));
        return Pair.of(lowTier, highTier);
    }

    private static Component steamPressureOnlyTip(long pressure) {
        return Component.translatable("gtceu.universal.tooltip.steam_pressure_only",
                SteamPressure.of(pressure).getDisplayName(), FormattingUtil.formatNumbers(pressure));
    }

    private static Component steamPressureMaxTip(long pressure) {
        return Component.translatable("gtceu.universal.tooltip.steam_pressure_max",
                SteamPressure.of(pressure).getDisplayName(), FormattingUtil.formatNumbers(pressure));
    }

    public static MachineDefinition[] registerFluidHatches(String name, String displayname, String model,
                                                           String tooltip, IO io, int initialCapacity, int slots,
                                                           int[] tiers, PartAbility... abilities) {
        return registerTieredMachines(name,
                (holder, tier) -> new FluidHatchPartMachine(holder, tier, io, initialCapacity, slots),
                (tier, builder) -> {
                    builder.langValue(VNF[tier] + ChatFormatting.RESET + ' ' + displayname)
                            .allRotation()
                            .overlayTieredHullRenderer(model)
                            .abilities(abilities)
                            .tips(Tips.feature(Component.translatable("gtceu.machine." + tooltip + ".tooltip")))
                            .allowCoverOnFront(true);

                    if (slots == 1) {
                        builder.tips(Tips.stat(Component.translatable("gtceu.universal.tooltip.fluid_storage_capacity",
                                FormattingUtil
                                        .formatNumbers(FluidHatchPartMachine.getTankCapacity(initialCapacity, tier)))));
                    } else {
                        builder.tips(Tips.stat(Component.translatable("gtceu.universal.tooltip.fluid_storage_capacity_mult",
                                slots, FormattingUtil
                                        .formatNumbers(FluidHatchPartMachine.getTankCapacity(initialCapacity, tier)))));
                    }
                    return builder.register();
                },
                tiers);
    }

    public static MachineDefinition[] registerTransformerMachines(String langName, int baseAmp) {
        return registerTieredMachines("transformer_%da".formatted(baseAmp),
                (holder, tier) -> new TransformerMachine(holder, tier, baseAmp),
                (tier, builder) -> builder
                        .allRotation()
                        .itemColor((itemStack, index) -> index == 2 ? GTValues.VC[tier + 1] :
                                index == 3 ? GTValues.VC[tier] :
                                        index == 1 ? Long.decode(ConfigHolder.INSTANCE.client.defaultPaintingColor)
                                                .intValue() : -1)
                        .renderer(() -> new TransformerRenderer(tier, baseAmp))
                        .langValue("%s %sTransformer".formatted(VCF[tier] + VOLTAGE_NAMES[tier] + ChatFormatting.RESET,
                                langName))
                        .tips(Tips.feature(Component.translatable("gtceu.machine.transformer.description")),
                                Tips.control(Component.translatable("gtceu.machine.transformer.tooltip_tool_usage")),
                                Tips.stat(Component.translatable("gtceu.machine.transformer.tooltip_transform_down",
                                        ElectricText.flow(baseAmp, tier + 1), ElectricText.flow(baseAmp << 2, tier))),
                                Tips.stat(Component.translatable("gtceu.machine.transformer.tooltip_transform_up",
                                        ElectricText.flow(baseAmp << 2, tier), ElectricText.flow(baseAmp, tier + 1))))
                        .register(),
                GTValues.tiersBetween(ULV, GTCEuAPI.isHighTier() ? OpV : UV));
        // UHV not needed, as a UV transformer transforms up to UHV
    }

    public static MachineDefinition[] registerSimpleGenerator(String name,
                                                              GTRecipeType recipeType,
                                                              Int2IntFunction tankScalingFunction,
                                                              float hazardStrengthPerOperation,
                                                              int... tiers) {
        return registerTieredMachines(name,
                (holder, tier) -> new SimpleGeneratorMachine(holder, tier, hazardStrengthPerOperation * tier,
                        tankScalingFunction),
                (tier, builder) -> builder
                        .langValue("%s %s Generator%s".formatted(VLVH[tier], toEnglishName(name), VLVT[tier]))
                        .editableUI(SimpleGeneratorMachine.EDITABLE_UI_CREATOR.apply(GTCEu.id(name), recipeType))
                        .allRotation()
                        .recipeType(recipeType)
                        .recipeModifier(SimpleGeneratorMachine::recipeModifier)
                        .renderer(() -> new SimpleGeneratorMachineRenderer(tier, GTCEu.id("block/generators/" + name)))
                        .tips(workableTiered(tier, GTValues.V[tier], GTValues.V[tier] << 6, recipeType,
                                tankScalingFunction.applyAsInt(tier), false))
                        .register(),
                tiers);
    }

    public static Pair<MachineDefinition, MachineDefinition> registerSimpleSteamMachines(String name,
                                                                                         GTRecipeType recipeType) {
        return registerSteamMachines("steam_" + name, SimpleSteamMachine::new, (pressure, builder) -> builder
                .allRotation()
                .recipeType(recipeType)
                .recipeModifier(SimpleSteamMachine::recipeModifier)
                .renderer(() -> new WorkableSteamMachineRenderer(pressure, GTCEu.id("block/machines/" + name)))
                .register());
    }

    public static MachineDefinition[] registerBatteryBuffer(int batterySlotSize) {
        return registerTieredMachines("battery_buffer_" + batterySlotSize + "x",
                (holder, tier) -> new BatteryBufferMachine(holder, tier, batterySlotSize),
                (tier, builder) -> builder
                        .allRotation()
                        .renderer(() -> new BatteryBufferRenderer(tier, batterySlotSize))
                        .langValue("%s %s%s".formatted(VCF[tier] + VOLTAGE_NAMES[tier] + ChatFormatting.RESET,
                                batterySlotSize, "x Battery Buffer"))
                        .tips(
                                Tips.stat(Component.translatable("gtceu.universal.tooltip.item_storage_capacity",
                                        batterySlotSize)),
                                Tips.stat(Component.translatable("gtceu.universal.tooltip.voltage_in_out", ElectricText.voltage(GTValues.V[tier], tier))),
                                Tips.stat(Component.translatable("gtceu.universal.tooltip.amperage_in_till", ElectricText.amps(batterySlotSize))),
                                Tips.stat(Component.translatable("gtceu.universal.tooltip.amperage_out_till", ElectricText.amps(batterySlotSize))))
                        .register(),
                ALL_TIERS);
    }

    public static MachineDefinition[] registerCharger(int itemSlotSize) {
        return registerTieredMachines("charger_" + itemSlotSize + "x",
                (holder, tier) -> new ChargerMachine(holder, tier, itemSlotSize),
                (tier, builder) -> builder
                        .allRotation()
                        .renderer(() -> new ChargerRenderer(tier))
                        .langValue("%s %s%s".formatted(VCF[tier] + VOLTAGE_NAMES[tier] + ChatFormatting.RESET,
                                itemSlotSize, "x Turbo Charger"))
                        .tips(Tips.stat(Component.translatable("gtceu.universal.tooltip.item_storage_capacity", itemSlotSize)),
                                Tips.stat(Component.translatable("gtceu.universal.tooltip.voltage_in_out", ElectricText.voltage(GTValues.V[tier], tier))),
                                Tips.stat(Component.translatable("gtceu.universal.tooltip.amperage_in_till", ElectricText.amps(itemSlotSize * ChargerMachine.AMPS_PER_ITEM))))
                        .register(),
                ALL_TIERS);
    }

    public static MachineDefinition[] registerLaserHatch(IO io, int amperage, PartAbility ability) {
        String name = io == IN ? "target" : "source";
        return registerTieredMachines(amperage + "a_laser_" + name + "_hatch",
                (holder, tier) -> new LaserHatchPartMachine(holder, io, tier, amperage), (tier, builder) -> builder
                        .langValue(VNF[tier] + "§r " + FormattingUtil.formatNumbers(amperage) + "§eA§r Laser " +
                                FormattingUtil.toEnglishName(name) + " Hatch")
                        .allRotation()
                        .tips(Tips.feature(Component.translatable("gtceu.machine.laser_hatch." + name + ".tooltip")),
                                Tips.requirement(Component.translatable("gtceu.machine.laser_hatch.both.tooltip")),
                                Tips.stat(io == IN ? StatKind.VOLTAGE_IN : StatKind.VOLTAGE_OUT, StatKind.voltage(V[tier], tier)),
                                Tips.stat(io == IN ? StatKind.AMPERAGE_IN : StatKind.AMPERAGE_OUT, ElectricText.ampsValue(amperage)),
                                Tips.energy(StatKind.ENERGY_CAPACITY, LaserHatchPartMachine.getBufferCapacity(tier, amperage), tier),
                                Tips.stat(Component.translatable("gtceu.part_sharing.disabled")))
                        .abilities(ability)
                        .overlayTieredHullRenderer("laser_hatch." + name)
                        .register(),
                tiersBetween(IV, MAX));
    }

    public static MachineDefinition registerCrate(Material material, int capacity, String lang) {
        boolean wooden = material.hasProperty(PropertyKey.WOOD);

        return REGISTRATE.machine(material.getName() + "_crate", holder -> new CrateMachine(holder, material, capacity))
                .langValue(lang)
                .noneRotation()
                .tips(Tips.stat(Component.translatable("gtceu.universal.tooltip.item_storage_capacity", capacity)))
                .renderer(() -> new CrateRenderer(
                        GTCEu.id("block/machine/crate/" + (wooden ? "wooden" : "metal") + "_crate")))
                .paintingColor(wooden ? 0xFFFFFF : material.getMaterialRGB())
                .itemColor((s, t) -> wooden ? 0xFFFFFF : material.getMaterialRGB())
                .register();
    }

    public static MachineDefinition registerDrum(Material material, int capacity, String lang) {
        boolean wooden = material.hasProperty(PropertyKey.WOOD);
        var definition = REGISTRATE
                .machine(material.getName() + "_drum", MachineDefinition::createDefinition,
                        holder -> new DrumMachine(holder, material, capacity), MetaMachineBlock::new,
                        (holder, prop) -> DrumMachineItem.create(holder, prop, material),
                        MetaMachineBlockEntity::createBlockEntity)
                .langValue(lang)
                .noneRotation()
                .renderer(
                        () -> new MachineRenderer(GTCEu.id("block/machine/" + (wooden ? "wooden" : "metal") + "_drum")))
                .tooltipBuilder((stack, list) -> {
                    TANK_TOOLTIPS.accept(stack, list);
                    if (material.hasProperty(PropertyKey.FLUID_PIPE)) {
                        FluidPipeProperties pipeprops = material.getProperty(PropertyKey.FLUID_PIPE);
                        pipeprops.appendTooltips(list, false, true);
                    }
                })
                .tips(Tips.lore(Component.translatable("gtceu.machine.quantum_tank.tooltip")),
                        Tips.stat(Component.translatable("gtceu.universal.tooltip.fluid_storage_capacity",
                                FormattingUtil.formatNumbers(capacity))))
                .paintingColor(wooden ? 0xFFFFFF : material.getMaterialRGB())
                .itemColor((s, i) -> wooden ? 0xFFFFFF : material.getMaterialRGB())
                .register();
        DRUM_CAPACITY.put(definition, capacity);
        return definition;
    }

    public static MachineDefinition[] registerSuperTanks(String tank_type, int... tiers) {
        MachineDefinition[] definitions = new MachineDefinition[GTValues.TIER_COUNT];
        for (int tier : tiers) {
            long maxAmount = (tier == ULV ? 512L : 2048L << tier) * FluidType.BUCKET_VOLUME;
            var register = REGISTRATE.machine(
                    GTValues.VN[tier].toLowerCase(Locale.ROOT) + "_" + tank_type,
                    MachineDefinition::createDefinition,
                    (holder) -> new QuantumTankMachine(holder, tier, maxAmount),
                    SuperStorageBlock::new,
                    QuantumTankMachineItem::create,
                    MetaMachineBlockEntity::createBlockEntity)
                    .langValue(toEnglishName(tank_type) + " " + LVT[tier])
                    .blockProp(BlockBehaviour.Properties::dynamicShape)
                    .allRotation()
                    .allowExtendedFacing(true)
                    .renderer(() -> new QuantumTankRenderer(tier))
                    .hasTESR(true)
                    .tooltipBuilder(TANK_TOOLTIPS)
                    .tips(Tips.lore(Component.translatable("gtceu.machine.quantum_tank.tooltip")))
                    .register();
            TANK_CAPACITY.put(register, maxAmount);
            definitions[tier] = register;
        }
        return definitions;
    }

    public static MachineDefinition[] registerSuperChests(String chest_type, int... tiers) {
        MachineDefinition[] definitions = new MachineDefinition[GTValues.TIER_COUNT];
        for (int tier : tiers) {
            long maxAmount = tier == ULV ? 1L << 19 : tier == MAX ? Long.MAX_VALUE : 1L << (21 + tier);
            definitions[tier] = REGISTRATE.machine(
                    GTValues.VN[tier].toLowerCase(Locale.ROOT) + "_" + chest_type,
                    MachineDefinition::createDefinition,
                    holder -> new QuantumChestMachine(holder, tier, maxAmount),
                    SuperStorageBlock::new,
                    (block, properties) -> new SuperStorageItem(block, properties, maxAmount),
                    MetaMachineBlockEntity::createBlockEntity)
                    .tier(tier)
                    .langValue(toEnglishName(chest_type) + " " + LVT[tier])
                    .blockProp(BlockBehaviour.Properties::dynamicShape)
                    .allRotation()
                    .allowExtendedFacing(true)
                    .renderer(() -> new QuantumChestRenderer(tier))
                    .hasTESR(true)
                    .tooltipBuilder(CHEST_TOOLTIPS)
                    .tips(Tips.lore(Component.translatable("gtceu.machine.quantum_chest.tooltip")))
                    .register();
            CHEST_CAPACITY.put(definitions[tier], maxAmount);
        }
        return definitions;
    }

    //////////////////////////////////////
    // ********** Misc **********//
    //////////////////////////////////////
    // multi register helpers

    public static MultiblockMachineDefinition registerMultiblockTank(String name, String displayName, int capacity,
                                                                     Supplier<? extends Block> casing,
                                                                     Supplier<? extends Block> valve,
                                                                     @Nullable PropertyFluidFilter filter,
                                                                     BiConsumer<MultiblockMachineBuilder, ResourceLocation> rendererSetup) {
        MultiblockMachineBuilder builder = REGISTRATE
                .multiblock(name, holder -> new MultiblockTankMachine(holder, capacity, filter))
                .langValue(displayName)
                .checkPriority(1)
                .tips(
                        Tips.feature(Component.translatable("gtceu.machine.multiblock.tank.tooltip")),
                        Tips.stat(Component.translatable("gtceu.universal.tooltip.fluid_storage_capacity", FormattingUtil.formatNumbers(capacity))))
                .allRotation()
                .recipeType(DUMMY_RECIPES)
                .structure(definition -> {
                    var symbols = Symbols.create()
                            .where('S', controller(definition))
                            .wherePart('C', blocks(casing.get())
                                    .or(blocks(valve.get()).setMaxGlobalLimited(2, 0)))
                            .where('#', air());
                    var piece = Piece.start(LEFT, UP, FRONT)
                            .aisle("CCC", "CCC", "CCC")
                            .aisle("CCC", "C#C", "CCC")
                            .aisle("CCC", "CSC", "CCC")
                            .build();
                    return Structure.root(piece).symbols(symbols).build();
                })
                .appearanceBlock(casing);
        rendererSetup.accept(builder, GTCEu.id("block/multiblock/multiblock_tank"));
        return builder.register();
    }

    public static MachineDefinition registerTankValve(String name, String displayName, boolean isMetal,
                                                      BiConsumer<MachineBuilder<?>, ResourceLocation> rendererSetup) {
        MachineBuilder<MachineDefinition> builder = REGISTRATE
                .machine(name, holder -> new TankValvePartMachine(holder, isMetal))
                .langValue(displayName)
                .tips(Tips.feature(Component.translatable("gtceu.machine.tank_valve.tooltip")),
                        Tips.stat(Component.translatable("gtceu.part_sharing.disabled")))
                .allRotation();
        rendererSetup.accept(builder, GTCEu.id("block/multiblock/tank_valve"));
        return builder.register();
    }

    public static MultiblockMachineDefinition registerSteamTank(String name, String displayName, long capacity,
                                                                long maxPressure,
                                                                Supplier<? extends Block> casing,
                                                                Supplier<? extends Block> valve,
                                                                BiConsumer<MultiblockMachineBuilder, ResourceLocation> rendererSetup) {
        MultiblockMachineBuilder builder = REGISTRATE
                .multiblock(name, holder -> new SteamTankMachine(holder, capacity, maxPressure))
                .langValue(displayName)
                .checkPriority(1)
                .tips(
                        Tips.feature(Component.translatable("gtceu.machine.steam_tank.tooltip")),
                        Tips.stat(Component.translatable("gtceu.universal.tooltip.steam_storage_capacity",
                                FormattingUtil.formatNumbers(capacity))),
                        Tips.stat(steamPressureMaxTip(maxPressure)))
                .allRotation()
                .recipeType(DUMMY_RECIPES)
                .structure(definition -> {
                    var symbols = Symbols.create()
                            .where('S', controller(definition))
                            .wherePart('C', blocks(casing.get())
                                    .or(blocks(valve.get()).setMaxGlobalLimited(2, 0)))
                            .where('#', air());
                    var piece = Piece.start(LEFT, UP, FRONT)
                            .aisle("CCC", "CCC", "CCC")
                            .aisle("CCC", "C#C", "CCC")
                            .aisle("CCC", "CSC", "CCC")
                            .build();
                    return Structure.root(piece).symbols(symbols).build();
                })
                .appearanceBlock(casing);
        rendererSetup.accept(builder, GTCEu.id("block/multiblock/multiblock_tank"));
        return builder.register();
    }

    public static MachineDefinition registerSteamTankValve(String name, String displayName,
                                                           BiConsumer<MachineBuilder<?>, ResourceLocation> rendererSetup) {
        MachineBuilder<MachineDefinition> builder = REGISTRATE
                .machine(name, SteamTankValvePartMachine::new)
                .langValue(displayName)
                .tips(Tips.feature(Component.translatable("gtceu.machine.steam_tank_valve.tooltip")),
                        Tips.stat(Component.translatable("gtceu.universal.tooltip.steam_pressure_any")),
                        Tips.stat(Component.translatable("gtceu.part_sharing.disabled")))
                .allRotation();
        rendererSetup.accept(builder, GTCEu.id("block/multiblock/tank_valve"));
        return builder.register();
    }

    public static MultiblockMachineDefinition registerCoolingTower(String name, String displayName,
                                                                   Supplier<? extends Block> casing,
                                                                   BiConsumer<MultiblockMachineBuilder, ResourceLocation> rendererSetup) {
        MultiblockMachineBuilder builder = REGISTRATE
                .multiblock(name, CoolingTowerMachine::new)
                .langValue(displayName)
                .checkPriority(1)
                .tips(
                        Tips.feature(Component.translatable("gtceu.machine.cooling_tower.tooltip")),
                        Tips.stat(Component.translatable("gtceu.machine.cooling_tower.rate",
                                FormattingUtil.formatNumbers(CoolingTowerMachine.EXHAUST_PER_OPERATION << 2))))
                .allRotation()
                .recipeType(DUMMY_RECIPES)
                .structure(definition -> {
                    var symbols = Symbols.create()
                            .where('S', controller(definition))
                            .wherePart('C', blocks(casing.get()).setMinGlobalLimited(60)
                                    .or(Predicates.abilities(PartAbility.EXHAUST_STEAM).setExactLimit(1))
                                    .or(Predicates.abilities(PartAbility.EXPORT_FLUIDS).setMinGlobalLimited(1)
                                            .setMaxGlobalLimited(2)))
                            .where('#', air());
                    var piece = Piece.start(LEFT, UP, FRONT)
                            .aisle("CCCCC", "CCCCC", "CCCCC", "CCCCC", "CCSCC")
                            .aisle("CCCCC", "C###C", "C###C", "C###C", "CCCCC")
                            .aisle("CCCCC", "C###C", "C###C", "C###C", "CCCCC")
                            .aisle("CCCCC", "C###C", "C###C", "C###C", "CCCCC")
                            .aisle("CCCCC", "C###C", "C###C", "C###C", "CCCCC")
                            .build();
                    return Structure.root(piece).symbols(symbols).build();
                })
                .appearanceBlock(casing);
        rendererSetup.accept(builder, GTCEu.id("block/multiblock/multiblock_tank"));
        return builder.register();
    }

    public static MultiblockMachineDefinition[] registerTieredMultis(String name,
                                                                     BiFunction<MetaMachineBlockEntity, Integer, MultiblockControllerMachine> factory,
                                                                     BiFunction<Integer, MultiblockMachineBuilder, MultiblockMachineDefinition> builder,
                                                                     int... tiers) {
        MultiblockMachineDefinition[] definitions = new MultiblockMachineDefinition[GTValues.TIER_COUNT];
        for (int tier : tiers) {
            var register = REGISTRATE
                    .multiblock(GTValues.VN[tier].toLowerCase(Locale.ROOT) + "_" + name,
                            holder -> factory.apply(holder, tier))
                    .tier(tier);
            definitions[tier] = builder.apply(tier, register);
        }
        return definitions;
    }

    public static MultiblockMachineDefinition registerLargeBoiler(String name, Supplier<? extends Block> casing,
                                                                  Supplier<? extends Block> pipe,
                                                                  Supplier<? extends Block> fireBox,
                                                                  ResourceLocation texture, BoilerFireboxType firebox,
                                                                  int maxTemperature, int heatSpeed, long steamPressure) {
        // spotless:off
        var boiler = REGISTRATE
                .multiblock("%s_large_boiler".formatted(name),
                        holder -> new LargeBoilerMachine(holder, maxTemperature, heatSpeed, steamPressure))
                .langValue("Large %s Boiler".formatted(FormattingUtil.toEnglishName(name)))
                .checkPriority(1)
                .allowExtendedFacing(false)
                .nonYAxisRotation()
                .recipeType(GTRecipeTypes.LARGE_BOILER_RECIPES)
                .recipeModifier(LargeBoilerMachine::recipeModifier)
                .appearanceBlock(casing)
                .partAppearance((controller, part, side) ->
                        controller.self().getPos().below().getY() == part.self().getPos().getY() ?
                                         fireBox.get().defaultBlockState() : casing.get().defaultBlockState())
                .structure((definition) -> {
                    TraceabilityPredicate fireboxPred = blocks(ALL_FIREBOXES.get(firebox).get()).setMinGlobalLimited(3)
                            .or(Predicates.abilities(PartAbility.IMPORT_FLUIDS).setMinGlobalLimited(1)
                                    .setPreviewCount(1))
                            .or(Predicates.abilities(PartAbility.IMPORT_ITEMS).setMaxGlobalLimited(1)
                                    .setPreviewCount(1))
                            .or(Predicates.abilities(PartAbility.MUFFLER).setExactLimit(1));

                    if (ConfigHolder.INSTANCE.machines.enableMaintenance) {
                        fireboxPred = fireboxPred.or(Predicates.abilities(PartAbility.MAINTENANCE).setExactLimit(1));
                    }

                    var symbols = Symbols.create()
                            .where('S', Predicates.controller(definition))
                            .where('P', blocks(pipe.get()))
                            .wherePart('X', fireboxPred)
                            .wherePart('C', blocks(casing.get()).setMinGlobalLimited(20)
                                    .or(Predicates.abilities(PartAbility.EXPORT_FLUIDS).setMinGlobalLimited(1)
                                            .setPreviewCount(1))
                                    .or(Predicates.abilities(PartAbility.STEAM_OUTPUT).setMinGlobalLimited(1)
                                            .setMaxGlobalLimited(2).setPreviewCount(1)));
                    var piece = Piece.start(LEFT, UP, FRONT)
                            .aisle("XXX", "CCC", "CCC", "CCC")
                            .aisle("XXX", "CPC", "CPC", "CCC")
                            .aisle("XXX", "CSC", "CCC", "CCC")
                            .build();
                    return Structure.root(piece).symbols(symbols).build();
                })
                .recoveryStaticItems(() -> GTMaterialItems.MATERIAL_ITEMS.get(TagPrefix.dustTiny, GTMaterials.Ash).get())
                .renderer(() -> new LargeBoilerRenderer(texture, firebox,
                        GTCEu.id("block/multiblock/generator/large_%s_boiler".formatted(name))))
                .tips(
                        Tips.stat(Component.translatable("gtceu.multiblock.large_boiler.max_temperature", maxTemperature + 274,
                                maxTemperature)),
                        Tips.stat(steamPressureMaxTip(steamPressure)),
                        Tips.feature(Component.translatable("gtceu.machine.large_boiler.pressure_temp",
                                SteamPressure.of(steamPressure).getDisplayName())),
                        Tips.requirement(Component.translatable("gtceu.multiblock.large_boiler.heat_time_tooltip",
                                maxTemperature / heatSpeed / 20)),
                        Tips.warning(Component.translatable("gtceu.multiblock.large_boiler.explosion_tooltip")))
                .register();
        // spotless:on
        LargeBoilerSpec.register(name, boiler, firebox, maxTemperature, heatSpeed);
        return boiler;
    }

    public static MultiblockMachineDefinition registerLargeCombustionEngine(String name, int tier,
                                                                            Supplier<? extends Block> casing,
                                                                            Supplier<? extends Block> gear,
                                                                            Supplier<? extends Block> intake,
                                                                            ResourceLocation casingTexture,
                                                                            ResourceLocation overlayModel) {
        return REGISTRATE.multiblock(name, holder -> new LargeCombustionEngineMachine(holder, tier))
                .allRotation()
                .recipeType(GTRecipeTypes.COMBUSTION_GENERATOR_FUELS)
                .generator(true)
                .recipeModifier(LargeCombustionEngineMachine::recipeModifier)
                .appearanceBlock(casing)
                .structure(definition -> {
                    var symbols = Symbols.create()
                            .where('X', blocks(casing.get()))
                            .where('G', blocks(gear.get()))
                            .wherePart('C', blocks(casing.get()).setMinGlobalLimited(3)
                                    .or(autoAbilities(definition.getRecipeTypes(), false, false, true, true, true, true))
                                    .or(autoAbilities(true, true, false)))
                            .where('D',
                                    ability(PartAbility.OUTPUT_ENERGY,
                                            IntStream.of(ULV, LV, MV, HV, EV, IV, LuV, ZPM, UV, UHV)
                                                    .filter(t -> t >= tier)
                                                    .toArray())
                                            .addTooltips(Component.translatable("gtceu.multiblock.pattern.error.limited.1",
                                                    GTValues.VN[tier])))
                            .where('A',
                                    blocks(intake.get())
                                            .addTooltips(Component.translatable("gtceu.multiblock.pattern.clear_amount_1")))
                            .where('Y', controller(definition));
                    var piece = Piece.start(LEFT, UP, FRONT)
                            .aisle("XXX", "XDX", "XXX")
                            .aisle("XCX", "CGC", "XCX")
                            .aisle("XCX", "CGC", "XCX")
                            .aisle("AAA", "AYA", "AAA")
                            .build();
                    return Structure.root(piece).symbols(symbols).build();
                })
                .recoveryStaticItems(
                        () -> GTMaterialItems.MATERIAL_ITEMS.get(TagPrefix.dustTiny, GTMaterials.Ash).get())
                .workableCasingRenderer(casingTexture, overlayModel)
                .tips(
                        Tips.stat(Component.translatable("gtceu.universal.tooltip.base_production_eut", ElectricText.power(V[tier]))),
                        Tips.requirement(Component.translatable("gtceu.universal.tooltip.uses_per_hour_lubricant",
                                FluidType.BUCKET_VOLUME)),
                        tier > EV ?
                                Tips.bonus(Component.translatable("gtceu.machine.large_combustion_engine.tooltip.boost_extreme", ElectricText.power(V[tier] << 2))) :
                                Tips.bonus(Component.translatable("gtceu.machine.large_combustion_engine.tooltip.boost_regular", ElectricText.power(V[tier] * 3))))
                .register();
    }

    public static MultiblockMachineDefinition registerLargeTurbine(String name, int tier, GTRecipeType recipeType,
                                                                   Supplier<? extends Block> casing,
                                                                   Supplier<? extends Block> gear,
                                                                   ResourceLocation casingTexture,
                                                                   ResourceLocation overlayModel) {
        return registerLargeTurbine(name, tier, recipeType, casing, gear, casingTexture, overlayModel, true);
    }

    public static MultiblockMachineDefinition registerLargeTurbine(String name, int tier, GTRecipeType recipeType,
                                                                   Supplier<? extends Block> casing,
                                                                   Supplier<? extends Block> gear,
                                                                   ResourceLocation casingTexture,
                                                                   ResourceLocation overlayModel,
                                                                   boolean needsMuffler) {
        return registerLargeTurbine(name, tier, recipeType, casing, gear, casingTexture, overlayModel, needsMuffler,
                false);
    }

    public static MultiblockMachineDefinition registerLargeTurbine(String name, int tier, GTRecipeType recipeType,
                                                                   Supplier<? extends Block> casing,
                                                                   Supplier<? extends Block> gear,
                                                                   ResourceLocation casingTexture,
                                                                   ResourceLocation overlayModel,
                                                                   boolean needsMuffler,
                                                                   boolean steam) {
        return REGISTRATE.multiblock(name, holder -> steam ? new LargeSteamTurbineMachine(holder, tier) : new LargeTurbineMachine(holder, tier))
                .allRotation()
                .recipeType(recipeType)
                .generator(true)
                .recipeModifier(LargeTurbineMachine::recipeModifier)
                .appearanceBlock(casing)
                .structure(definition -> {
                    var symbols = Symbols.create()
                            .where('S', controller(definition))
                            .where('G', blocks(gear.get()))
                            .where('C', blocks(casing.get()))
                            .where('R',
                                    new TraceabilityPredicate(
                                            new SimplePredicate(
                                                    state -> MetaMachine.getMachine(state.getWorld(),
                                                            state.getPos()) instanceof IRotorHolderMachine rotorHolder &&
                                                            state.getWorld()
                                                                    .getBlockState(state.getPos()
                                                                            .relative(rotorHolder.self().getFrontFacing()))
                                                                    .isAir(),
                                                    () -> BlockInfo.fromBlockState(GTMachines.ROTOR_HOLDER[HV].defaultBlockState()),
                                                    () -> PartAbility.ROTOR_HOLDER.getAllBlocks().toArray(Block[]::new)))
                                            .addTooltips(Component.translatable("gtceu.multiblock.pattern.clear_amount_3"))
                                            .addTooltips(Component.translatable("gtceu.multiblock.pattern.error.limited.1",
                                                    VN[tier]))
                                            .setExactLimit(1)
                                            .or(abilities(PartAbility.OUTPUT_ENERGY)).setExactLimit(1))
                            .wherePart('H', steam ?
                                    blocks(casing.get())
                                            .or(autoAbilities(definition.getRecipeTypes(), false, false, true, true, true, true))
                                            .or(autoAbilities(true, needsMuffler, false))
                                            .or(Predicates.abilities(PartAbility.STEAM).setMaxGlobalLimited(1)) :
                                    blocks(casing.get())
                                            .or(autoAbilities(definition.getRecipeTypes(), false, false, true, true, true, true))
                                            .or(autoAbilities(true, needsMuffler, false)));
                    var piece = Piece.start(LEFT, UP, FRONT)
                            .aisle("CCCC", "CHHC", "CCCC")
                            .aisle("CHHC", "RGGR", "CHHC")
                            .aisle("CCCC", "CSHC", "CCCC")
                            .build();
                    return Structure.root(piece).symbols(symbols).build();
                })
                .recoveryStaticItems(
                        () -> GTMaterialItems.MATERIAL_ITEMS.get(TagPrefix.dustTiny, GTMaterials.Ash).get())
                .workableCasingRenderer(casingTexture, overlayModel)
                .tips(
                        Tips.stat(Component.translatable("gtceu.universal.tooltip.base_production_eut", ElectricText.power(V[tier] << 1))),
                        Tips.bonus(Component.translatable("gtceu.multiblock.turbine.efficiency_tooltip", VNF[tier])))
                .tips(steam ? Component.translatable("gtceu.universal.tooltip.steam_pressure_any") : null)
                .register();
    }

    // Tooltips
    public @Nullable static Component explosion() {
        if (ConfigHolder.INSTANCE.machines.shouldWeatherOrTerrainExplosion)
            return Tips.feature(Component.translatable("gtceu.universal.tooltip.terrain_resist"));
        return null;
    }

    public static BiConsumer<ItemStack, List<Component>> TANK_TOOLTIPS = (stack, list) -> {
        CompoundTag tag = stack.getTag();
        if (tag != null) {
            CompoundTag fluidTag = null;
            if (tag.contains("stored", Tag.TAG_COMPOUND)) {
                fluidTag = tag.getCompound("stored");
            } else if (tag.contains("Fluid", Tag.TAG_COMPOUND)) {
                fluidTag = tag.getCompound("Fluid");
            }

            if (fluidTag != null) {
                FluidStack stored = FluidStack.loadFluidStackFromNBT(fluidTag);
                if (!stored.isEmpty()) {
                    long storedAmount = tag.getLong("storedAmount");
                    if (storedAmount == 0) {
                        storedAmount = stored.getAmount();
                    }
                    list.add(1, Tips.stat(Component.translatable("gtceu.universal.tooltip.fluid_stored",
                            stored.getDisplayName(), FormattingUtil.formatNumbers(storedAmount))));
                }
            }
        }
    };

    public static BiConsumer<ItemStack, List<Component>> CHEST_TOOLTIPS = (stack, list) -> {
        CompoundTag tag = stack.getTag();
        if (tag != null && tag.contains("stored", Tag.TAG_COMPOUND)) {
            ItemStack itemStack = ItemStack.of(tag.getCompound("stored"));
            if (!itemStack.isEmpty()) {
                long storedAmount = tag.getLong("storedAmount");
                list.add(1, Tips.stat(Component.translatable("gtceu.universal.tooltip.item_stored",
                        itemStack.getHoverName(), FormattingUtil.formatNumbers(storedAmount))));
            }
        }
    };

    public static Component[] workableTiered(int tier, long voltage, long energyCapacity, GTRecipeType recipeType,
                                             long tankCapacity, boolean input) {
        boolean fluid = recipeType.getMaxInputs(FluidRecipeInfo.INSTANCE) > 0 ||
                recipeType.getMaxOutputs(FluidRecipeInfo.INSTANCE) > 0;
        return TipSpec.builder().stats(l -> {
            l.stat(input ? StatKind.VOLTAGE_IN : StatKind.VOLTAGE_OUT, StatKind.voltage(voltage, tier));
            l.energy(StatKind.ENERGY_CAPACITY, energyCapacity, tier);
            if (fluid) l.stat(StatKind.FLUID_CAPACITY, StatKind.number(tankCapacity));
        }).build().toArray();
    }

    public static void init() {}
}
