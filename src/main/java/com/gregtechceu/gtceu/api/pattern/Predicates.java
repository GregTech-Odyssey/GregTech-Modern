package com.gregtechceu.gtceu.api.pattern;

import com.gregtechceu.gtceu.api.GTCEuAPI;
import com.gregtechceu.gtceu.api.block.ICoilType;
import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.blockentity.PipeBlockEntity;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.IBatteryData;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.machine.multiblockpro.assembly.StructureIssue;
import com.gregtechceu.gtceu.api.machine.multiblockpro.constraint.StructureCellPredicate;
import com.gregtechceu.gtceu.api.pattern.predicates.*;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.info.EURecipeInfo;
import com.gregtechceu.gtceu.api.recipe.info.FluidRecipeInfo;
import com.gregtechceu.gtceu.api.recipe.info.ItemRecipeInfo;
import com.gregtechceu.gtceu.common.block.BatteryBlock;
import com.gregtechceu.gtceu.common.block.CoilBlock;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMaterialBlocks;
import com.gregtechceu.gtceu.config.ConfigHolder;

import com.lowdragmc.lowdraglib.utils.BlockInfo;

import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;

import com.gto.datasynclib.datastream.DataComponentKey;
import com.gto.registrate.util.entry.RegistryEntry;
import it.unimi.dsi.fastutil.longs.LongOpenHashBigSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.apache.commons.lang3.ArrayUtils;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Predicate;
import java.util.function.Supplier;

public class Predicates {

    public static final Component COILS = Component.translatable("gtceu.structure.issue.subject.coils");
    public static final Component FILTERS = Component.translatable("gtceu.structure.issue.subject.filters");

    public static StructureCellPredicate controller(MachineDefinition definition) {
        return new ControllerPredicate(definition);
    }

    public static StructureCellPredicate blocks(Block... blocks) {
        if (blocks.length == 0) return any();
        if (blocks.length == 1 && blocks[0] == Blocks.AIR) return air();
        return new StructureCellPredicate(PredicateBlocks.of(blocks));
    }

    public static StructureCellPredicate blocks(MetaMachineBlock... blocks) {
        if (blocks.length == 0) return any();
        return new StructureCellPredicate(
                PredicateBlocks.of(Arrays.stream(blocks).toArray(Block[]::new)));
    }

    public static StructureCellPredicate blockDirection(Block block, RelativeDirection... directions) {
        var predicate = new StructureCellPredicate(PredicateDirections.of(block, directions));
        predicate.direction = s -> {
            if (s.controller == null) return directions[0].equivalentGlobal;
            var controller = s.controller.self();
            return directions[0].getRelative(controller.getFrontFacing(), controller.getUpwardsFacing(), controller.isFlipped());
        };
        return predicate;
    }

    public static StructureCellPredicate blockTag(TagKey<Block> tag) {
        return new StructureCellPredicate(PredicateBlockTag.of(tag));
    }

    public static StructureCellPredicate fluids(Fluid fluid) {
        return new StructureCellPredicate(PredicateFluids.of(fluid));
    }

    public static StructureCellPredicate custom(Predicate<MultiblockState> predicate, Supplier<BlockInfo> blockInfo, @Nullable Supplier<Block[]> candidates) {
        return new StructureCellPredicate(predicate, blockInfo, candidates);
    }

    public static StructureCellPredicate any() {
        return new StructureCellPredicate(SimplePredicate.ANY);
    }

    public static StructureCellPredicate air() {
        return new StructureCellPredicate(SimplePredicate.AIR);
    }

    public static StructureCellPredicate abilities(PartAbility... abilities) {
        if (PredicateAbilities.collect(abilities, new PartAbility[0]).length == 0) return any();
        return new StructureCellPredicate(PredicateAbilities.of(abilities));
    }

    public static StructureCellPredicate ability(PartAbility ability, int... tiers) {
        return blocks((tiers.length == 0 ? ability.getAllBlocks() : ability.getBlocks(tiers)).toArray(Block[]::new));
    }

    /**
     * Matches ordinary utility parts without a count limit and machine control parts with a shared global maximum of
     * one. Callers that combine this predicate more than once must reuse the same predicate instance so the machine
     * control limit remains global.
     */
    public static StructureCellPredicate utilityAbilities() {
        var machineControls = new ReferenceOpenHashSet<>(PartAbility.MACHINE_CONTROL.getAllBlocks());
        var utilities = PartAbility.UTILITY.getAllBlocks().stream()
                .filter(block -> !machineControls.contains(block))
                .toArray(Block[]::new);
        var utilityPredicate = utilities.length == 0 ? new StructureCellPredicate() :
                blocks(utilities).setPreviewCount(0);
        if (machineControls.isEmpty()) {
            return utilityPredicate;
        }
        return utilityPredicate.or(blocks(machineControls.toArray(Block[]::new))
                .setMaxGlobalLimited(1).setPreviewCount(0));
    }

