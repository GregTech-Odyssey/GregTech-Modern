package com.gregtechceu.gtceu.common.data.machines;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.machine.multiblockpro.Piece;
import com.gregtechceu.gtceu.api.machine.multiblockpro.Structure;
import com.gregtechceu.gtceu.api.machine.multiblockpro.Symbols;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import com.gregtechceu.gtceu.api.recipe.modifier.RecipeModifier;
import com.gregtechceu.gtceu.api.registry.registrate.MachineBuilder;
import com.gregtechceu.gtceu.api.tooltip.ElectricText;
import com.gregtechceu.gtceu.api.tooltip.Tips;
import com.gregtechceu.gtceu.client.renderer.machine.HPCAPartRenderer;
import com.gregtechceu.gtceu.client.renderer.machine.OverlayTieredActiveMachineRenderer;
import com.gregtechceu.gtceu.client.util.TooltipHelper;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.common.machine.multiblock.electric.research.DataBankMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.electric.research.HPCAMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.electric.research.NetworkSwitchMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.electric.research.ResearchStationMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.DataAccessHatchMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ObjectHolderMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.OpticalComputationHatchMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.OpticalDataHatchMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.hpca.HPCABridgePartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.hpca.HPCAComputationPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.hpca.HPCACoolerPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.hpca.HPCAEmptyPartMachine;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;

import com.gto.registrate.builders.ItemBuilder;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

import static com.gregtechceu.gtceu.api.GTValues.*;
import static com.gregtechceu.gtceu.api.pattern.Predicates.*;
import static com.gregtechceu.gtceu.api.pattern.util.RelativeDirection.*;
import static com.gregtechceu.gtceu.common.data.GTBlocks.*;
import static com.gregtechceu.gtceu.common.data.GTMachines.CREATIVE_TOOLTIPS;
import static com.gregtechceu.gtceu.common.registry.GTRegistration.REGISTRATE;

@SuppressWarnings("unused")
@net.minecraft.MethodsReturnNonnullByDefault
@javax.annotation.ParametersAreNonnullByDefault
public class GTResearchMachines {

    public static final MultiblockMachineDefinition RESEARCH_STATION = REGISTRATE
            .multiblock("research_station", ResearchStationMachine::new)
            .nonYAxisRotation()
            .recipeType(GTRecipeTypes.RESEARCH_STATION_RECIPES)
            .appearanceBlock(ADVANCED_COMPUTER_CASING)
            .recipeModifier(RecipeModifier.OVERCLOCKING)
            .tips(Tips.warning(Component.translatable("gtceu.machine.retired_research.tooltip")))
            .structure(definition -> {
                var symbols = Symbols.create()
                        .where('S', controller(definition))
                        .where('X', blocks(COMPUTER_CASING.get()))
                        .where(' ', any())
                        .where('-', air())
                        .where('V', blocks(COMPUTER_HEAT_VENT.get()))
                        .where('A', blocks(ADVANCED_COMPUTER_CASING.get()))
                        .wherePart('P', blocks(COMPUTER_CASING.get())
                                .or(abilities(PartAbility.INPUT_ENERGY).setMinGlobalLimited(1).setMaxGlobalLimited(2, 1))
                                .or(abilities(PartAbility.COMPUTATION_DATA_RECEPTION).setExactLimit(1))
                                .or(autoAbilities(true, false, false)))
                        .where('H', blockDirection(GTResearchMachines.OBJECT_HOLDER.get(), RelativeDirection.BACK));
                var piece = Piece.start(LEFT, UP, FRONT)
                        .aisle("XXX", "VVV", "PPP", "PPP", "PPP", "VVV", "XXX")
                        .aisle("XXX", "VAV", "AAA", "AAA", "AAA", "VAV", "XXX")
                        .aisle("XXX", "VAV", "XAX", "XSX", "XAX", "VAV", "XXX")
                        .aisle("XXX", "XAX", "---", "---", "---", "XAX", "XXX")
                        .aisle(" X ", "XAX", "---", "---", "---", "XAX", " X ")
                        .aisle(" X ", "XAX", "-A-", "-H-", "-A-", "XAX", " X ")
                        .aisle("   ", "XXX", "---", "---", "---", "XXX", "   ")
                        .build();
                return Structure.root(piece).symbols(symbols).build();
            })
            .sidedWorkableCasingRenderer("block/casings/hpca/advanced_computer_casing",
                    GTCEu.id("block/multiblock/research_station"))
            .renderMultiblockXEIPreview(false)
            .itemBuilder(GTResearchMachines::hideRetiredMachine)
            .register();

