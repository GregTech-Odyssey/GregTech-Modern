package com.gregtechceu.gtceu.common;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTCEuAPI;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.addon.AddonFinder;
import com.gregtechceu.gtceu.api.addon.IGTAddon;
import com.gregtechceu.gtceu.api.capability.forge.GTForgeCapability;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconType;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.data.worldgen.WorldGenLayers;
import com.gregtechceu.gtceu.api.data.worldgen.generator.IndicatorGenerators;
import com.gregtechceu.gtceu.api.data.worldgen.generator.VeinGenerators;
import com.gregtechceu.gtceu.api.gui.factory.CoverUIFactory;
import com.gregtechceu.gtceu.api.gui.factory.GTUIEditorFactory;
import com.gregtechceu.gtceu.api.gui.factory.MachineSubWindowFactory;
import com.gregtechceu.gtceu.api.gui.factory.MachineUIFactory;
import com.gregtechceu.gtceu.api.misc.virtualregistry.entries.VirtualItemStorage;
import com.gregtechceu.gtceu.api.misc.virtualregistry.entries.VirtualRedstone;
import com.gregtechceu.gtceu.api.misc.virtualregistry.entries.VirtualTank;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeDefinition;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidContainerIngredient;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.api.tooltip.TipContents;
import com.gregtechceu.gtceu.api.transfer.key.KeyCodecs;
import com.gregtechceu.gtceu.common.data.*;
import com.gregtechceu.gtceu.common.data.machines.GTMachineUtils;
import com.gregtechceu.gtceu.common.data.materials.GTFoods;
import com.gregtechceu.gtceu.common.item.tool.rotation.CustomBlockRotations;
import com.gregtechceu.gtceu.common.machine.multiblock.electric.FusionReactorMachine;
import com.gregtechceu.gtceu.common.machine.owner.MachineOwner;
import com.gregtechceu.gtceu.common.network.GTNetwork;
import com.gregtechceu.gtceu.common.registry.GTRegistration;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.data.GregTechDatagen;
import com.gregtechceu.gtceu.data.loot.ChestGenHooks;
import com.gregtechceu.gtceu.data.loot.DungeonLootLoader;
import com.gregtechceu.gtceu.data.pack.GTDynamicDataPack;
import com.gregtechceu.gtceu.data.pack.GTDynamicResourcePack;
import com.gregtechceu.gtceu.data.pack.GTPackSource;
import com.gregtechceu.gtceu.data.recipe.GTCraftingComponents;
import com.gregtechceu.gtceu.datasynclib.DataStickData;
import com.gregtechceu.gtceu.datasynclib.GTDataFixer;
import com.gregtechceu.gtceu.datasynclib.TagSerializableAccess;
import com.gregtechceu.gtceu.datasynclib.TagSerializableArrayAccess;
import com.gregtechceu.gtceu.datasynclib.WailaDisplaySyncData;
import com.gregtechceu.gtceu.forge.AlloyBlastPropertyAddition;
import com.gregtechceu.gtceu.forge.ForgeCommonEventListener;
import com.gregtechceu.gtceu.integration.map.WaypointManager;
import com.gregtechceu.gtceu.integration.map.team.TeamProspectingService;
import com.gregtechceu.gtceu.utils.input.KeyBind;

import com.lowdragmc.lowdraglib.gui.factory.UIFactory;
import com.lowdragmc.lowdraglib.syncdata.ITagSerializable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.RegisterEvent;

import com.gto.datasynclib.DataSyncCodec;
import com.gto.datasynclib.FieldDefinitionStorage;
import com.gto.datasynclib.util.ComponentStreamCodecs;
import com.gto.datasynclib.util.EnumUtil;

public class CommonProxy {

    public CommonProxy() {
        // used for forge events (ClientProxy + CommonProxy)
        IEventBus eventBus = FMLJavaModLoadingContext.get().getModEventBus();
        eventBus.register(this);
        GTRegistration.REGISTRATE.registerEventListeners(eventBus);
        initDataSync();
        ConfigHolder.init();
        GTCEuAPI.initializeHighTier();
        if (GTCEu.isDev()) {
            ConfigHolder.INSTANCE.recipes.generateLowQualityGems = true;
            ConfigHolder.INSTANCE.compat.energy.enableFEConverters = true;
        }

        GTValueProviderTypes.init(eventBus);
        GTRegistries.init(eventBus);
        GTFeatures.init(eventBus);
        GTCommandArguments.init(eventBus);
        GTMobEffects.init(eventBus);
        GTParticleTypes.init(eventBus);
        ForgeCommonEventListener.init();
        init();
    }