    public static StructureCellPredicate autoAbilities(GTRecipeType... recipeType) {
        return autoAbilities(recipeType, true, true, true, true, true, true);
    }

    public static StructureCellPredicate autoAbilities(GTRecipeType[] recipeType,
                                                       boolean checkEnergyIn,
                                                       boolean checkEnergyOut,
                                                       boolean checkItemIn,
                                                       boolean checkItemOut,
                                                       boolean checkFluidIn,
                                                       boolean checkFluidOut) {
        StructureCellPredicate predicate = new StructureCellPredicate();

        if (checkEnergyIn) {
            for (var type : recipeType) {
                if (type.getMaxInputs(EURecipeInfo.INSTANCE) > 0) {
                    predicate = predicate.or(abilities(PartAbility.INPUT_ENERGY).setMinGlobalLimited(1)
                            .setMaxGlobalLimited(2).setPreviewCount(1));
                    break;
                }
            }
        }
        if (checkEnergyOut) {
            for (var type : recipeType) {
                if (type.getMaxOutputs(EURecipeInfo.INSTANCE) > 0) {
                    predicate = predicate.or(abilities(PartAbility.OUTPUT_ENERGY).setMinGlobalLimited(1)
                            .setMaxGlobalLimited(2).setPreviewCount(1));
                    break;
                }
            }
        }
        if (checkItemIn) {
            for (var type : recipeType) {
                if (type.getMaxInputs(ItemRecipeInfo.INSTANCE) > 0) {
                    predicate = predicate.or(abilities(PartAbility.IMPORT_ITEMS).setPreviewCount(1));
                    break;
                }
            }
        }
        if (checkItemOut) {
            for (var type : recipeType) {
                if (type.getMaxOutputs(ItemRecipeInfo.INSTANCE) > 0) {
                    predicate = predicate.or(abilities(PartAbility.EXPORT_ITEMS).setPreviewCount(1));
                    break;
                }
            }
        }
        if (checkFluidIn) {
            for (var type : recipeType) {
                if (type.getMaxInputs(FluidRecipeInfo.INSTANCE) > 0) {
                    predicate = predicate.or(abilities(PartAbility.IMPORT_FLUIDS).setPreviewCount(1));
                    break;
                }
            }
        }
        if (checkFluidOut) {
            for (var type : recipeType) {
                if (type.getMaxOutputs(FluidRecipeInfo.INSTANCE) > 0) {
                    predicate = predicate.or(abilities(PartAbility.EXPORT_FLUIDS).setPreviewCount(1));
                    break;
                }
            }
        }
        return predicate;
    }

    public static StructureCellPredicate autoAbilities(boolean checkMaintenance, boolean checkMuffler,
                                                       boolean checkParallel) {
        StructureCellPredicate predicate = new StructureCellPredicate();
        if (checkMaintenance) {
            predicate = predicate.or(abilities(PartAbility.MAINTENANCE)
                    .setMinGlobalLimited(ConfigHolder.INSTANCE.machines.enableMaintenance ? 1 : 0)
                    .setMaxGlobalLimited(1));
        }
        if (checkMuffler) {
            predicate = predicate.or(abilities(PartAbility.MUFFLER).setMinGlobalLimited(1).setMaxGlobalLimited(1));
        }
        if (checkParallel) {
            predicate = predicate.or(abilities(PartAbility.PARALLEL_HATCH).setMaxGlobalLimited(1).setPreviewCount(1));
        }
        return predicate;
    }

    public static StructureCellPredicate heatingCoils() {
        return new StructureCellPredicate(blockWorldState -> {
            var blockState = blockWorldState.getBlockState();
            for (Map.Entry<ICoilType, Supplier<CoilBlock>> entry : GTCEuAPI.HEATING_COILS.entrySet()) {
                if (blockState.is(entry.getValue().get())) {
                    var stats = entry.getKey();
                    var currentCoil = blockWorldState.getMatchContext().getOrPut(DataKey.COIL_TYPE, stats);
                    if (!currentCoil.equals(stats)) {
                        blockWorldState.setIssue(StructureIssue.mixed(COILS));
                        return false;
                    }
                    return true;
                }
            }
            return false;
        }, () -> BlockInfo.fromBlockState(GTBlocks.COIL_CUPRONICKEL.getDefaultState()), () -> GTCEuAPI.HEATING_COILS.entrySet().stream()
                // sort to make autogenerated jei previews not pick random coils each game load
                .sorted(Comparator.comparingInt(value -> value.getKey().getTier()))
                .map(coil -> coil.getValue().get())
                .toArray(Block[]::new))
                .addTooltips(Component.translatable("gtceu.multiblock.pattern.error.coils"));
    }