    public static final MachineDefinition OBJECT_HOLDER = REGISTRATE.machine("object_holder", ObjectHolderMachine::new)
            .langValue("Object Holder")
            .tier(ZPM)
            .allRotation()
            .itemBuilder(GTResearchMachines::hideRetiredMachine)
            .tips(Tips.warning(Component.translatable("gtceu.machine.retired_research.tooltip")))
            .renderer(() -> new OverlayTieredActiveMachineRenderer(ZPM, GTCEu.id("block/machine/part/object_holder"),
                    GTCEu.id("block/machine/part/object_holder_active")))
            .register();

    @SuppressWarnings("deprecation")
    private static void hideRetiredMachine(ItemBuilder<?, ?> item) {
        // Register the item for existing saves without filling a creative tab.
        item.tab(CreativeModeTabs.SEARCH, tab -> {});
    }

    public static final MachineDefinition DATA_BANK = REGISTRATE.multiblock("data_bank", DataBankMachine::new)
            .langValue("Data Bank")
            .checkPriority(2)
            .nonYAxisRotation()
            .appearanceBlock(COMPUTER_CASING)
            .recipeType(GTRecipeTypes.DUMMY_RECIPES)
            .tips(Tips.feature(Component.translatable("gtceu.machine.data_bank.tooltip.0")),
                    Tips.feature(Component.translatable("gtceu.machine.data_bank.tooltip.1")),
                    Tips.supported(Component.translatable("gtceu.machine.data_bank.tooltip.2")),
                    Tips.requirement(Component.translatable("gtceu.machine.data_bank.tooltip.3", ElectricText.power(DataBankMachine.EUT_PER_HATCH))),
                    Tips.requirement(Component.translatable("gtceu.machine.data_bank.tooltip.4", ElectricText.power(DataBankMachine.EUT_PER_HATCH_CHAINED))))
            .structure(definition -> {
                var symbols = Symbols.create()
                        .where('S', controller(definition))
                        .where('X', blocks(COMPUTER_HEAT_VENT.get()))
                        .where('D', blocks(COMPUTER_CASING.get()).setMinGlobalLimited(3)
                                .or(abilities(PartAbility.DATA_ACCESS).setPreviewCount(3))
                                .or(abilities(PartAbility.OPTICAL_DATA_TRANSMISSION).setMinGlobalLimited(1, 1))
                                .or(abilities(PartAbility.OPTICAL_DATA_RECEPTION).setPreviewCount(1)))
                        .where('A', blocks(COMPUTER_CASING.get()))
                        .wherePart('C', blocks(HIGH_POWER_CASING.get()).setMinGlobalLimited(4)
                                .or(abilities(PartAbility.INPUT_ENERGY).setMinGlobalLimited(1).setMaxGlobalLimited(2, 1))
                                .or(autoAbilities(true, false, false)));
                var piece = Piece.start(LEFT, UP, FRONT)
                        .aisle("XDDDX", "XDDDX", "XDDDX")
                        .aisle("XDDDX", "XAAAX", "XDDDX")
                        .aisle("XCCCX", "XCSCX", "XCCCX")
                        .build();
                return Structure.root(piece).symbols(symbols).build();
            })
            .workableCasingRenderer(GTCEu.id("block/casings/hpca/high_power_casing"),
                    GTCEu.id("block/multiblock/data_bank"))
            .register();