    public static void init() {
        GTCEu.LOGGER.info("GTCEu common proxy init!");
        GTNetwork.init();
        UIFactory.register(MachineUIFactory.INSTANCE);
        UIFactory.register(CoverUIFactory.INSTANCE);
        UIFactory.register(MachineSubWindowFactory.INSTANCE);
        UIFactory.register(GTUIEditorFactory.INSTANCE);
        GTPlacerTypes.init();
        GTRecipeDataKeys.init();
        GTRecipeInfos.init();
        GTToolTiers.init();
        GTElements.init();
        MaterialIconSet.init();
        MaterialIconType.init();
        initMaterials();
        TagPrefix.init();
        GTSoundEntries.init();
        GTDamageTypes.init();
        GTCovers.init();
        GTFluids.init();
        GTCreativeModeTabs.init();
        GTBlocks.init();
        GTEntityTypes.init();
        GTBlockEntities.init();
        GTRecipeTypes.init();
        GTRecipeCategories.init();
        GTMachineUtils.init();
        GTMachines.init();

        GTFoods.init();
        GTItems.init();
        GTDimensionMarkers.init();
        WaypointManager.init();

        GregTechDatagen.init();

        WorldGenLayers.registerAll();
        VeinGenerators.registerAddonGenerators();
        IndicatorGenerators.registerAddonGenerators();

        GTFeatures.init();
        GTFeatures.register();
        CustomBlockRotations.init();
        KeyBind.init();
        MachineOwner.init();
        TeamProspectingService.init();
        GTTickTimeMonitors.init();

        FusionReactorMachine.registerFusionTier(GTValues.LuV, " (MKI)");
        FusionReactorMachine.registerFusionTier(GTValues.ZPM, " (MKII)");
        FusionReactorMachine.registerFusionTier(GTValues.UV, " (MKIII)");
    }

    private static void initMaterials() {
        var materials = GTRegistries.MATERIALS;
        GTCEu.LOGGER.info("Registering materials");
        materials.bindRegistrate(GTCEu.MOD_ID, GTRegistration.REGISTRATE);
        materials.open();
        GTMaterials.init();
        AddonFinder.getAddons().forEach(IGTAddon::registerMaterials);
        materials.close();
        AlloyBlastPropertyAddition.addAlloyBlastProperties();
        materials.lock();
    }

    @SubscribeEvent
    public void register(RegisterEvent event) {
        if (event.getRegistryKey().equals(BuiltInRegistries.LOOT_FUNCTION_TYPE.key()))
            ChestGenHooks.RandomWeightLootFunction.init();
    }

    @SubscribeEvent
    public void commonSetup(FMLCommonSetupEvent event) {
        GTCraftingComponents.init();
        GTRecipes.recipeAddition();
        GTRegistries.ORE_VEINS.unfreeze();
        GTOres.init();
        GTRegistries.ORE_VEINS.freeze();
        GTRegistries.BEDROCK_FLUID_DEFINITIONS.unfreeze();
        GTRegistries.BEDROCK_FLUID_DEFINITIONS.freeze();
        event.enqueueWork(() -> {
            CraftingHelper.register(FluidContainerIngredient.TYPE, FluidContainerIngredient.SERIALIZER);
        });
    }

    @SubscribeEvent
    public void registerCapabilities(RegisterCapabilitiesEvent event) {
        GTForgeCapability.register(event);
    }

    @SubscribeEvent
    public void registerPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() == PackType.CLIENT_RESOURCES) {
            event.addRepositorySource(new GTPackSource("gtceu:dynamic_assets",
                    event.getPackType(),
                    Pack.Position.BOTTOM,
                    GTDynamicResourcePack::new));
        } else if (event.getPackType() == PackType.SERVER_DATA) {
            long startTime = System.currentTimeMillis();
            GTRecipes.recipeRemoval();
            // Initialize dungeon loot additions
            DungeonLootLoader.init();
            GTTags.registryGTDynamicTags();
            GTCEu.LOGGER.info("GregTech Data loading took {}ms", System.currentTimeMillis() - startTime);

            event.addRepositorySource(new GTPackSource("gtceu:dynamic_data",
                    event.getPackType(),
                    Pack.Position.BOTTOM,
                    GTDynamicDataPack::new));
        }
    }

    private static void initDataSync() {
        DataStickData.init();
        WailaDisplaySyncData.init();
        GTDataFixer.registerCodecs();
        KeyCodecs.register();
        // TipContents 是 GTM 自己的内容类型，原版与库都不认识它；注册之后二进制组件编码才能把带角色的
        // 提示行写进网络包（存盘走原版 JSON，仍然不支持）
        ComponentStreamCodecs.register(TipContents.class, TipContents.STREAM_CODEC);
        DataSyncCodec.register(Material.class, Material.STREAM_CODEC, Material.DATA_CODEC);
        DataSyncCodec.register(GTRecipeType.class, GTRegistries.RECIPE_TYPES.streamCodec(), GTRegistries.RECIPE_TYPES.valueCodec());
        DataSyncCodec.register(GTRecipe.class, GTRecipe.STREAM_CODEC, GTRecipe.DATA_CODEC);
        DataSyncCodec.register(GTRecipeDefinition.class, GTRecipeDefinition.STREAM_CODEC, GTRecipeDefinition.DATA_CODEC);
        // the network half of these three is the disk bytes inline, so the version their codecs decode
        // with has to be stated: the version this data is written at
        DataSyncCodec.register(VirtualItemStorage.class, GTDataFixer.VERSION, VirtualItemStorage.DATA_CODEC);
        DataSyncCodec.register(VirtualTank.class, GTDataFixer.VERSION, VirtualTank.DATA_CODEC);
        DataSyncCodec.register(VirtualRedstone.class, GTDataFixer.VERSION, VirtualRedstone.DATA_CODEC);
        FieldDefinitionStorage.registerAccessInterfaceFactory(ITagSerializable.class, k -> TagSerializableAccess::new, 1000);
        FieldDefinitionStorage.registerAccessCustomFactory(c -> c.isArray() && !c.componentType().isPrimitive() && ITagSerializable.class.isAssignableFrom(c.componentType()), c -> TagSerializableArrayAccess::new, 2000);
        EnumUtil.addFixedEnum(t -> true);
    }
}