    public static StructureCellPredicate cleanroomFilters() {
        return new StructureCellPredicate(blockWorldState -> {
            var blockState = blockWorldState.getBlockState();
            for (var entry : GTCEuAPI.CLEANROOM_FILTERS.entrySet()) {
                if (blockState.is(entry.getValue().get())) {
                    var stats = entry.getKey();
                    var orPut = blockWorldState.getMatchContext().getOrPut(DataKey.FILTER_TYPE, stats);
                    if (!orPut.equals(stats)) {
                        blockWorldState.setIssue(StructureIssue.mixed(FILTERS));
                        return false;
                    }
                    return true;
                }
            }
            return false;
        }, () -> BlockInfo.fromBlockState(GTBlocks.FILTER_CASING.getDefaultState()), () -> GTCEuAPI.CLEANROOM_FILTERS.values().stream()
                .map(Supplier::get)
                .toArray(Block[]::new))
                .addTooltips(Component.translatable("gtceu.multiblock.pattern.error.filters"));
    }

    public static StructureCellPredicate powerSubstationBatteries() {
        return new StructureCellPredicate(blockWorldState -> {
            BlockState state = blockWorldState.getBlockState();
            for (Map.Entry<IBatteryData, Supplier<BatteryBlock>> entry : GTCEuAPI.PSS_BATTERIES.entrySet()) {
                if (state.is(entry.getValue().get())) {
                    IBatteryData battery = entry.getKey();
                    // Allow unfilled batteries in the structure, but do not add them to match context.
                    // This lets you use empty batteries as "filler slots" for convenience if desired.
                    if (battery.getTier() != -1 && battery.getCapacity() > 0) {
                        var map = blockWorldState.getMatchContext().getOrCreate(DataKey.BATTERY_DATA, Reference2IntOpenHashMap::new);
                        map.addTo(battery, 1);
                    }
                    return true;
                }
            }
            return false;
        }, () -> BlockInfo.fromBlockState(GTBlocks.BATTERY_LAPOTRONIC_EV.getDefaultState()), () -> GTCEuAPI.PSS_BATTERIES.entrySet().stream()
                .sorted(Comparator.comparingInt(entry -> entry.getKey().getTier()))
                .map(entry -> entry.getValue().get())
                .toArray(Block[]::new))
                .addTooltips(Component.translatable("gtceu.multiblock.pattern.error.batteries"));
    }

    public static StructureCellPredicate dataHatchPredicate(StructureCellPredicate def) {
        // Allow packs to use data hatches in place of a grate.
        if (ConfigHolder.INSTANCE.machines.enableResearch) {
            return abilities(PartAbility.DATA_ACCESS, PartAbility.OPTICAL_DATA_RECEPTION)
                    .setExactLimit(1)
                    .or(def);
        }
        return def;
    }

    /**
     * Use this predicate for Frames in your Multiblock. Allows for Framed Pipes as well as normal Frame blocks.
     */
    public static StructureCellPredicate frames(Material... frameMaterials) {
        var frameBlocks = Arrays.stream(frameMaterials)
                .map(m -> GTMaterialBlocks.MATERIAL_BLOCKS.get(TagPrefix.frameGt, m))
                .filter(Objects::nonNull)
                .filter(RegistryEntry::isPresent)
                .map(RegistryEntry::get)
                .toArray(Block[]::new);
        return blocks(frameBlocks)
                .or(new StructureCellPredicate(blockWorldState -> {
                    BlockEntity tileEntity = blockWorldState.getTileEntity();
                    if (!(tileEntity instanceof PipeBlockEntity<?, ?> pipeNode)) {
                        return false;
                    }
                    return ArrayUtils.contains(frameMaterials, pipeNode.getFrameMaterial());
                }, () -> BlockInfo.fromBlockState(GTMaterialBlocks.MATERIAL_BLOCKS.get(TagPrefix.frameGt, frameMaterials[0]).getDefaultState()), () -> Arrays.stream(frameMaterials)
                        .map(m -> GTMaterialBlocks.MATERIAL_BLOCKS.get(TagPrefix.frameGt, m))
                        .filter(Objects::nonNull).filter(RegistryEntry::isPresent).map(RegistryEntry::get)
                        .toArray(Block[]::new)));
    }

    public static class DataKey {

        public static final DataComponentKey<LongSet> ACTIVE_BLOCKS = DataComponentKey.create("ActiveBlocks", DataComponentKey.longSetBuilder(LongOpenHashBigSet::new));
        public static final DataComponentKey<LongSet> RENDER_MASK = DataComponentKey.create("RenderMask", DataComponentKey.longSetBuilder(LongOpenHashBigSet::new));
        public static final DataComponentKey<ICoilType> COIL_TYPE = DataComponentKey.createNoCodec("CoilType");
        public static final DataComponentKey<Integer> FILTER_TYPE = DataComponentKey.createNoCodec("FilterType");
        public static final DataComponentKey<Reference2IntOpenHashMap<IBatteryData>> BATTERY_DATA = DataComponentKey.create("BatteryData", DataComponentKey.reference2IntMapBuilder(Reference2IntOpenHashMap::new));
    }
}