    public static final MachineDefinition NETWORK_SWITCH = REGISTRATE
            .multiblock("network_switch", NetworkSwitchMachine::new)
            .checkPriority(2)
            .langValue("Network Switch")
            .nonYAxisRotation()
            .appearanceBlock(COMPUTER_CASING)
            .recipeType(GTRecipeTypes.DUMMY_RECIPES)
            .tips(Tips.feature(Component.translatable("gtceu.machine.network_switch.tooltip.0")),
                    Tips.feature(Component.translatable("gtceu.machine.network_switch.tooltip.1")),
                    Tips.supported(Component.translatable("gtceu.machine.network_switch.tooltip.2")),
                    Tips.requirement(Component.translatable("gtceu.machine.network_switch.tooltip.3", ElectricText.power(NetworkSwitchMachine.EUT_PER_HATCH))))
            .structure(definition -> {
                var symbols = Symbols.create()
                        .where('S', controller(definition))
                        .where('A', blocks(ADVANCED_COMPUTER_CASING.get()))
                        .wherePart('X', blocks(COMPUTER_CASING.get()).setMinGlobalLimited(7)
                                .or(abilities(PartAbility.INPUT_ENERGY).setMinGlobalLimited(1).setMaxGlobalLimited(2, 1))
                                .or(abilities(PartAbility.COMPUTATION_DATA_TRANSMISSION).setMinGlobalLimited(1, 1))
                                .or(abilities(PartAbility.COMPUTATION_DATA_RECEPTION).setMinGlobalLimited(1, 2))
                                .or(autoAbilities(true, false, false)));
                var piece = Piece.start(LEFT, UP, FRONT)
                        .aisle("XXX", "XXX", "XXX")
                        .aisle("XXX", "XAX", "XXX")
                        .aisle("XXX", "XSX", "XXX")
                        .build();
                return Structure.root(piece).symbols(symbols).build();
            })
            .sidedWorkableCasingRenderer("block/casings/hpca/computer_casing",
                    GTCEu.id("block/multiblock/network_switch"))
            .register();

    public static final MachineDefinition HIGH_PERFORMANCE_COMPUTING_ARRAY = REGISTRATE
            .multiblock("high_performance_computation_array", HPCAMachine::new)
            .langValue("High Performance Computation Array (HPCA)")
            .checkPriority(2)
            .nonYAxisRotation()
            // TODO : Make a controllerAppearanceBlock() so the controller CTM's to the correct casings - Also just a
            // good API addition for packdevs
            .appearanceBlock(COMPUTER_CASING)
            .recipeType(GTRecipeTypes.DUMMY_RECIPES)
            .tooltipBuilder((s, l) -> {
                l.add(Tips.lore(Component.translatable("gtceu.machine.high_performance_computation_array.tooltip.0")));
                l.add(Tips.feature(Component.translatable("gtceu.machine.high_performance_computation_array.tooltip.1")));
                l.add(Tips.requirement(Component.translatable("gtceu.machine.high_performance_computation_array.tooltip.2")));
                l.add(Tips.warning(Component.translatable("gtceu.machine.high_performance_computation_array.tooltip.3")));
            })
            .structure(definition -> {
                var symbols = Symbols.create()
                        .where('S', controller(definition))
                        .where('A', blocks(ADVANCED_COMPUTER_CASING.get()))
                        .where('V', blocks(COMPUTER_HEAT_VENT.get()))
                        .where('X', abilities(PartAbility.HPCA_COMPONENT))
                        .wherePart('C', blocks(COMPUTER_CASING.get()).setMinGlobalLimited(5)
                                .or(abilities(PartAbility.INPUT_ENERGY).setMinGlobalLimited(1).setMaxGlobalLimited(2, 1))
                                .or(abilities(PartAbility.IMPORT_FLUIDS).setMaxGlobalLimited(1))
                                .or(abilities(PartAbility.COMPUTATION_DATA_TRANSMISSION).setExactLimit(1))
                                .or(autoAbilities(true, false, false)));
                var piece = Piece.start(LEFT, UP, FRONT)
                        .aisle("AA", "CC", "CC", "CC", "AA")
                        .aisle("VA", "XV", "XV", "XV", "VA")
                        .aisle("VA", "XV", "XV", "XV", "VA")
                        .aisle("VA", "XV", "XV", "XV", "VA")
                        .aisle("SA", "CC", "CC", "CC", "AA")
                        .build();
                return Structure.root(piece).symbols(symbols).build();
            })
            .sidedWorkableCasingRenderer("block/casings/hpca/computer_casing",
                    GTCEu.id("block/multiblock/hpca"))
            .register();

    ////////////////////////////////////////////
    // ******** MULTIBLOCK PARTS ********//
    ////////////////////////////////////////////

    public static final MachineDefinition COMPUTATION_HATCH_TRANSMITTER = registerDataHatch(
            "computation_transmitter_hatch", "Computation Data Transmission Hatch",
            ZPM, (holder) -> new OpticalComputationHatchMachine(holder, true),
            "computation_data_hatch", PartAbility.COMPUTATION_DATA_TRANSMISSION)
            .tips(Tips.stat(Component.translatable("gtceu.part_sharing.disabled")))
            .register();

    public static final MachineDefinition COMPUTATION_HATCH_RECEIVER = registerDataHatch(
            "computation_receiver_hatch", "Computation Data Reception Hatch",
            ZPM, (holder) -> new OpticalComputationHatchMachine(holder, false),
            "computation_data_hatch", PartAbility.COMPUTATION_DATA_RECEPTION)
            .tips(Tips.stat(Component.translatable("gtceu.part_sharing.disabled")))
            .register();

    public static final MachineDefinition DATA_HATCH_TRANSMITTER = registerDataHatch(
            "data_transmitter_hatch", "Optical Data Transmission Hatch",
            LuV, (holder) -> new OpticalDataHatchMachine(holder, true),
            "optical_data_hatch", PartAbility.OPTICAL_DATA_TRANSMISSION)
            .tips(Tips.stat(Component.translatable("gtceu.part_sharing.disabled")))
            .register();

    public static final MachineDefinition DATA_HATCH_RECEIVER = registerDataHatch(
            "data_receiver_hatch", "Optical Data Reception Hatch",
            LuV, (holder) -> new OpticalDataHatchMachine(holder, false),
            "optical_data_hatch", PartAbility.OPTICAL_DATA_RECEPTION)
            .tips(Tips.stat(Component.translatable("gtceu.part_sharing.disabled")))
            .register();

    public static final MachineDefinition DATA_ACCESS_HATCH = REGISTRATE
            .machine("data_access_hatch", (holder) -> new DataAccessHatchMachine(holder, EV, false))
            .langValue("Data Access Hatch")
            .tier(EV)
            .allRotation()
            .abilities(PartAbility.DATA_ACCESS)
            .tips(Tips.feature(Component.translatable("gtceu.machine.data_access_hatch.tooltip.0")),
                    Tips.feature(Component.translatable("gtceu.machine.data_access_hatch.tooltip.1", 9)),
                    Tips.stat(Component.translatable("gtceu.part_sharing.disabled")))
            .overlayTieredHullRenderer("data_access_hatch")
            .register();

    public static final MachineDefinition ADVANCED_DATA_ACCESS_HATCH = REGISTRATE
            .machine("advanced_data_access_hatch", (holder) -> new DataAccessHatchMachine(holder, LuV, false))
            .langValue("Advanced Data Access Hatch")
            .tier(LuV)
            .allRotation()
            .abilities(PartAbility.DATA_ACCESS)
            .tips(Tips.feature(Component.translatable("gtceu.machine.data_access_hatch.tooltip.0")),
                    Tips.feature(Component.translatable("gtceu.machine.data_access_hatch.tooltip.1", 16)),
                    Tips.stat(Component.translatable("gtceu.part_sharing.disabled")))
            .overlayTieredHullRenderer("data_access_hatch")
            .register();

    public static final MachineDefinition CREATIVE_DATA_ACCESS_HATCH = REGISTRATE
            .machine("creative_data_access_hatch", (holder) -> new DataAccessHatchMachine(holder, MAX, true))
            .langValue("Creative Data Access Hatch")
            .tier(MAX)
            .allRotation()
            .abilities(PartAbility.DATA_ACCESS)
            .tooltipBuilder((s, list) -> {
                list.add(Tips.feature(Component.translatable("gtceu.machine.data_access_hatch.tooltip.0")));
                CREATIVE_TOOLTIPS.accept(s, list);
                list.add(Tips.stat(Component.translatable("gtceu.part_sharing.enabled")));
            })
            .overlayTieredHullRenderer("data_access_hatch_creative")
            .register();

    //////////////////////////////////////
    // *********** HPCA ***********//
    //////////////////////////////////////

    public static final BiConsumer<ItemStack, List<Component>> OVERHEAT_TOOLTIPS = (stack, components) -> components
            .add(Tips.warning(Component.translatable("gtceu.machine.hpca.component_type.damaged")
                    .withStyle(style -> style.withColor(TooltipHelper.BLINKING_ORANGE.getCurrent()))));

    public static final MachineDefinition HPCA_EMPTY_COMPONENT = registerHPCAPart(
            "hpca_empty_component", "Empty HPCA Component",
            HPCAEmptyPartMachine::new, "empty", null, null, false)
            .tips(Tips.stat(Component.translatable("gtceu.part_sharing.disabled"))).register();
    public static final MachineDefinition HPCA_COMPUTATION_COMPONENT = registerHPCAPart(
            "hpca_computation_component", "HPCA Computation Component",
            holder -> new HPCAComputationPartMachine(holder, false), "computation", false)
            .tips(
                    Tips.stat(Component.translatable("gtceu.machine.hpca.component_general.upkeep_eut", ElectricText.power(GTValues.VA[GTValues.EV]))),
                    Tips.stat(Component.translatable("gtceu.machine.hpca.component_general.max_eut", ElectricText.power(GTValues.VA[GTValues.LuV]))),
                    Tips.stat(Component.translatable("gtceu.machine.hpca.component_type.computation_cwut", 4)),
                    Tips.stat(Component.translatable("gtceu.machine.hpca.component_type.computation_cooling", 2)),
                    Tips.stat(Component.translatable("gtceu.part_sharing.disabled")))
            .tooltipBuilder(OVERHEAT_TOOLTIPS)
            .register();
    public static final MachineDefinition HPCA_ADVANCED_COMPUTATION_COMPONENT = registerHPCAPart(
            "hpca_advanced_computation_component", "HPCA Advanced Computation Component",
            holder -> new HPCAComputationPartMachine(holder, true), "advanced_computation", true)
            .tips(
                    Tips.stat(Component.translatable("gtceu.machine.hpca.component_general.upkeep_eut", ElectricText.power(GTValues.VA[GTValues.IV]))),
                    Tips.stat(Component.translatable("gtceu.machine.hpca.component_general.max_eut", ElectricText.power(GTValues.VA[GTValues.ZPM]))),
                    Tips.stat(Component.translatable("gtceu.machine.hpca.component_type.computation_cwut", 16)),
                    Tips.stat(Component.translatable("gtceu.machine.hpca.component_type.computation_cooling", 4)),
                    Tips.stat(Component.translatable("gtceu.part_sharing.disabled")))
            .tooltipBuilder(OVERHEAT_TOOLTIPS)
            .register();
    public static final MachineDefinition HPCA_HEAT_SINK_COMPONENT = registerHPCAPart(
            "hpca_heat_sink_component", "HPCA Heat Sink Component",
            holder -> new HPCACoolerPartMachine(holder, false), "heat_sink", null, null, false)
            .tips(Tips.stat(Component.translatable("gtceu.machine.hpca.component_type.cooler_passive")),
                    Tips.stat(Component.translatable("gtceu.machine.hpca.component_type.cooler_cooling", 1)),
                    Tips.stat(Component.translatable("gtceu.part_sharing.disabled")))
            .register();
    public static final MachineDefinition HPCA_ACTIVE_COOLER_COMPONENT = registerHPCAPart(
            "hpca_active_cooler_component", "HPCA Active Cooling Component",
            holder -> new HPCACoolerPartMachine(holder, true), "active_cooler", true)
            .tips(Tips.stat(Component.translatable("gtceu.machine.hpca.component_general.max_eut", ElectricText.power(GTValues.VA[GTValues.IV]))),
                    Tips.stat(Component.translatable("gtceu.machine.hpca.component_type.cooler_active")),
                    Tips.stat(Component.translatable("gtceu.machine.hpca.component_type.cooler_active_coolant",
                            8, GTMaterials.PCBCoolant.getLocalizedName())),
                    Tips.stat(Component.translatable("gtceu.machine.hpca.component_type.cooler_cooling", 2)),
                    Tips.stat(Component.translatable("gtceu.part_sharing.disabled")))
            .register();
    public static final MachineDefinition HPCA_BRIDGE_COMPONENT = registerHPCAPart(
            "hpca_bridge_component", "HPCA Bridge Component",
            HPCABridgePartMachine::new, "bridge", false)
            .tips(Tips.supported(Component.translatable("gtceu.machine.hpca.component_type.bridge")),
                    Tips.stat(Component.translatable("gtceu.machine.hpca.component_general.max_eut", ElectricText.power(GTValues.VA[GTValues.IV]))),
                    Tips.stat(Component.translatable("gtceu.part_sharing.disabled")))
            .register();

    private static MachineBuilder<MachineDefinition> registerDataHatch(String name, String displayName, int tier,
                                                                       Function<MetaMachineBlockEntity, MetaMachine> constructor,
                                                                       String model, PartAbility... abilities) {
        return REGISTRATE.machine(name, constructor)
                .langValue(displayName)
                .tier(tier)
                .allRotation()
                .abilities(abilities)
                .overlayTieredHullRenderer(model);
    }

    private static MachineBuilder<MachineDefinition> registerHPCAPart(String name, String displayName,
                                                                      Function<MetaMachineBlockEntity, MetaMachine> constructor,
                                                                      String texture, boolean isAdvanced) {
        return REGISTRATE.machine(name, constructor)
                .langValue(displayName)
                .allRotation()
                .abilities(PartAbility.HPCA_COMPONENT)
                .renderer(() -> new HPCAPartRenderer(
                        isAdvanced,
                        GTCEu.id("block/overlay/machine/hpca/" + texture),
                        GTCEu.id("block/overlay/machine/hpca/" + (isAdvanced ? "damaged_advanced" : "damaged"))));
    }

    @SuppressWarnings("SameParameterValue")
    private static MachineBuilder<MachineDefinition> registerHPCAPart(String name,
                                                                      String displayName,
                                                                      Function<MetaMachineBlockEntity, MetaMachine> constructor,
                                                                      String texture,
                                                                      @Nullable String activeTexture,
                                                                      @Nullable String damagedTexture,
                                                                      boolean isAdvanced) {
        return REGISTRATE.machine(name, constructor)
                .langValue(displayName)
                .allRotation()
                .abilities(PartAbility.HPCA_COMPONENT)
                .renderer(() -> new HPCAPartRenderer(
                        isAdvanced,
                        GTCEu.id("block/overlay/machine/hpca/" + texture),
                        activeTexture == null ? null : GTCEu.id("block/overlay/machine/hpca/" + activeTexture),
                        activeTexture == null ? null :
                                GTCEu.id("block/overlay/machine/hpca/" + activeTexture + "_emissive"),
                        damagedTexture == null ? null : GTCEu.id("block/overlay/machine/hpca/" + damagedTexture),
                        damagedTexture == null ? null :
                                GTCEu.id("block/overlay/machine/hpca/" + damagedTexture + "_active"),
                        damagedTexture == null ? null :
                                GTCEu.id("block/overlay/machine/hpca/" + damagedTexture + "_emissive")));
    }

    public static void init() {}
}
