package com.gregtechceu.gtceu.data.lang;

import com.gregtechceu.gtceu.common.data.GTBlocks;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraftforge.common.data.LanguageProvider;

import com.gto.registrate.providers.RegistrateLangProvider;
import org.jetbrains.annotations.NotNull;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class LangHandler {

    public static void init(RegistrateLangProvider provider) {
        BlockLang.init(provider);
        IntegrationLang.init(provider);
        ItemLang.init(provider);
        MachineLang.init(provider);
        ToolLang.init(provider);
        ConfigurationLang.init(provider);
        initIdleReasons(provider);

        provider.add("gtceu.gui.editor.tips.citation", "Number of citations");
        provider.add("gtceu.gui.editor.group.recipe_type", "cap");
        provider.add("ldlib.gui.editor.register.editor.gtceu.rtui", "RecipeType UI Project");
        provider.add("ldlib.gui.editor.register.editor.gtceu.mui", "Machine UI Project");
        provider.add("ldlib.gui.editor.register.editor.gtceu.template_tab", "templates");
        provider.add("ldlib.gui.editor.group.widget.gtm_container", "GTM Container Widgets");
        provider.add("ldlib.gui.editor.register.widget.container.gtm_item_slot", "GTM Item Slot");
        provider.add("ldlib.gui.editor.register.widget.container.gtm_fluid_slot", "GTM Fluid Slot");
        provider.add("ldlib.gui.editor.register.widget.container.gtm_phantom_item_slot", "GTM Phantom Item Slot");
        provider.add("ldlib.gui.editor.register.widget.container.gtm_phantom_fluid_slot", "GTM Phantom Fluid Slot");

        provider.add("curios.identifier.gtceu_magnet", "GTCEu Magnet");
        // capabilities
        provider.add("recipe.capability.eu.name", "GTCEu Energy");
        provider.add("recipe.capability.fluid.name", "Fluid");
        provider.add("recipe.capability.item.name", "Item");
        multiLang(provider, "gtceu.oc.tooltip", "Min: %s", "Left click to increase the OC",
                "Right click to decrease the OC", "Middle click to reset the OC",
                "Hold Shift to change by Perfect OC");

        provider.add("recipe.condition.thunder.tooltip", "Thunder Level: %d");
        provider.add("recipe.condition.rain.tooltip", "Rain Level: %d");
        provider.add("recipe.condition.dimension.tooltip", "Dimension: %s");
        provider.add("recipe.condition.dimension_marker.tooltip", "Dimension:");
        provider.add("recipe.condition.biome.tooltip", "Biome: %s");
        provider.add("recipe.condition.pos_y.tooltip", "Y Level: %d <= Y <= %d");
        provider.add("recipe.condition.steam_vent.tooltip", "Clean steam vent");
        provider.add("recipe.condition.rock_breaker.tooltip", "Fluid blocks around");
        provider.add("recipe.condition.adjacent_block.tooltip", "Blocks around");
        provider.add("recipe.condition.eu_to_start.tooltip", "EU to Start: %d%s");
        provider.add("recipe.condition.daytime.day.tooltip", "Requires day time to work");
        provider.add("recipe.condition.daytime.night.tooltip", "Requires night time to work");
        provider.add("recipe.condition.gamestage.unlocked_stage", "Unlocked at stage: %s");
        provider.add("recipe.condition.gamestage.locked_stage", "Locked at stage: %s");
        provider.add("recipe.condition.quest.completed.tooltip", "Requires %s completed");
        provider.add("recipe.condition.quest.not_completed.tooltip", "Requires %s not completed");

        provider.add("gtceu.io.import", "Import");
        provider.add("gtceu.io.export", "Export");
        provider.add("gtceu.io.both", "Both");
        provider.add("gtceu.io.none", "None");

        provider.add("gtceu.multiblock.page_switcher.io.import", "§2Inputs");
        provider.add("gtceu.multiblock.page_switcher.io.export", "§4Outputs");
        provider.add("gtceu.multiblock.page_switcher.io.both", "§5Combined Inputs + Outputs");

        provider.add("enchantment.disjunction", "Disjunction");

        provider.add("item.invalid.name", "Invalid item");
        provider.add("fluid.empty", "Empty");
        provider.add("gtceu.tooltip.hold_shift", "§7Hold SHIFT for more info");
        provider.add("gtceu.tooltip.hold_ctrl", "§7Hold CTRL for more info");
        provider.add("gtceu.tip.stat", "%s: %s");
        provider.add("gtceu.tip.stat.amperage_in", "Amperage IN");
        provider.add("gtceu.tip.stat.amperage_out", "Amperage OUT");
        provider.add("gtceu.tip.stat.efficiency", "Efficiency");
        provider.add("gtceu.tip.stat.storage_bytes", "Bytes Used");
        provider.add("gtceu.tip.stat.storage_types", "Types");
        provider.add("gtceu.tip.detail.hazard", "Exposure by the trigger above without matching protective gear causes this condition, which worsens over time");
        provider.add("gtceu.tip.detail.durability", "Using the tool consumes durability; it breaks when depleted");
        provider.add("gtceu.tip.stat.durability", "Durability");
        provider.add("gtceu.tip.unit.durability", "%s / %s");
        provider.add("gtceu.tip.stat.battery", "Battery");
        provider.add("gtceu.tip.unit.charge_none", "No battery");
        provider.add("gtceu.tip.stat.battery_capacity", "Battery Capacity");
        provider.add("gtceu.tip.stat.energy_transfer", "Transfer Power");
        provider.add("gtceu.tip.stat.charge", "Charge");
        provider.add("gtceu.tip.stat.mana", "Mana");
        provider.add("gtceu.tip.stat.energy_capacity", "Energy Capacity");
        provider.add("gtceu.tip.stat.fluid_capacity", "Fluid Capacity");
        provider.add("gtceu.tip.stat.item_slots", "Item Slots");
        provider.add("gtceu.tip.stat.parallel", "Max Parallel");
        provider.add("gtceu.tip.stat.pattern_slots", "Pattern Capacity");
        provider.add("gtceu.tip.stat.recipe_type", "Recipe Type");
        provider.add("gtceu.tip.stat.tier", "Tier");
        provider.add("gtceu.tip.stat.voltage_in", "Voltage IN");
        provider.add("gtceu.tip.stat.voltage_out", "Voltage OUT");
        provider.add("gtceu.tip.key_action", "%s: %s");
        provider.add("gtceu.tip.key.unbound", "Unbound");
        provider.add("gtceu.tip.key.conflict", "%s (conflict)");
        provider.add("gtceu.tip.toggle", "%s (%s)");
        provider.add("gtceu.tip.state.on", "On");
        provider.add("gtceu.tip.state.off", "Off");
        provider.add("gtceu.tip.unit.mb", "%s mB");
        provider.add("gtceu.tip.unit.percent", "%s%%");
        provider.add("gtceu.electric.voltage", "%sV (%s)");
        provider.add("gtceu.electric.voltage_value", "%sV");
        provider.add("gtceu.electric.amps", "%sA");
        provider.add("gtceu.electric.power", "%s EU/t");
        provider.add("gtceu.electric.flow", "%sA %s");
        provider.add("gtceu.electric.flow_usage", "%s / %sA %s");
        provider.add("gtceu.electric.energy", "%sA·h %s");
        provider.add("gtceu.electric.energy_exact", "%s EU");
        provider.add("gtceu.electric.energy_seconds", "%sA·s %s");
        provider.add("gtceu.electric.charge", "%s / %sA·h %s");
        provider.add("gtceu.electric.charge_exact", "%s / %s EU");
        provider.add("gtceu.electric.charge_seconds", "%s / %sA·s %s");
        provider.add("gtceu.electric.amp_seconds", "%sA·s");
        provider.add("gtceu.electric.amps_per_second", "%sA/s");
        provider.add("gtceu.electric.loss", "%s EU/t per amp per block (%s%% per block at rated voltage)");
        provider.add("gtceu.tooltip.fluid_pipe_hold_shift", "§7Hold SHIFT to show Fluid Containment Info");
        provider.add("gtceu.tooltip.tool_fluid_hold_shift",
                "§7Hold SHIFT to show Fluid Containment and Tool Info");
        provider.add("metaitem.generic.fluid_container.tooltip", "%d/%dL %s");
        provider.add("metaitem.generic.electric_item.stored", "%d/%d EU (%s)");
        provider.add("metaitem.electric.discharge_mode.enabled", "§eDischarge Mode Enabled");
        provider.add("metaitem.electric.discharge_mode.disabled", "§eDischarge Mode Disabled");
        provider.add("metaitem.electric.discharge_mode.tooltip", "Use while sneaking to toggle discharge mode");
        provider.add("metaitem.dust.tooltip.purify", "Right click a Cauldron to get clean Dust");
        provider.add("metaitem.crushed.tooltip.purify", "Right click a Cauldron to get Purified Ore");
        provider.add("metaitem.int_circuit.configuration", "Configuration: %d");

        provider.add("metaitem.machine_configuration.mode", "§aConfiguration Mode:§r %s");
        provider.add("gtceu.mode.fluid", "§9Fluid§r");
        provider.add("gtceu.mode.item", "§6Item§r");
        provider.add("gtceu.mode.both", "§dBoth (Fluid And Item)§r");

        provider.add("command.gtceu.medical_condition.get", "Player %s has these medical conditions:");
        provider.add("command.gtceu.medical_condition.get.empty", "Player %s has no medical conditions.");
        provider.add("command.gtceu.medical_condition.get.element", "Condition %s§r: %s minutes %s seconds");
        provider.add("command.gtceu.medical_condition.get.element.permanent",
                "Condition %s§r: %s minutes %s seconds (permanent)");
        provider.add("command.gtceu.dump_data.success", "Dumped %s resources from registry %s to %s");
        provider.add("command.gtceu.place_vein.failure", "Failed to place vein %s at position %s");
        provider.add("command.gtceu.place_vein.success", "Placed vein %s at position %s");
        provider.add("command.gtceu.share_prospection_data.notification", "%s is sharing prospecting data with you!");

        provider.add("gtceu.medical_condition.description", "§l§cHAZARDOUS §7Hold Shift to show details");
        provider.add("gtceu.medical_condition.description_shift", "§l§cHAZARDOUS:");
        provider.add("gtceu.medical_condition.chemical_burns", "§5Chemical burns");
        provider.add("gtceu.medical_condition.poison", "§2Poisonous");
        provider.add("gtceu.medical_condition.weak_poison", "§aWeakly poisonous");
        provider.add("gtceu.medical_condition.irritant", "§6Irritant");
        provider.add("gtceu.medical_condition.nausea", "§3Nauseating");
        provider.add("gtceu.medical_condition.carcinogen", "§eCarcinogenic");
        provider.add("gtceu.medical_condition.asbestosis", "§dAsbestosis");
        provider.add("gtceu.medical_condition.arsenicosis", "§bArsenicosis");
        provider.add("gtceu.medical_condition.silicosis", "§1Silicosis");
        provider.add("gtceu.medical_condition.berylliosis", "§5Berylliosis");
        provider.add("gtceu.medical_condition.methanol_poisoning", "§6Methanol Poisoning");
        provider.add("gtceu.medical_condition.carbon_monoxide_poisoning", "§7Carbon Monoxide Poisoning");
        provider.add("gtceu.medical_condition.none", "§2Not Dangerous");
        provider.add("gtceu.hazard_trigger.description", "Caused by:");
        provider.add("gtceu.hazard_trigger.protection.description", "Protects from:");
        provider.add("gtceu.hazard_trigger.inhalation", "Inhalation");
        provider.add("gtceu.hazard_trigger.any", "Any contact");

        provider.add("gtceu.hazard_trigger.skin_contact", "Skin contact");
        provider.add("gtceu.hazard_trigger.none", "Nothing");
        provider.add("gtceu.medical_condition.antidote.description", "§aAntidote §7Hold Shift to show details");
        provider.add("gtceu.medical_condition.antidote.description_shift", "§aCures these conditions:");
        provider.add("gtceu.medical_condition.antidote.description.effect_removed",
                "Removes %s%% of the condition's maximum progression");
        provider.add("gtceu.medical_condition.antidote.description.effect_removed.all",
                "Removes the condition entirely");

        provider.add("gtceu.multiblock.dimension", "§eDimensions: §r%sx%sx%s");

        provider.add("item.gtceu.tool.replace_tool_head", "Craft with a new Tool Head to replace it");
        provider.add("item.gtceu.tool.usable_as", "§8Usable as: §f%s");
        provider.add("item.gtceu.tool.behavior.silk_ice", "§bIce Cutter: §fSilk Harvests Ice");
        provider.add("item.gtceu.tool.behavior.strip_log", "§5Artisan: §fStrips Logs");
        provider.add("item.gtceu.tool.behavior.scrape", "§bPolisher: §fRemoves Oxidation");
        provider.add("item.gtceu.tool.behavior.remove_wax", "§6Cleaner: §fRemoves Wax");
        provider.add("item.gtceu.tool.behavior.shield_disable", "§cBrute: §fDisables Shields");
        provider.add("item.gtceu.tool.behavior.relocate_mining", "§2Magnetic: §fRelocates Mined Blocks and Mob Drops");
        provider.add("gtceu.key.tool_setting", "Tool Setting");
        provider.add("item.gtceu.tool.tooltip.features", "Features");
        provider.add("item.gtceu.tool.tooltip.settings", "Tool Settings");
        provider.add("item.gtceu.tool.setting.value", "%s: %s");
        provider.add("item.gtceu.tool.setting.adjust", "Adjust %s");
        provider.add("item.gtceu.tool.setting.switch", "Switch adjusted setting");
        provider.add("item.gtceu.tool.setting.open", "Open tool settings");
        provider.add("item.gtceu.tool.setting.shift_key", "Shift + %s");
        provider.add("item.gtceu.tool.setting.sneak_air", "Shift + Right-click Air");
        provider.add("item.gtceu.tool.setting.selected", "Key Adjusts");
        provider.add("item.gtceu.tool.setting.selected.detail", "The setting changed by the tool setting key; Shift + key cycles through settings");
        provider.add("item.gtceu.tool.setting.aoe", "Mining Area");
        provider.add("item.gtceu.tool.setting.aoe.detail", "Width × height × depth mined around the targeted block; sneaking mines a single block");
        provider.add("item.gtceu.tool.setting.aoe.value", "%s×%s×%s");
        provider.add("item.gtceu.tool.aoe.columns.detail", "Blocks mined horizontally, centered on the targeted block");
        provider.add("item.gtceu.tool.aoe.rows.detail", "Blocks mined vertically, centered on the targeted block");
        provider.add("item.gtceu.tool.aoe.layers.detail", "Layers mined inward from the targeted face");
        provider.add("item.gtceu.tool.setting.wrench_mode", "Output Side Mode");
        provider.add("item.gtceu.tool.setting.wrench_mode.detail", "Right-clicking a machine side makes it the auto-output side for the chosen kind (items, fluids or both); sneak + right-click sets the front instead");
        provider.add("item.gtceu.tool.behavior.entity_damage", "Deals %2$s extra damage to %1$s");
        provider.add("item.gtceu.tool.behavior.block_rotation.detail", "Right-click non-GT blocks (logs, pistons, hoppers, etc.) to change their facing; GT machines handle facing and output sides themselves");
        provider.add("item.gtceu.tool.behavior.shield_disable.detail", "Hitting a target that is blocking briefly disables its shield");
        provider.add("item.gtceu.tool.behavior.crop_harvesting.detail", "Right-click mature crops to harvest and replant them, using one seed from the drops; harvests the whole area when an area is set");
        provider.add("item.gtceu.tool.behavior.silk_ice.detail", "Ice blocks drop themselves instead of melting into water");
        provider.add("item.gtceu.tool.behavior.plunger.detail", "Sneak + right-click a machine or tank to remove and void 1000 mB of fluid per click");
        provider.add("item.gtceu.tool.behavior.rail_rotation.detail", "Right-click a rail to change its direction");
        provider.add("item.gtceu.tool.behavior.relocate_mining.detail", "Drops from mined blocks go straight into the inventory; they fall to the ground when it is full");
        provider.add("item.gtceu.tool.behavior.grass_path.detail", "Right-click grass and similar blocks to make dirt paths; also puts out campfires; with an area set, every block in it is converted and costs durability");
        provider.add("item.gtceu.tool.behavior.ground_tilling.detail", "Right-click dirt or grass to till it into farmland; with an area set, every block in it is tilled and costs durability");
        provider.add("item.gtceu.tool.behavior.strip_log.detail", "Right-click logs or wood to strip them");
        provider.add("item.gtceu.tool.behavior.scrape.detail", "Right-click oxidized copper blocks to remove one stage of oxidation");
        provider.add("item.gtceu.tool.behavior.remove_wax.detail", "Right-click waxed copper blocks to remove the wax");
        provider.add("item.gtceu.tool.behavior.ground_tilling", "§eFarmer: §fTills Ground");
        provider.add("item.gtceu.tool.behavior.grass_path", "§eLandscaper: §fCreates Grass Paths");
        provider.add("item.gtceu.tool.behavior.rail_rotation", "§eRailroad Engineer: §fRotates Rails");
        provider.add("item.gtceu.tool.behavior.crop_harvesting", "§aHarvester: §fHarvests Crops");
        provider.add("item.gtceu.tool.behavior.plunger", "§9Plumber: §fDrains Fluids");
        provider.add("item.gtceu.tool.behavior.block_rotation", "§2Mechanic: §fRotates Blocks");
        provider.add("item.gtceu.tool.hammer.tooltip", "§8Crushes Blocks when harvesting them");
        multilineLang(provider, "item.gtceu.tool.mallet.tooltip",
                "§8Sneak to Pause Machine After Current Recipe.\n§8Stops/Starts Machines");
        provider.add("item.gtceu.tool.wrench.tooltip", "§8Hold left click to dismantle Machines");
        provider.add("item.gtceu.tool.crowbar.tooltip", "§8Dismounts Covers");
        provider.add("item.gtceu.tool.screwdriver.tooltip", "§8Adjusts Covers and Machines");
        provider.add("item.gtceu.tool.butchery_knife.tooltip", "§8Has a slow Attack Rate");
        provider.add("item.gtceu.tool.scythe.tooltip", "§8Because a Scythe doesn't make Sense");
        provider.add("item.gtceu.tool.mining_hammer.tooltip",
                "§8Mines a large area at once (unless you're crouching)");
        provider.add("item.gtceu.tool.spade.tooltip", "§8Mines a large area at once (unless you're crouching)");
        provider.add("item.gtceu.tool.buzzsaw.tooltip", "§8Not suitable for harvesting Blocks");
        provider.add("item.gtceu.tool.lv_screwdriver.tooltip", "§8Adjusts Covers and Machines");
        provider.add("item.gtceu.tool.plunger.tooltip", "§8Removes Fluids from Machines");
        provider.add("item.gtceu.tool.tooltip.damage_per_craft", "Each craft costs %s durability");
        provider.add("item.gtceu.tool.tooltip.energy_per_use", "Each use costs %s");
        provider.add("item.gtceu.tool.tooltip.charged_durability_saving", "While charged, %s%% of uses cost no durability");
        provider.add("item.gtceu.tool.tooltip.attack_damage", "%s §cAttack Damage");
        provider.add("item.gtceu.tool.tooltip.attack_speed", "%s §9Attack Speed");
        provider.add("item.gtceu.tool.tooltip.mining_speed", "%s §dMining Speed");
        provider.add("item.gtceu.tool.tooltip.harvest_level", "§eHarvest Level %s");
        provider.add("item.gtceu.tool.tooltip.harvest_level_extra", "§eHarvest Level %s §f(%s§f)");
        multiLang(provider, "item.gtceu.tool.harvest_level", "§8Wood", "§7Stone", "§aIron", "§bDiamond",
                "§dNetherite",
                "§9Duranium", "§cNeutronium");
        provider.add("item.gtceu.tool.tooltip.repair_material", "§8Repair with: §f§a%s");
        provider.add("item.gtceu.tool.aoe.rows", "Rows");
        provider.add("item.gtceu.tool.aoe.columns", "Columns");
        provider.add("item.gtceu.tool.aoe.layers", "Layers");

        provider.add("item.gtceu.turbine_rotor.tooltip", "Turbine Rotors for your power station");
        provider.add("metaitem.clipboard.tooltip",
                "Can be written on (without any writing Instrument). Right-click on Wall to place, and Shift-Right-Click to remove");
        provider.add("metaitem.behavior.mode_switch.tooltip", "Use while sneaking to switch mode");
        provider.add("metaitem.behavior.mode_switch.mode_switched", "§eMode Set to: %s");
        provider.add("metaitem.behavior.mode_switch.current_mode", "Mode: %s");
        provider.add("metaitem.tool.tooltip.primary_material", "§fMaterial: §e%s");
        provider.add("metaitem.tool.tooltip.durability", "§fDurability: §a%d / %d");
        provider.add("metaitem.tool.tooltip.rotor.total_efficiency", "Turbine Efficiency: %s");
        provider.add("metaitem.tool.tooltip.rotor.total_power", "Turbine Power: %s");
        provider.add("metaitem.tool.tooltip.rotor.efficiency", "Turbine Efficiency: §9%d%%");
        provider.add("metaitem.tool.tooltip.rotor.power", "Turbine Power: §9%d%%");
        provider.add("item.gtceu.ulv_voltage_coil.tooltip", "Primitive Coil");
        provider.add("item.gtceu.lv_voltage_coil.tooltip", "Basic Coil");
        provider.add("item.gtceu.mv_voltage_coil.tooltip", "Good Coil");
        provider.add("item.gtceu.hv_voltage_coil.tooltip", "Advanced Coil");
        provider.add("item.gtceu.ev_voltage_coil.tooltip", "Extreme Coil");
        provider.add("item.gtceu.iv_voltage_coil.tooltip", "Elite Coil");
        provider.add("item.gtceu.luv_voltage_coil.tooltip", "Master Coil");
        provider.add("item.gtceu.zpm_voltage_coil.tooltip", "Super Coil");
        provider.add("item.gtceu.uv_voltage_coil.tooltip", "Ultimate Coil");
        provider.add("item.gtceu.uhv_voltage_coil.tooltip", "Ultra Coil");
        provider.add("item.gtceu.uev_voltage_coil.tooltip", "Unreal Coil");
        provider.add("item.gtceu.uiv_voltage_coil.tooltip", "Insane Coil");
        provider.add("item.gtceu.uxv_voltage_coil.tooltip", "Epic Coil");
        provider.add("item.gtceu.opv_voltage_coil.tooltip", "Legendary Coil");
        provider.add("item.gtceu.max_voltage_coil.tooltip", "Maximum Coil");
        provider.add("metaitem.liquid_fuel_jetpack.tooltip", "Uses Combustion Generator Fuels for Thrust");
        provider.add("metaarmor.nms.boosted_jump.enabled", "NanoMuscle™ Suite: Jump Boost Enabled");
        provider.add("metaarmor.nms.boosted_jump.disabled", "NanoMuscle™ Suite: Jump Boost Disabled");
        provider.add("metaarmor.jetpack.flight.enable", "Jetpack: Flight Enabled");
        provider.add("metaarmor.jetpack.flight.disable", "Jetpack: Flight Disabled");
        provider.add("metaarmor.jetpack.hover.enable", "Jetpack: Hover Mode Enabled");
        provider.add("metaarmor.jetpack.hover.disable", "Jetpack: Hover Mode Disabled");
        provider.add("metaarmor.jetpack.emergency_hover.enable", "Jetpack: Emergency Hover Enabled");
        provider.add("metaarmor.jetpack.emergency_hover.disable", "Jetpack: Emergency Hover Disabled");
        provider.add("metaarmor.jetpack.emergency_hover_mode", "Emergency Hover Mode Enabled!");
        provider.add("metaarmor.nms.share.enable", "NanoMuscle™ Suite: Charging Enabled");
        provider.add("metaarmor.nms.share.disable", "NanoMuscle™ Suite: Charging Disabled");
        provider.add("metaarmor.nms.share.error", "NanoMuscle™ Suite: §cNot enough power for charging!");
        provider.add("metaarmor.qts.share.enable", "QuarkTech™ Suite: Charging Enabled");
        provider.add("metaarmor.qts.share.disable", "QuarkTech™ Suite: Charging Disabled");
        provider.add("metaarmor.qts.share.error", "QuarkTech™ Suite: §cNot enough power for charging!");
        provider.add("metaarmor.message.nightvision.enabled", "§bNightVision: §aOn");
        provider.add("metaarmor.message.nightvision.disabled", "§bNightVision: §cOff");
        provider.add("metaarmor.tooltip.stepassist", "Provides Step-Assist");
        provider.add("metaarmor.tooltip.speed", "Increases Running Speed");
        provider.add("metaarmor.tooltip.jump", "Increases Jump Height and Distance");
        provider.add("metaarmor.tooltip.falldamage", "Nullifies Fall Damage");
        provider.add("metaarmor.tooltip.potions", "Nullifies Harmful Effects");
        provider.add("metaarmor.tooltip.burning", "Nullifies Burning");
        provider.add("metaarmor.tooltip.freezing", "Prevents Freezing");
        provider.add("metaarmor.tooltip.breath", "Replenishes Underwater Breath Bar");
        provider.add("metaarmor.tooltip.autoeat", "Replenishes Food Bar by Using Food from Inventory");
        provider.add("metaarmor.tooltip.gto_no_nightvision", "Modified by GTO: Does not provide Night Vision");
        provider.add("metaarmor.gto.hint.shift", "Hold Shift for details");
        provider.add("metaarmor.gto.section.protection", "Protection");
        provider.add("metaarmor.gto.section.space", "Space");
        provider.add("metaarmor.gto.protection.piece", "This piece: armor %s · toughness %s · knockback resistance %s");
        provider.add("metaarmor.gto.protection.set", "Full set: armor %s · toughness %s · knockback resistance %s");
        provider.add("metaarmor.gto.state.piece", "Piece passive");
        provider.add("metaarmor.gto.state.set", "Set passive");
        provider.add("metaarmor.gto.state.need_set", "Requires full set");
        provider.add("metaarmor.gto.state.no_energy", "Insufficient energy");
        provider.add("metaarmor.gto.state.oxygen_active", "Supplying");
        provider.add("metaarmor.gto.state.oxygen_ready", "Available");
        provider.add("metaarmor.gto.state.oxygen_empty", "No oxygen");
        provider.add("metaarmor.gto.reason.no_energy", "insufficient energy");
        provider.add("metaarmor.gto.cost.oxygen", "%s mB oxygen per second");
        provider.add("metaarmor.gto.feature.ppe", "Hazard protection");
        provider.add("metaarmor.gto.feature.freeze_immune", "Freeze immunity");
        provider.add("metaarmor.gto.feature.space_protection", "Space protection");
        provider.add("metaarmor.gto.feature.underwater_breath", "Oxygen breathing");
        provider.add("metaarmor.gto.detail.ppe", "Effective when every slot a hazard requires holds protective gear");
        provider.add("metaarmor.gto.detail.boosted_jump", "%s per jump");
        provider.add("metaarmor.gto.detail.jetpack", "Flight and hover use %s; horizontal speed scales with the leggings speed boost");
        provider.add("metaarmor.gto.detail.emergency_hover", "Turns on hover when falling into the void or into a lethal fall");
        provider.add("metaarmor.gto.detail.charge_items", "Charges electric items in the inventory and armor slots using the energy transferred; Shift + right-click also toggles");
        provider.add("metaarmor.gto.detail.no_nightvision", "No night vision; toggle it with the player keybind");
        provider.add("metaarmor.gto.detail.space_protection", "Requires NanoMuscle or QuarkTech pieces in all four slots and oxygen in this chestplate; immune to vacuum, acid rain and extreme temperatures");
        provider.add("metaarmor.gto.detail.underwater_breath", "Consumes stored oxygen to restore breath underwater");
        provider.add("metaarmor.gto.name.jetpack", "Jetpack flight");
        provider.add("metaarmor.gto.name.hover", "Hover");
        provider.add("metaarmor.gto.name.emergency_hover", "Emergency hover");
        provider.add("metaarmor.gto.name.charge_items", "Inventory charging");
        provider.add("metaarmor.gto.name.boosted_jump", "Boosted jump");
        provider.add("metaarmor.gto.toggle.on", "enabled");
        provider.add("metaarmor.gto.toggle.off", "disabled");
        provider.add("metaarmor.gto.toggle.on_ineffective", "enabled, but inactive due to %s");
        provider.add("metaarmor.gto.toggle.emergency_triggered", "Emergency hover triggered; flight and hover enabled");
        provider.add("metaarmor.gto.name.speed_boost", "Speed multiplier");
        provider.add("metaarmor.gto.toggle.speed_ineffective", "%s×, but inactive due to %s");
        provider.add("metaarmor.gto.separator", " / ");
        provider.add("metaarmor.gto.section.gaia", "Gaia Guardian");
        provider.add("metaarmor.gto.name.life_boost", "Life boost");
        provider.add("metaarmor.gto.name.step_assist", "Step assist");
        provider.add("metaarmor.gto.detail.life_boost", "Max health: +%s per piece, +%s for the full set; %s");
        provider.add("metaarmor.gto.detail.timed_cleanse", "%s per effect level");
        provider.add("metaarmor.gto.detail.regen", "1 health every 4/3 s, %s per point");
        provider.add("metaarmor.gto.detail.mech_assist", "%s per hit; also works on the Gaia Guardian");
        provider.add("metaarmor.gto.detail.gaia_inventory", "%s per summon");
        provider.add("metaarmor.gto.detail.gaia_disarm", "%s while active");
        provider.add("metaarmor.gto.detail.gaia_mine", "%s per trigger, paid by any worn tier II+ piece");
        provider.add("metaarmor.gto.gaia.no_energy", "insufficient energy; cannot break the summoning restriction");
        provider.add("metaarmor.gto.section.weapon", "Weapon");
        provider.add("metaarmor.gto.name.energy_blade", "Energy blade");
        provider.add("metaarmor.gto.detail.energy_blade_drain", "Uses %s only while held in the main hand");
        provider.add("metaarmor.gto.shift_use", "Shift + Right Click");
        provider.add("metaarmor.gto.saber.health_percent", "Bonus damage: %s of the target's max health");
        provider.add("metaarmor.gto.saber.range", "Reach %s blocks");
        provider.add("metaarmor.gto.detail.energy_blade", "On: %s damage, %s-block reach, bonus %s of the target's max health; off: %s damage");
        provider.add("metaarmor.gto.section.abilities", "Abilities");
        provider.add("metaarmor.gto.section.controls", "Controls");
        provider.add("metaarmor.gto.no_energy", "Low energy: powered abilities are paused");
        provider.add("metaarmor.gto.protection", "Armor %s · Toughness %s · Knockback resistance %s");
        provider.add("metaarmor.gto.protection.unpowered", "Unpowered: armor %s · toughness %s · knockback resistance %s");
        provider.add("metaarmor.gto.protection.powered", "Powered: armor %s · toughness %s · knockback resistance %s");
        provider.add("metaarmor.gto.protection.set_unpowered", "Full set unpowered: armor %s · toughness %s · knockback resistance %s");
        provider.add("metaarmor.gto.protection.set_powered", "Full set powered: armor %s · toughness %s · knockback resistance %s");
        provider.add("metaarmor.gto.protection.set_effect", "Full set: hits below 20 deal %s of their damage; %s of armor piercing is resisted");
        provider.add("metaarmor.gto.ability.damage_drain", "Absorbs hits with stored energy");
        provider.add("metaarmor.gto.detail.damage_drain", "%s per point of damage");
        provider.add("metaarmor.gto.ability.environment", "Blocks environmental damage");
        provider.add("metaarmor.gto.detail.environment", "Falls, lightning, wall impacts, anvils, fire, drowning, freezing, suffocation, cramming, starvation and cacti; %s per point of damage");
        provider.add("metaarmor.gto.ability.hazard", "Full set: protects against chemical and radiation hazards");
        provider.add("metaarmor.gto.detail.hazard", "Works when every slot the hazard requires is protected; radiation requires all four slots");
        provider.add("metaarmor.gto.ability.step_assist", "Steps up one-block ledges");
        provider.add("metaarmor.gto.ability.breath", "Refills air underwater");
        provider.add("metaarmor.gto.ability.auto_eat", "Eats food from the inventory when hungry");
        provider.add("metaarmor.gto.detail.per_use", "%s per use");
        provider.add("metaarmor.gto.detail.auto_eat_pace", "At most once per second, paused while Saturation is active");
        provider.add("metaarmor.gto.detail.auto_eat_choice", "Only food whose actual restoration does not overflow, unrestricted at hunger %s or below");
        provider.add("metaarmor.gto.ability.cleanse", "Removes poison, wither and similar effects at once");
        provider.add("metaarmor.gto.detail.cleanse", "Per level (A·s): poison %s, wither %s, nausea %s, mining fatigue %s, slowness %s, bad luck %s");
        provider.add("metaarmor.gto.ability.timed_cleanse", "Clears all harmful effects every 2 s");
        provider.add("metaarmor.gto.ability.fire_freeze_immune", "Immune to burning and freezing");
        provider.add("metaarmor.gto.ability.regen", "Slowly heals when hurt");
        provider.add("metaarmor.gto.ability.mech_assist", "Bare-hand melee damage +%s");
        provider.add("metaarmor.gto.ability.gaia_inventory", "Passes the Gaia Guardian III item check");
        provider.add("metaarmor.gto.ability.gaia_disarm", "Cannot be removed by the Gaia Guardian III disarm");
        provider.add("metaarmor.gto.ability.gaia_mine", "Disarm mines no longer knock out the main-hand item");
        provider.add("metaarmor.gto.detail.speed_boost", "Levels %s×, %s per level; drained only while moving and also applies to flight");
        provider.add("metaarmor.gto.value.multiplier", "%s×");
        provider.add("metaarmor.gto.saber.damage_speed", "Attack damage %s · Attack speed %s");
        provider.add("metaarmor.hud.status.enabled", "§aON");
        provider.add("metaarmor.hud.status.disabled", "§cOFF");
        provider.add("metaarmor.hud.energy_lvl", "Energy Level: %s");
        provider.add("metaarmor.hud.engine_enabled", "Engine Enabled: %s");
        provider.add("metaarmor.hud.fuel_lvl", "Fuel Level: %s");
        provider.add("metaarmor.hud.hover_mode", "Hover Mode: %s");
        provider.add("metaarmor.hud.emergency_hover_mode", "Emergency Hover: %s");
        provider.add("mataarmor.hud.supply_mode", "Supply Mode: %s");
        provider.add("metaarmor.hud.gravi_engine", "GraviEngine: %s");
        provider.add("metaarmor.energy_share.error", "Energy Supply: §cNot enough power for gadgets charging!");
        provider.add("metaarmor.energy_share.enable", "Energy Supply: Gadgets charging enabled");
        provider.add("metaarmor.energy_share.disable", "Energy Supply: Gadgets charging disabled");
        provider.add("metaarmor.energy_share.tooltip", "Supply mode: %s");
        provider.add("metaarmor.energy_share.tooltip.guide",
                "To change mode shift-right click when holding item");
        provider.add("metaitem.record.sus.tooltip", "§7Leonz - Among Us Drip");
        provider.add("item.gtceu.nan_certificate.tooltip", "Challenge Accepted!");
        provider.add("item.gtceu.blacklight.tooltip", "Long-Wave §dUltraviolet§7 light source");
        provider.add("gui.widget.incrementButton.default_tooltip",
                "Hold Shift, Ctrl or both to change the amount");
        provider.add("gui.widget.recipeProgressWidget.default_tooltip", "Show Recipes");
        multilineLang(provider, "gtceu.recipe_memory_widget.tooltip",
                "§7Left click to automatically input this recipe into the crafting grid\n§7Shift click to lock/unlock this recipe");
        provider.add("cover.filter.blacklist.disabled", "Whitelist");
        provider.add("cover.filter.blacklist.enabled", "Blacklist");
        provider.add("cover.tag_filter.title", "Tag Filter");
        multilineLang(provider, "cover.tag_filter.info",
                """
                        §bAccepts complex expressions
                        §6a & b§r = AND
                        §6a | b§r = OR
                        §6a ^ b§r = XOR
                        §6!a§r = NOT
                        §6(a)§r for grouping
                        §6*§r for wildcard
                        §6$§r for untagged
                        §bTags come in the form 'namespace:tag/subtype'.
                        The 'forge:' namespace is assumed if one isn't provided.
                        §bExample: §6*dusts/gold | (gtceu:circuits & !*lv)
                        This matches all gold dusts or all circuits except LV ones""");
        provider.add("cover.tag_filter.test_slot.info",
                "Insert a item to test if it matches the filter expression");
        provider.add("cover.tag_filter.matches", "Item matches");
        provider.add("cover.tag_filter.matches_not", "Item does not match");
        provider.add("cover.tag_filter.tag_entry.tooltip",
                "Left-click to add the tag to the filter; right-click to copy it");
        provider.add("cover.fluid_filter.title", "Fluid Filter");
        multilineLang(provider, "cover.fluid_filter.config_amount",
                "Scroll wheel up increases amount, down decreases.\nShift[§6x10§r],Ctrl[§ex100§r],Shift+Ctrl[§ax1000§r]\nRight click increases amount, left click decreases.\nHold shift to double/halve.\nMiddle click to clear");
        provider.add("cover.fluid_filter.mode.filter_fill", "Filter Fill");
        provider.add("cover.fluid_filter.mode.filter_drain", "Filter Drain");
        provider.add("cover.fluid_filter.mode.filter_both", "Filter Fill & Drain");
        provider.add("cover.item_filter.title", "Item Filter");
        provider.add("cover.storage.title", "Storage Cover");
        provider.add("cover.filter.mode.filter_insert", "Filter Insert");
        provider.add("cover.filter.mode.filter_extract", "Filter Extract");
        provider.add("cover.filter.mode.filter_both", "Filter Insert/Extract");
        provider.add("cover.item_filter.ignore_damage.enabled", "Ignore Damage");
        provider.add("cover.item_filter.ignore_damage.disabled", "Respect Damage");
        provider.add("cover.item_filter.ignore_nbt.enabled", "Ignore NBT");
        provider.add("cover.item_filter.ignore_nbt.disabled", "Respect NBT");
        provider.add("cover.nbt_filter.strict.enabled", "Exact NBT");
        provider.add("cover.nbt_filter.strict.disabled", "Contains NBT");
        provider.add("cover.nbt_filter.slot.tooltip", "Put an item here to copy its NBT");
        multilineLang(provider, "cover.id_filter.info",
                "§bFilter by registry id§r: separate entries with commas / spaces, multiple allowed.\nMod id only (§6minecraft§r) matches the whole mod; §6minecraft:iron§r matches ids starting with it; without a colon the path prefix works too (§6iron§r).");
        provider.add("cover.durability_filter.min", "Min Durability %");
        provider.add("cover.durability_filter.max", "Max Durability %");
        provider.add("cover.durability_filter.reverse.enabled", "Outside Range");
        provider.add("cover.durability_filter.reverse.disabled", "Inside Range");
        provider.add("cover.durability_filter.info", "Matches by remaining durability in percent (0~100). Items without durability never match; turn the switch on to match outside the range.");
        provider.add("cover.voiding.voiding_mode.void_any", "Void Matching");
        provider.add("cover.voiding.voiding_mode.void_overflow", "Void Overflow");
        multilineLang(provider, "cover.voiding.voiding_mode.description",
                "§eVoid Matching§r will void anything matching the filter. \n§eVoid Overflow§r will void anything matching the filter, up to the specified amount.");
        provider.add("cover.fluid.voiding.title", "Fluid Voiding Settings");
        provider.add("cover.fluid.voiding.advanced.title", "Advanced Fluid Voiding Settings");
        provider.add("cover.item.voiding.title", "Item Voiding Settings");
        provider.add("cover.item.voiding.advanced.title", "Advanced Item Voiding Settings");
        provider.add("cover.voiding.label.disabled", "Disabled");
        provider.add("cover.voiding.label.enabled", "Enabled");
        provider.add("cover.voiding.tooltip.fluid",
                "§cWARNING!§7 Setting this to \"Enabled\" means that fluids WILL be voided.");
        provider.add("cover.voiding.tooltip.item",
                "§cWARNING!§7 Setting this to \"Enabled\" means that items WILL be voided.");
        provider.add("cover.voiding.message.disabled", "Voiding Cover Disabled");
        provider.add("cover.voiding.message.enabled", "Voiding Cover Enabled");
        provider.add("cover.item_smart_filter.title", "Smart Item Filter");
        provider.add("cover.item_smart_filter.filtering_mode.electrolyzer", "Electrolyzer");
        provider.add("cover.item_smart_filter.filtering_mode.centrifuge", "Centrifuge");
        provider.add("cover.item_smart_filter.filtering_mode.sifter", "Sifter");
        multilineLang(provider, "cover.item_smart_filter.filtering_mode.description",
                "Select Machine this Smart Filter will use for filtering.\nIt will automatically pick right portions of items for robotic arm.");
        provider.add("cover.conveyor.title", "Conveyor Cover Settings (%s)");
        provider.add("cover.conveyor.transfer_rate", "§7items/sec");
        provider.add("cover.conveyor.mode", "Mode: %s");
        provider.add("cover.conveyor.mode.export", "Mode: Export");
        provider.add("cover.conveyor.mode.import", "Mode: Import");
        multilineLang(provider, "cover.conveyor.distribution.round_robin_global",
                "Distribution Mode: §bRound Robin\n§7Splits items equally across connected inventories");
        multilineLang(provider, "cover.conveyor.distribution.round_robin_prio",
                "Distribution Mode: §bRound Robin with Priority\n§7Tries to split items across connected inventories and considers higher priorities first.\n§7Restrictive item pipes lower the priority of a path.");
        multilineLang(provider, "cover.conveyor.distribution.insert_first",
                "Distribution Mode: §bPriority\n§7Will insert into the first inventory with the highest priority it can find.\n§7Restrictive item pipes lower the priority of a path.");
        multilineLang(provider, "cover.universal.manual_import_export.mode.disabled",
                "Manual I/O: §bDisabled\n§7Items / Fluids will only move as specified by the cover and its filter.");
        multilineLang(provider, "cover.universal.manual_import_export.mode.filtered",
                "Manual I/O: §bFiltered\n§7Items / Fluids can be extracted and inserted independently of the cover mode, as long as its filter matches (if any)");
        multilineLang(provider, "cover.universal.manual_import_export.mode.unfiltered",
                "Manual I/O: §bUnfiltered\n§7Items / Fluids can be moved independently of the cover mode. The filter only applies to what is inserted or extracted by this cover itself.");
        multilineLang(provider, "cover.universal.manual_import_export.mode.description",
                "§eDisabled§r - Items/fluids will only move as specified by the cover and its filter. \n§eAllow Filtered§r - Items/fluids can be extracted and inserted independently of the cover mode, as long as its filter matches (if any). \n§eAllow Unfiltered§r - Items/fluids can be moved independently of the cover mode. Filter applies to the items inserted or extracted by this cover");
        provider.add("cover.conveyor.item_filter.title", "Item Filter");
        multiLang(provider, "cover.conveyor.tag.title", "Tag Name",
                "(use * for wildcard)");
        provider.add("cover.robotic_arm.title", "Robotic Arm Settings (%s)");
        provider.add("cover.robotic_arm.transfer_mode.transfer_any", "Transfer Any");
        provider.add("cover.robotic_arm.transfer_mode.transfer_exact", "Supply Exact");
        provider.add("cover.robotic_arm.transfer_mode.keep_exact", "Keep Exact");
        multilineLang(provider, "cover.robotic_arm.transfer_mode.description",
                "§eTransfer Any§r - in this mode, cover will transfer as many items matching its filter as possible.\n§eSupply Exact§r - in this mode, cover will supply items in portions specified in item filter slots (or variable under this button for tag filter). If amount of items is less than portion size, items won't be moved.\n§eKeep Exact§r - in this mode, cover will keep specified amount of items in the destination inventory, supplying additional amount of items if required.\n§7Tip: left/right click on filter slots to change item amount,  use shift clicking to change amount faster.");
        provider.add("cover.pump.title", "Pump Cover Settings (%s)");
        provider.add("cover.pump.transfer_rate", "%s");
        provider.add("cover.pump.mode.export", "Mode: Export");
        provider.add("cover.pump.mode.import", "Mode: Import");
        provider.add("cover.pump.fluid_filter.title", "Fluid Filter");
        provider.add("cover.bucket.mode.bucket", "B");
        provider.add("cover.bucket.mode.milli_bucket", "mB");
        provider.add("cover.fluid_regulator.title", "Fluid Regulator Settings (%s)");
        multilineLang(provider, "cover.fluid_regulator.transfer_mode.description",
                "§eTransfer Any§r - in this mode, cover will transfer as many fluids matching its filter as possible.\n§eSupply Exact§r - in this mode, cover will supply fluids in portions specified in the window underneath this button. If amount of fluids is less than portion size, fluids won't be moved.\n§eKeep Exact§r - in this mode, cover will keep specified amount of fluids in the destination inventory, supplying additional amount of fluids if required.\n§7Tip: shift click will multiply increase/decrease amounts by 10 and ctrl click will multiply by 100.");
        provider.add("cover.fluid_regulator.supply_exact", "Supply Exact: %s");
        provider.add("cover.fluid_regulator.keep_exact", "Keep Exact: %s");
        provider.add("cover.machine_controller.inverted", "Inverted");
        provider.add("cover.machine_controller.mode.machine", "Control Machine");
        provider.add("cover.machine_controller.mode.cover_up", "Control Cover (Top)");
        provider.add("cover.machine_controller.mode.cover_down", "Control Cover (Bottom)");
        provider.add("cover.machine_controller.mode.cover_south", "Control Cover (South)");
        provider.add("cover.machine_controller.mode.cover_north", "Control Cover (North)");
        provider.add("cover.machine_controller.mode.cover_east", "Control Cover (East)");
        provider.add("cover.machine_controller.mode.cover_west", "Control Cover (West)");
        provider.add("cover.machine_controller.mode.null", "Control Nothing");
        provider.add("cover.ender_item_link.title", "Ender Item Link");
        provider.add("cover.ender_redstone_link.title", "Ender Redstone Link");
        provider.add("cover.ender_fluid_link.title", "Ender Fluid Link");
        provider.add("cover.ender_fluid_link.iomode.enabled", "I/O Enabled");
        provider.add("cover.ender_fluid_link.iomode.disabled", "I/O Disabled");
        provider.add("cover.ender_fluid_link.tooltip.channel_description", "Set channel description with input text");
        provider.add("cover.ender_fluid_link.tooltip.channel_name", "Set channel name with input text");
        provider.add("cover.ender_fluid_link.tooltip.list_button", "Show channel list");
        provider.add("cover.ender_fluid_link.tooltip.clear_button", "Clear channel description");
        multilineLang(provider, "cover.ender_fluid_link.private.tooltip.disabled",
                "Switch to private tank mode\nPrivate mode uses the player who originally placed the cover");
        provider.add("cover.ender_fluid_link.private.tooltip.enabled", "Switch to public tank mode");
        multilineLang(provider, "cover.ender_fluid_link.incomplete_hex",
                "Inputted color is incomplete!\nIt will be applied once complete (all 8 hex digits)\nClosing the gui will lose edits!");
        provider.add("cover.detector_base.message_normal_state", "Monitoring Status: Normal");
        provider.add("cover.detector_base.message_inverted_state", "Monitoring Status: Inverted");

        provider.add("cover.advanced_fluid_detector.max", "Max Fluid (mB)");
        provider.add("cover.advanced_fluid_detector.min", "Min Fluid (mB)");

        provider.add("cover.advanced_item_detector.max", "Max Items");
        provider.add("cover.advanced_item_detector.min", "Min Items");
        provider.add("cover.shutter.message.enabled", "Closed shutter");
        provider.add("cover.shutter.message.disabled", "Opened shutter");

        replace(provider, "item.gtceu.bucket", "%s Bucket");

        replace(provider, "block.gtceu.oil_heavy", "Heavy Oil");
        replace(provider, "block.gtceu.oil_light", "Light Oil");
        replace(provider, "block.gtceu.oil_medium", "Raw Oil");

        replace(provider, GTBlocks.BATTERY_EMPTY_TIER_I.get().getDescriptionId(), "Empty Tier I Capacitor");
        replace(provider, GTBlocks.BATTERY_LAPOTRONIC_EV.get().getDescriptionId(), "EV Lapotronic Capacitor");
        replace(provider, GTBlocks.BATTERY_LAPOTRONIC_IV.get().getDescriptionId(), "IV Lapotronic Capacitor");
        replace(provider, GTBlocks.BATTERY_EMPTY_TIER_II.get().getDescriptionId(), "Empty Tier II Capacitor");
        replace(provider, GTBlocks.BATTERY_LAPOTRONIC_LuV.get().getDescriptionId(), "LuV Lapotronic Capacitor");
        replace(provider, GTBlocks.BATTERY_LAPOTRONIC_ZPM.get().getDescriptionId(), "ZPM Lapotronic Capacitor");
        replace(provider, GTBlocks.BATTERY_EMPTY_TIER_III.get().getDescriptionId(), "Empty Tier III Capacitor");
        replace(provider, GTBlocks.BATTERY_LAPOTRONIC_UV.get().getDescriptionId(), "UV Lapotronic Capacitor");
        replace(provider, GTBlocks.BATTERY_ULTIMATE_UHV.get().getDescriptionId(), "UHV Ultimate Capacitor");

        provider.add("item.netherrack_nether_quartz", "Nether Quartz Ore");
        provider.add("block.surface_rock", "%s Surface Rock");

        provider.add("item.gtceu.tiny_gunpowder_dust", "Tiny Pile of Gunpowder");
        provider.add("item.gtceu.small_gunpowder_dust", "Small Pile of Gunpowder");
        provider.add("item.gtceu.tiny_paper_dust", "Tiny Pile of Chad");
        provider.add("item.gtceu.small_paper_dust", "Small Pile of Chad");
        provider.add("item.gtceu.paper_dust", "Chad");
        provider.add("item.gtceu.tiny_rare_earth_dust", "Tiny Pile of Rare Earth");
        provider.add("item.gtceu.small_rare_earth_dust", "Small Pile of Rare Earth");
        provider.add("item.gtceu.rare_earth_dust", "Rare Earth");
        provider.add("item.gtceu.tiny_ash_dust", "Tiny Pile of Ashes");
        provider.add("item.gtceu.small_ash_dust", "Small Pile of Ashes");
        provider.add("item.gtceu.ash_dust", "Ashes");
        provider.add("item.gtceu.tiny_bone_dust", "Tiny Pile of Bone Meal");
        provider.add("item.gtceu.small_bone_dust", "Small Pile of Bone Meal");
        provider.add("item.gtceu.bone_dust", "Bone Meal");
        provider.add("item.gtceu.refined_cassiterite_sand_ore", "Refined Cassiterite Sand");
        provider.add("item.gtceu.purified_cassiterite_sand_ore", "Purified Cassiterite Sand");
        provider.add("item.gtceu.crushed_cassiterite_sand_ore", "Ground Cassiterite Sand");
        provider.add("item.gtceu.tiny_cassiterite_sand_dust", "Tiny Pile of Cassiterite Sand");
        provider.add("item.gtceu.small_cassiterite_sand_dust", "Small Pile of Cassiterite Sand");
        provider.add("item.gtceu.impure_cassiterite_sand_dust", "Impure Pile of Cassiterite Sand");
        provider.add("item.gtceu.pure_cassiterite_sand_dust", "Purified Pile of Cassiterite Sand");
        provider.add("item.gtceu.cassiterite_sand_dust", "Cassiterite Sand");
        provider.add("item.gtceu.tiny_dark_ash_dust", "Tiny Pile of Dark Ashes");
        provider.add("item.gtceu.small_dark_ash_dust", "Small Pile of Dark Ashes");
        provider.add("item.gtceu.dark_ash_dust", "Dark Ashes");
        provider.add("item.gtceu.tiny_ice_dust", "Tiny Pile of Crushed Ice");
        provider.add("item.gtceu.small_ice_dust", "Small Pile of Crushed Ice");
        provider.add("item.gtceu.ice_dust", "Crushed Ice");
        provider.add("item.gtceu.sugar_gem", "Sugar Cube");
        provider.add("item.gtceu.chipped_sugar_gem", "Small Sugar Cubes");
        provider.add("item.gtceu.flawed_sugar_gem", "Tiny Sugar Cube");
        provider.add("item.gtceu.tiny_rock_salt_dust", "Tiny Pile of Rock Salt");
        provider.add("item.gtceu.small_rock_salt_dust", "Small Pile of Rock Salt");
        provider.add("item.gtceu.impure_rock_salt_dust", "Impure Pile of Rock Salt");
        provider.add("item.gtceu.pure_rock_salt_dust", "Purified Pile of Rock Salt");
        provider.add("item.gtceu.rock_salt_dust", "Rock Salt");
        provider.add("item.gtceu.tiny_salt_dust", "Tiny Pile of Salt");
        provider.add("item.gtceu.small_salt_dust", "Small Pile of Salt");
        provider.add("item.gtceu.impure_salt_dust", "Impure Pile of Salt");
        provider.add("item.gtceu.pure_salt_dust", "Purified Pile of Salt");
        provider.add("item.gtceu.salt_dust", "Salt");
        provider.add("item.gtceu.tiny_wood_dust", "Tiny Pile of Wood Pulp");
        provider.add("item.gtceu.small_wood_dust", "Small Pile of Wood Pulp");
        provider.add("item.gtceu.wood_dust", "Wood Pulp");
        provider.add("item.gtceu.wood_plate", "Wood Plank");
        provider.add("item.gtceu.long_wood_rod", "Long Wood Stick");
        provider.add("item.gtceu.wood_bolt", "Short Wood Stick");
        provider.add("item.gtceu.tiny_treated_wood_dust", "Tiny Pile of Treated Wood Pulp");
        provider.add("item.gtceu.small_treated_wood_dust", "Small Pile of Treated Wood Pulp");
        provider.add("item.gtceu.treated_wood_dust", "Treated Wood Pulp");
        provider.add("item.gtceu.treated_wood_plate", "Treated Wood Plank");
        provider.add("item.gtceu.treated_wood_rod", "Treated Wood Stick");
        provider.add("item.gtceu.long_treated_wood_rod", "Long Treated Wood Stick");
        provider.add("item.gtceu.treated_wood_bolt", "Short Treated Wood Stick");
        provider.add("item.gtceu.glass_gem", "Glass Crystal");
        provider.add("item.gtceu.chipped_glass_gem", "Chipped Glass Crystal");
        provider.add("item.gtceu.flawed_glass_gem", "Flawed Glass Crystal");
        provider.add("item.gtceu.flawless_glass_gem", "Flawless Glass Crystal");
        provider.add("item.gtceu.exquisite_glass_gem", "Exquisite Glass Crystal");
        provider.add("item.gtceu.glass_plate", "Glass Pane");
        provider.add("item.gtceu.tiny_blaze_dust", "Tiny Pile of Blaze Powder");
        provider.add("item.gtceu.small_blaze_dust", "Small Pile of Blaze Powder");
        provider.add("item.gtceu.tiny_sugar_dust", "Tiny Pile of Sugar");
        provider.add("item.gtceu.small_sugar_dust", "Small Pile of Sugar");
        provider.add("item.gtceu.tiny_basaltic_mineral_sand_dust", "Tiny Pile of Basaltic Mineral Sand");
        provider.add("item.gtceu.small_basaltic_mineral_sand_dust", "Small Pile of Basaltic Mineral Sand");
        provider.add("item.gtceu.basaltic_mineral_sand_dust", "Basaltic Mineral Sand");
        provider.add("item.gtceu.tiny_granitic_mineral_sand_dust", "Tiny Pile of Granitic Mineral Sand");
        provider.add("item.gtceu.small_granitic_mineral_sand_dust", "Small Pile of Granitic Mineral Sand");
        provider.add("item.gtceu.granitic_mineral_sand_dust", "Granitic Mineral Sand");
        provider.add("item.gtceu.tiny_garnet_sand_dust", "Tiny Pile of Garnet Sand");
        provider.add("item.gtceu.small_garnet_sand_dust", "Small Pile of Garnet Sand");
        provider.add("item.gtceu.garnet_sand_dust", "Garnet Sand");
        provider.add("item.gtceu.tiny_quartz_sand_dust", "Tiny Pile of Quartz Sand");
        provider.add("item.gtceu.small_quartz_sand_dust", "Small Pile of Quartz Sand");
        provider.add("item.gtceu.quartz_sand_dust", "Quartz Sand");
        provider.add("item.gtceu.tiny_glauconite_sand_dust", "Tiny Pile of Glauconite Sand");
        provider.add("item.gtceu.small_glauconite_sand_dust", "Small Pile of Glauconite Sand");
        provider.add("item.gtceu.glauconite_sand_dust", "Glauconite Sand");
        provider.add("item.gtceu.refined_bentonite_ore", "Refined Bentonite");
        provider.add("item.gtceu.purified_bentonite_ore", "Purified Bentonite");
        provider.add("item.gtceu.crushed_bentonite_ore", "Ground Bentonite");
        provider.add("item.gtceu.tiny_bentonite_dust", "Tiny Pile of Bentonite");
        provider.add("item.gtceu.small_bentonite_dust", "Small Pile of Bentonite");
        provider.add("item.gtceu.impure_bentonite_dust", "Impure Pile of Bentonite");
        provider.add("item.gtceu.pure_bentonite_dust", "Purified Pile of Bentonite");
        provider.add("item.gtceu.bentonite_dust", "Bentonite");
        provider.add("item.gtceu.tiny_fullers_earth_dust", "Tiny Pile of Fullers Earth");
        provider.add("item.gtceu.small_fullers_earth_dust", "Small Pile of Fullers Earth");
        provider.add("item.gtceu.fullers_earth_dust", "Fullers Earth");
        provider.add("item.gtceu.refined_pitchblende_ore", "Refined Pitchblende");
        provider.add("item.gtceu.purified_pitchblende_ore", "Purified Pitchblende");
        provider.add("item.gtceu.crushed_pitchblende_ore", "Ground Pitchblende");
        provider.add("item.gtceu.tiny_pitchblende_dust", "Tiny Pile of Pitchblende");
        provider.add("item.gtceu.small_pitchblende_dust", "Small Pile of Pitchblende");
        provider.add("item.gtceu.impure_pitchblende_dust", "Impure Pile of Pitchblende");
        provider.add("item.gtceu.pure_pitchblende_dust", "Purified Pile of Pitchblende");
        provider.add("item.gtceu.pitchblende_dust", "Pitchblende");
        provider.add("item.gtceu.refined_talc_ore", "Refined Talc");
        provider.add("item.gtceu.purified_talc_ore", "Purified Talc");
        provider.add("item.gtceu.crushed_talc_ore_ore", "Ground Talc");
        provider.add("item.gtceu.tiny_talc_dust", "Tiny Pile of Talc");
        provider.add("item.gtceu.small_talc_dust", "Small Pile of Talc");
        provider.add("item.gtceu.impure_talc_dust", "Impure Pile of Talc");
        provider.add("item.gtceu.pure_talc_dust", "Purified Pile of Talc");
        provider.add("item.gtceu.talc_dust", "Talc");
        provider.add("item.gtceu.tiny_wheat_dust", "Tiny Pile of Flour");
        provider.add("item.gtceu.small_wheat_dust", "Small Pile of Flour");
        provider.add("item.gtceu.wheat_dust", "Flour");
        provider.add("item.gtceu.tiny_meat_dust", "Tiny Pile of Mince Meat");
        provider.add("item.gtceu.small_meat_dust", "Small Pile of Mince Meat");
        provider.add("item.gtceu.meat_dust", "Mince Meat");
        provider.add("item.gtceu.borosilicate_glass_ingot", "Borosilicate Glass Bar");
        provider.add("item.gtceu.fine_borosilicate_glass_wire", "Borosilicate Glass Fibers");
        provider.add("item.gtceu.tiny_platinum_group_sludge_dust", "Tiny Clump of Platinum Group Sludge");
        provider.add("item.gtceu.small_platinum_group_sludge_dust", "Small Clump of Platinum Group Sludge");
        provider.add("item.gtceu.platinum_group_sludge_dust", "Platinum Group Sludge");
        provider.add("item.gtceu.tiny_platinum_raw_dust", "Tiny Pile of Raw Platinum Powder");
        provider.add("item.gtceu.small_platinum_raw_dust", "Small Pile of Raw Platinum Powder");
        provider.add("item.gtceu.platinum_raw_dust", "Raw Platinum Powder");
        provider.add("item.gtceu.tiny_palladium_raw_dust", "Tiny Pile of Raw Palladium Powder");
        provider.add("item.gtceu.small_palladium_raw_dust", "Small Pile of Raw Palladium Powder");
        provider.add("item.gtceu.palladium_raw_dust", "Raw Palladium Powder");
        provider.add("item.gtceu.tiny_inert_metal_mixture_dust", "Tiny Pile of Inert Metal Mixture");
        provider.add("item.gtceu.small_inert_metal_mixture_dust", "Small Pile of Inert Metal Mixture");
        provider.add("item.gtceu.inert_metal_mixture_dust", "Inert Metal Mixture");
        provider.add("item.gtceu.tiny_rarest_metal_mixture_dust", "Tiny Pile of Rarest Metal Mixture");
        provider.add("item.gtceu.small_rarest_metal_mixture_dust", "Small Pile of Rarest Metal Mixture");
        provider.add("item.gtceu.rarest_metal_mixture_dust", "Rarest Metal Mixture");
        provider.add("item.gtceu.tiny_platinum_sludge_residue_dust", "Tiny Pile of Platinum Sludge Residue");
        provider.add("item.gtceu.small_platinum_sludge_residue_dust", "Small Pile of Platinum Sludge Residue");
        provider.add("item.gtceu.platinum_sludge_residue_dust", "Platinum Sludge Residue");
        provider.add("item.gtceu.tiny_iridium_metal_residue_dust", "Tiny Pile of Iridium Metal Residue");
        provider.add("item.gtceu.small_iridium_metal_residue_dust", "Small Pile of Iridium Metal Residue");
        provider.add("item.gtceu.iridium_metal_residue_dust", "Iridium Metal Residue");

        provider.add("behaviour.hoe", "Can till dirt");
        provider.add("behaviour.soft_hammer", "Activates and Deactivates Machines");
        provider.add("behaviour.soft_hammer.enabled", "Working Enabled");
        provider.add("behaviour.soft_hammer.disabled", "Working Disabled");
        provider.add("behaviour.soft_hammer.idle_after_cycle", "Pause machine after current cycle");
        provider.add("behaviour.lighter.tooltip.description", "Can light things on fire");
        provider.add("behaviour.lighter.tooltip.usage", "Shift-right click to open/close");
        provider.add("behaviour.lighter.fluid.tooltip", "Can light things on fire with Butane or Propane");
        provider.add("behaviour.lighter.uses", "Remaining uses: %d");
        provider.add("behavior.toggle_energy_consumer.tooltip", "Use to toggle mode");
        provider.add("behaviour.hammer", "Turns on and off Muffling for Machines (by hitting them)");
        provider.add("behaviour.wrench", "Rotates Blocks on Rightclick");
        provider.add("behaviour.boor.by", "by %s");
        provider.add("behaviour.paintspray.solvent.tooltip", "Can remove color from things");
        provider.add("behaviour.paintspray.white.tooltip", "Can paint things in White");
        provider.add("behaviour.paintspray.orange.tooltip", "Can paint things in Orange");
        provider.add("behaviour.paintspray.magenta.tooltip", "Can paint things in Magenta");
        provider.add("behaviour.paintspray.light_blue.tooltip", "Can paint things in Light Blue");
        provider.add("behaviour.paintspray.yellow.tooltip", "Can paint things in Yellow");
        provider.add("behaviour.paintspray.lime.tooltip", "Can paint things in Lime");
        provider.add("behaviour.paintspray.pink.tooltip", "Can paint things in Pink");
        provider.add("behaviour.paintspray.gray.tooltip", "Can paint things in Gray");
        provider.add("behaviour.paintspray.light_gray.tooltip", "Can paint things in Light Gray");
        provider.add("behaviour.paintspray.cyan.tooltip", "Can paint things in Cyan");
        provider.add("behaviour.paintspray.purple.tooltip", "Can paint things in Purple");
        provider.add("behaviour.paintspray.blue.tooltip", "Can paint things in Blue");
        provider.add("behaviour.paintspray.brown.tooltip", "Can paint things in Brown");
        provider.add("behaviour.paintspray.green.tooltip", "Can paint things in Green");
        provider.add("behaviour.paintspray.red.tooltip", "Can paint things in Red");
        provider.add("behaviour.paintspray.black.tooltip", "Can paint things in Black");
        provider.add("behaviour.paintspray.uses", "Remaining Uses: %d");
        provider.add("behaviour.infinite_spray_can.solvent", "Solvent");
        provider.add("behaviour.infinite_spray_can.solvent_hint", "Strip paint from blocks");
        provider.add("behaviour.infinite_spray_can.current_color", "Current color");
        provider.add("behaviour.prospecting", "Usable for Prospecting");
        provider.add("behaviour.memory_card.gto.section.copied", "Currently Copied Data");
        provider.add("behaviour.memory_card.gto.section.usage", "Usage");
        provider.add("behaviour.memory_card.gto.empty", "Card is empty");
        provider.add("behaviour.memory_card.gto.none", "None");
        provider.add("behaviour.memory_card.gto.not_recorded", "Not on source machine");
        provider.add("behaviour.memory_card.gto.on", "On");
        provider.add("behaviour.memory_card.gto.off", "Off");
        provider.add("behaviour.memory_card.gto.setting.output_side", "Output Side");
        provider.add("behaviour.memory_card.gto.setting.auto_output", "Auto Output");
        provider.add("behaviour.memory_card.gto.setting.input_from_output", "Input from Output Side");
        provider.add("behaviour.memory_card.gto.setting.muffled", "Muffled");
        provider.add("behaviour.memory_card.gto.usage.copy", "Sneak + Right-click a machine: copy its settings");
        provider.add("behaviour.memory_card.gto.usage.paste", "Right-click a machine: paste settings");
        provider.add("behaviour.memory_card.gto.usage.clear", "Sneak + Right-click the air: clear stored settings");
        provider.add("behaviour.memory_card.gto.details.relative", "Output sides are stored relative to the machine front; pasting onto a machine facing another way rotates them to the matching side");
        provider.add("behaviour.memory_card.gto.details.skip", "Item and fluid settings are stored separately; settings the target machine lacks are skipped");
        provider.add("behaviour.memory_card.gto.details.not_copied", "Not copied: covers, programmed circuit, machine facing");
        provider.add("behaviour.meta.machine.config.copy.tooltip", "§7Sneak + R-Click to copy machine configuration");
        provider.add("behaviour.meta.machine.config.paste.tooltip", "§7R-Click to paste machine configuration");
        provider.add("behaviour.setting.allow.input.from.output.tooltip", "%s input from output side is %s");
        provider.add("behaviour.setting.output.direction.tooltip", "%s output direction: %s");
        provider.add("behaviour.setting.item_auto_output.tooltip", "%s auto-output is %s");
        provider.add("behaviour.setting.muffled.tooltip", "Muffling %s");
        provider.add("item.toggle.advanced.info.tooltip", "§8<Sneak to view stored configuration>");
        provider.add("enchantment.damage.disjunction", "Disjunction");
        provider.add("enchantment.gtceu.disjunction.description",
                "Applies Weakness and Slowness to Ender-related mobs.");
        provider.add("enchantment.hard_hammer", "Hammering");
        provider.add("enchantment.gtceu.hard_hammer.description",
                "Breaks blocks as if they were mined with a GregTech Hammer.");
        provider.add("tile.gtceu.seal.name", "Sealed Block");
        provider.add("tile.gtceu.foam.name", "Foam");
        provider.add("tile.gtceu.reinforced_foam.name", "Reinforced Foam");
        provider.add("tile.gtceu.petrified_foam.name", "Petrified Foam");
        provider.add("tile.gtceu.reinforced_stone.name", "Reinforced Stone");
        provider.add("tile.gtceu.brittle_charcoal.name", "Brittle Charcoal");
        multilineLang(provider, "tile.gtceu.brittle_charcoal.tooltip",
                "Produced by the Charcoal Pile Igniter.\nMine this to get Charcoal.");
        provider.add("metaitem.prospector.mode.ores", "§aOre Prospection Mode§r");
        provider.add("metaitem.prospector.mode.fluid", "§bFluid Prospection Mode§r");
        provider.add("metaitem.prospector.mode.bedrock_ore", "§bBedrock Ore Prospection Mode§r");
        provider.add("metaitem.prospector.tooltip.radius", "Scans range in a %s Chunk Radius");
        provider.add("metaitem.prospector.tooltip.modes", "Available Modes");
        provider.add("behavior.prospector.not_enough_energy", "Not Enough Energy");
        provider.add("behavior.prospector.added_waypoint", "Created waypoint named %s!");
        provider.add("gtceu.prospector.ui.search", "Search");
        provider.add("gtceu.prospector.ui.dark_map", "Map: dark");
        provider.add("gtceu.prospector.ui.light_map", "Map: light");
        provider.add("gtceu.prospector.ui.help.filter", "Click a resource: show only it on the map; click again to show all");
        provider.add("gtceu.prospector.ui.out_of_range", "Outside this prospector's scan range");
        provider.add("gtceu.prospector.ui.help.waypoint", "Click a chunk: add a waypoint (requires a map mod)");
        provider.add("gtceu.prospector.ui.help.pick", "Left-click two points to set the mining range; right-click cancels the first point");
        provider.add("metaitem.tricorder_scanner.tooltip", "Tricorder");
        provider.add("metaitem.debug_scanner.tooltip", "Tricorder");
        provider.add("behavior.portable_scanner.bedrock_fluid.amount", "Fluid In Deposit: %s %s - %s%%");
        provider.add("behavior.portable_scanner.bedrock_fluid.amount_unknown", "Fluid In Deposit: %s%%");
        provider.add("behavior.portable_scanner.bedrock_fluid.nothing", "Fluid In Deposit: §6Nothing§r");
        provider.add("behavior.portable_scanner.environmental_hazard", "Environmental Hazard In Chunk: %s§r - %s ppm");
        provider.add("behavior.portable_scanner.environmental_hazard.nothing",
                "Environmental Hazard In Chunk: §6Nothing§r");
        provider.add("behavior.portable_scanner.local_hazard", "Local Hazard In Area: %s§r - %s ppm");
        provider.add("behavior.portable_scanner.local_hazard.nothing", "Local Hazard In Area: §6Nothing§r");
        provider.add("behavior.portable_scanner.block_hardness", "Hardness: %s Blast Resistance: %s");
        provider.add("behavior.portable_scanner.block_name", "Name: %s MetaData: %s");
        provider.add("behavior.portable_scanner.debug_cpu_load",
                "Average CPU load of ~%sns over %s ticks with worst time of %sns.");
        provider.add("behavior.portable_scanner.debug_cpu_load_seconds", "This is %s seconds.");
        provider.add("behavior.portable_scanner.debug_lag_count",
                "Caused %s Lag Spike Warnings (anything taking longer than %sms) on the Server.");
        provider.add("behavior.portable_scanner.debug_machine", "Meta-ID: %s");
        provider.add("behavior.portable_scanner.debug_machine_invalid", " invalid!");
        provider.add("behavior.portable_scanner.debug_machine_invalid_null=invalid! MetaTileEntity =",
                " null!");
        provider.add("behavior.portable_scanner.debug_machine_valid", " valid");
        provider.add("behavior.portable_scanner.divider", "=========================");
        provider.add("behavior.portable_scanner.energy_container_in", "Max IN: %s at %s");
        provider.add("behavior.portable_scanner.energy_container_out", "Max OUT: %s at %s");
        provider.add("behavior.portable_scanner.energy_container_storage", "Energy: %s");
        provider.add("behavior.portable_scanner.machine_disabled", "Disabled.");
        provider.add("behavior.portable_scanner.machine_front_facing", "Front Facing: %s");
        provider.add("behavior.portable_scanner.machine_ownership", "§2Machine Owner Type: %s§r");
        provider.add("behavior.portable_scanner.guild_name", "§2Guild Name: %s§r");
        provider.add("behavior.portable_scanner.team_name", "§2Team Name: %s§r");
        provider.add("behavior.portable_scanner.player_name", "§2Player Name: %s§r, §7Player Online: %s§r");
        provider.add("behavior.portable_scanner.machine_power_loss", "Shut down due to power loss.");
        provider.add("behavior.portable_scanner.machine_progress", "Progress/Load: %s / %s");
        provider.add("behavior.portable_scanner.machine_upwards_facing", "Upwards Facing: %s");
        provider.add("behavior.portable_scanner.muffled", "Muffled.");
        provider.add("behavior.portable_scanner.multiblock_maintenance", "Problems: %s");
        provider.add("behavior.portable_scanner.multiblock_parallel", "Multi Processing: %s");
        provider.add("behavior.portable_scanner.position", "----- X: %s Y: %s Z: %s D: %s -----");
        provider.add("behavior.portable_scanner.state", "%s: %s");
        provider.add("behavior.portable_scanner.tank", "Tank %s: %s mB / %s mB %s");
        provider.add("behavior.portable_scanner.tanks_empty", "All Tanks Empty");
        provider.add("behavior.portable_scanner.workable_progress", "Progress: %s s / %s s");
        provider.add("behavior.portable_scanner.mode.caption", "Display mode: %s");
        provider.add("behavior.portable_scanner.mode.show_all_info", "Show all info");
        provider.add("behavior.portable_scanner.mode.show_block_info", "Show block info");
        provider.add("behavior.portable_scanner.mode.show_machine_info", "Show machine info");
        provider.add("behavior.portable_scanner.mode.show_electrical_info", "Show electrical info");
        provider.add("behavior.portable_scanner.mode.show_recipe_info", "Show recipe info");
        provider.add("behavior.portable_scanner.mode.show_environmental_info", "Show environmental info");
        provider.add("behavior.item_magnet.enabled", "§aMagnetic Field Enabled");
        provider.add("behavior.item_magnet.disabled", "§cMagnetic Field Disabled");
        provider.add("behavior.data_item.assemblyline.title", "§nAssembly Line Construction Data:");
        provider.add("behavior.data_item.assemblyline.data", "- §a%s");

        provider.add("metaitem.terminal.tooltip", "Sharp tools make good work");
        provider.add("metaitem.terminal.tooltip.creative", "§bCreative Mode");
        provider.add("metaitem.terminal.tooltip.hardware", "§aHardware: %d");
        provider.add("metaitem.plugin.tooltips.1",
                "Plugins can be added to the screen for more functionality.");
        provider.add("metaitem.plugin.proxy.tooltips.1", "(Please adjust to proxy mode in the screen)");
        provider.add("metaitem.cover.digital.tooltip",
                "Connects machines over §fPower Cables§7 to the §fCentral Monitor§7 as §fCover§7.");

        provider.add("gtceu.machine.drum.enable_output", "Will drain Fluid to downward adjacent Tanks");
        provider.add("gtceu.machine.drum.disable_output", "Will not drain Fluid");
        provider.add("gtceu.machine.locked_safe.malfunctioning", "§cMalfunctioning!");
        provider.add("gtceu.machine.locked_safe.requirements", "§7Replacements required:");

        multilineLang(provider, "gtceu.machine.workbench.tooltip",
                "Better than Forestry\nHas Item Storage, Tool Storage, pulls from adjacent Inventories, and saves Recipes.");
        provider.add("gtceu.machine.workbench.tab.workbench", "Crafting");
        provider.add("gtceu.machine.workbench.tab.item_list", "Storage");
        multilineLang(provider, "gtceu.machine.workbench.storage_note",
                "(Available items from connected\ninventories usable for crafting)");
        provider.add("gtceu.item_list.item_stored", "§7Stored: %d");
        provider.add("gtceu.machine.workbench.tab.crafting", "Crafting");
        provider.add("gtceu.machine.workbench.tab.container", "Container");

        provider.add("gtceu.machine.parallel_hatch.display", "Adjust the maximum parallel of the multiblock");
        provider.add("gtceu.machine.basic.input_from_output_side.allow", "Allow Input from Output Side: ");
        provider.add("gtceu.machine.basic.input_from_output_side.disallow",
                "Disallow Input from Output Side: ");
        provider.add("gtceu.machine.muffle.on", "Sound Muffling: Enabled");
        provider.add("gtceu.machine.muffle.off", "Sound Muffling: Disabled");
        provider.add("gtceu.machine.perfect_oc", "Does not lose energy efficiency when overclocked.");
        provider.add("gtceu.machine.parallel_limit", "Can run up to §b%d§r§7 Recipes at once.");

        provider.add("gtceu.machine.multiblock.tank.tooltip",
                "Fill and drain through the controller or tank valves.");
        provider.add("gtceu.machine.tank_valve.tooltip",
                "Use to fill and drain multiblock tanks. Auto outputs when facing down.");

        provider.add("metaitem.cover.digital.mode.proxy.disabled", "Click to enable Proxy Mode");
        provider.add("metaitem.cover.digital.mode.proxy.enabled", "Proxy Mode enabled");
        provider.add("metaitem.cover.digital.mode.machine.disabled", "Click to enable Machine Mode");
        provider.add("metaitem.cover.digital.mode.machine.enabled", "Machine Mode enabled");
        provider.add("metaitem.cover.digital.mode.energy.disabled", "Click to enable Energy Mode");
        provider.add("metaitem.cover.digital.mode.energy.enabled", "Energy Mode enabled");
        provider.add("metaitem.cover.digital.mode.item.disabled", "Click to enable Item Mode");
        provider.add("metaitem.cover.digital.mode.item.enabled", "Item Mode enabled");
        provider.add("metaitem.cover.digital.mode.fluid.disabled", "Click to enable Fluid Mode");
        provider.add("metaitem.cover.digital.mode.fluid.enabled", "Fluid Mode enabled");

        provider.add("gtceu.part_sharing.disabled", "Multiblock Sharing §4Disabled");
        provider.add("gtceu.part_sharing.enabled", "Multiblock Sharing §aEnabled");
        provider.add("gtceu.universal.liters", "%s mB");
        provider.add("gtceu.universal.kiloliters", "%s B");
        provider.add("gtceu.universal.tooltip.voltage_in", "§aVoltage IN: §f%s");
        provider.add("gtceu.universal.tooltip.max_voltage_in", "§aMax Voltage IN: §f%s");
        provider.add("gtceu.universal.tooltip.voltage_out", "§aVoltage OUT: §f%s");
        provider.add("gtceu.universal.tooltip.max_voltage_out", "§aMax Voltage OUT: §f%s");
        provider.add("gtceu.universal.tooltip.voltage_in_out", "§aVoltage IN/OUT: §f%s");
        provider.add("gtceu.universal.tooltip.max_voltage_in_out", "§aMax Voltage IN/OUT: §f%s");
        provider.add("gtceu.universal.tooltip.amperage_in", "§eAmperage IN: §f%s");
        provider.add("gtceu.universal.tooltip.amperage_in_till", "§eAmperage IN up to: §f%s");
        provider.add("gtceu.universal.tooltip.amperage_out", "§eAmperage OUT: §f%s");
        provider.add("gtceu.universal.tooltip.amperage_out_till", "§eAmperage OUT up to: §f%s");
        provider.add("gtceu.universal.tooltip.amperage_in_out", "§eAmperage IN/OUT: §f%s");
        provider.add("gtceu.universal.tooltip.amperage_in_out_till", "§eAmperage IN/OUT up to: §f%s");
        provider.add("gtceu.universal.tooltip.energy_storage_capacity", "§cEnergy Capacity: §r%d EU");
        provider.add("gtceu.universal.tooltip.energy_tier_range", "§aAllowed Voltage Tiers: §f%s §f- %s");
        provider.add("gtceu.universal.tooltip.item_storage_capacity", "§6Item Slots: §f%d");
        provider.add("gtceu.universal.tooltip.item_storage_total", "§6Item Capacity: §f%d items");
        provider.add("gtceu.universal.tooltip.item_stored", "§dItem Stored: §f%s, %d items");
        provider.add("gtceu.universal.tooltip.item_transfer_rate", "§bTransfer Rate: §f%d items/s");
        provider.add("gtceu.universal.tooltip.item_transfer_rate_stacks", "§bTransfer Rate: §f%d stacks/s");
        provider.add("gtceu.universal.tooltip.fluid_storage_capacity", "§9Fluid Capacity: §f%d mB");
        provider.add("gtceu.universal.tooltip.steam_storage_capacity", "§9Steam Capacity: §f%d mB");
        provider.add("gtceu.universal.tooltip.steam_pressure", "§cPressure: §f%s §7(%s kPa)");
        provider.add("gtceu.universal.tooltip.steam_pressure_only", "§cAccepts only: §f%s §7(%s kPa)");
        provider.add("gtceu.universal.tooltip.steam_pressure_max", "§cMax Pressure: §f%s §7(%s kPa)");
        provider.add("gtceu.machine.large_boiler.pressure_temp", "§7Output pressure rises with temperature up to §f%s");
        provider.add("gtceu.universal.tooltip.steam_pressure_any", "§cPressure: §fAny");
        provider.add("gtceu.machine.steam_pressure_reducer.pressure", "§cOutput Pressure: §fOne tier lower");
        provider.add("gtceu.universal.tooltip.steam_turbine_pressure", "§cAccepts only: §f%s");
        provider.add("gtceu.universal.tooltip.fluid_storage_capacity_mult",
                "§9Fluid Capacity: §f%d §7Tanks, §f%d mB §7each");
        provider.add("gtceu.universal.tooltip.fluid_stored", "§2Fluid Stored: §f%s, %d mB");
        provider.add("gtceu.universal.tooltip.fluid_transfer_rate", "§bTransfer Rate: §f%d mB/t");
        provider.add("gtceu.universal.tooltip.parallel", "§dMax Parallel: §f%d");
        provider.add("gtceu.universal.tooltip.working_area", "§bWorking Area: §f%dx%d");
        provider.add("gtceu.universal.tooltip.chunk_mode", "Chunk Mode: ");
        provider.add("gtceu.universal.tooltip.silk_touch", "Silk Touch: ");
        provider.add("gtceu.universal.tooltip.working_area_chunks", "§bWorking Area: §f%dx%d Chunks");
        provider.add("gtceu.universal.tooltip.working_area_max", "§bMax Working Area: §f%dx%d");
        provider.add("gtceu.universal.tooltip.working_area_chunks_max", "§bMax Working Area: §f%dx%d Chunks");
        provider.add("gtceu.universal.tooltip.uses_per_tick", "Uses §f%s §7while working");
        provider.add("gtceu.universal.tooltip.uses_per_tick_steam", "Uses §f%d mB/t §7of §fSteam §7while working");
        provider.add("gtceu.universal.tooltip.uses_per_hour_lubricant",
                "Uses §f%d mB/hr §7of §6Lubricant §7while working");
        provider.add("gtceu.universal.tooltip.uses_per_second", "Uses §f%d EU/s §7while working");
        provider.add("gtceu.universal.tooltip.uses_per_op", "Uses §f%d EU/operation");
        provider.add("gtceu.universal.tooltip.base_production_eut", "§eBase Production: §f%s");
        provider.add("gtceu.universal.tooltip.base_production_fluid", "§eBase Production: §f%d mB/t");
        provider.add("gtceu.universal.tooltip.produces_fluid", "§eProduces: §f%d mB/t");
        provider.add("gtceu.universal.tooltip.terrain_resist",
                "This Machine will not explode when exposed to the Elements");
        provider.add("gtceu.universal.tooltip.requires_redstone", "§4Requires Redstone power");
        provider.add("gtceu.universal.tooltip.deprecated",
                "§4§lWARNING:§r§4 DEPRECATED. WILL BE REMOVED IN A FUTURE VERSION.§r");
        provider.add("gtceu.recipe.total", "Total: %s EU");
        provider.add("gtceu.recipe.max_eu", "Max. EU: %s EU");
        provider.add("gtceu.recipe.eu", "Usage: %s EU/t");
        provider.add("gtceu.recipe.eu_inverted", "Generation: %s EU/t");
        provider.add("gtceu.recipe.duration", "Duration: %s secs");
        provider.add("gtceu.recipe.amperage", "Amperage: %s");
        provider.add("gtceu.recipe.not_consumed", "Does not get consumed in the process");
        provider.add("gtceu.recipe.chance", "Chance: %s +%s/tier");
        provider.add("gtceu.recipe.temperature", "Temp: %sK");
        provider.add("gtceu.recipe.coil.tier", "Coil: %s");
        provider.add("gtceu.recipe.explosive", "Explosive: %s");
        provider.add("gtceu.recipe.eu_to_start", "EU To Start: %s%s");
        provider.add("gtceu.recipe.dimensions", "Dimensions: %s");
        provider.add("gtceu.recipe.cleanroom", "Requires %s");
        provider.add("gtceu.recipe.environmental_hazard.reverse", "§cArea must be free of %s");
        provider.add("gtceu.recipe.environmental_hazard", "§cArea must have %s");
        provider.add("gtceu.recipe.cleanroom.1", "Cleanroom");
        provider.add("gtceu.recipe.cleanroom.2", "Sterile Cleanroom");
        provider.add("gtceu.recipe.scan_for_research", "Scan for Assembly Line");
        provider.add("gtceu.recipe.computation_per_tick", "Min. Computation: %s CWU/t");
        provider.add("gtceu.recipe.total_computation", "Computation: %s CWU");
        provider.add("gtceu.fluid.click_to_fill",
                "§7Click with a Fluid Container to §bfill §7the tank (Shift-click for a full stack).");
        provider.add("gtceu.fluid.click_combined",
                "§7Click with a Fluid Container to §cempty §7or §bfill §7the tank (Shift-click for a full stack).");
        provider.add("gtceu.fluid.click_to_empty",
                "§7Click with a Fluid Container to §cempty §7the tank (Shift-click for a full stack).");
        provider.add("gtceu.tool_action.show_tooltips", "Hold SHIFT to show Tool Info");
        provider.add("gtceu.tool_action.screwdriver.auto_output_covers",
                "§8Use Screwdriver to Allow Input from Output Side or access Covers");
        provider.add("gtceu.tool_action.screwdriver.toggle_mode_covers",
                "§8Use Screwdriver to toggle Modes or access Covers");
        provider.add("gtceu.tool_action.screwdriver.access_covers", "§8Use Screwdriver to access Covers");
        provider.add("gtceu.tool_action.screwdriver.auto_collapse",
                "§8Use Screwdriver to toggle Item collapsing");
        provider.add("gtceu.tool_action.screwdriver.auto_output", "§8Use Screwdriver to toggle Auto-Output");
        provider.add("gtceu.tool_action.screwdriver.toggle_mode", "§8Use Screwdriver to toggle Modes");
        provider.add("gtceu.tool_action.wrench.set_facing", "§8Use Wrench to set Facing");
        provider.add("gtceu.tool_action.wrench.connect",
                "§8Use Wrench to set Connections, sneak to block Connections (pipes that support it)");
        provider.add("gtceu.tool_action.wire_cutter.connect", "§8Use Wire Cutters to set Connections");
        provider.add("gtceu.tool_action.soft_mallet.reset", "§8Use Soft Mallet to toggle Working");
        provider.add("gtceu.tool_action.soft_mallet.toggle_mode", "§8Use Soft Mallet to toggle Modes");
        provider.add("gtceu.tool_action.hammer", "§8Use Hard Hammer to muffle Sounds");
        provider.add("gtceu.tool_action.crowbar", "§8Use Crowbar to remove Covers");
        provider.add("gtceu.tool_action.tape", "§8Use Tape to fix Maintenance Problems");
        provider.add("gtceu.fluid.liquid_generic", "Liquid %s");
        provider.add("gtceu.fluid.generic", "%s");
        provider.add("gtceu.fluid.gas_generic", "%s Gas");
        provider.add("gtceu.fluid.gas_vapor", "%s Vapor");
        provider.add("gtceu.fluid.plasma", "%s Plasma");
        provider.add("gtceu.fluid.molten", "Molten %s");
        provider.add("gtceu.fluid.empty", "Empty");
        provider.add("gtceu.fluid.amount", "§9Amount: %d/%d mB");
        provider.add("gtceu.fluid.temperature", "§cTemperature: %d K");
        provider.add("gtceu.fluid.temperature.cryogenic", "§bCryogenic! Handle with care!");
        provider.add("gtceu.fluid.state_gas", "§aState: Gaseous");
        provider.add("gtceu.fluid.state_liquid", "§aState: Liquid");
        provider.add("gtceu.fluid.state_plasma", "§aState: Plasma");
        provider.add("gtceu.fluid.type_acid.tooltip", "§6Acidic! Handle with care!");
        provider.add("gtceu.gui.close", "Close");
        provider.add("gtceu.gui.title_bar.back", "Back");
        provider.add("gtceu.gui.title_bar.page_switcher", "Pages");
        provider.add("gtceu.gui.fuel_amount", "Fuel Amount:");
        provider.add("gtceu.gui.fluid_amount", "Fluid Amount:");
        provider.add("gtceu.gui.toggle_view.disabled", "Toggle View (Fluids)");
        provider.add("gtceu.gui.toggle_view.enabled", "Toggle View (Items)");
        multilineLang(provider, "gtceu.gui.overclock.enabled", "Overclocking Enabled.\nClick to Disable");
        multilineLang(provider, "gtceu.gui.overclock.disabled", "Overclocking Disabled.\nClick to Enable");
        multilineLang(provider, "gtceu.gui.overclock.description",
                "Overclock Button\n§7Recipes can overclock up to the set tier");
        provider.add("gtceu.gui.overclock.off", "X");
        provider.add("gtceu.gui.sort", "Sort");
        provider.add("gtceu.gui.fluid_auto_output.tooltip.enabled", "Fluid Auto-Output Enabled");
        provider.add("gtceu.gui.fluid_auto_output.tooltip.disabled", "Fluid Auto-Output Disabled");
        provider.add("gtceu.gui.fluid_auto_input.tooltip.enabled", "Fluid Auto-Input Enabled");
        provider.add("gtceu.gui.fluid_auto_input.tooltip.disabled", "Fluid Auto-Input Disabled");
        provider.add("gtceu.gui.item_auto_output.tooltip.enabled", "Item Auto-Output Enabled");
        provider.add("gtceu.gui.item_auto_output.tooltip.disabled", "Item Auto-Output Disabled");
        provider.add("gtceu.gui.item_auto_input.tooltip.enabled", "Item Auto-Input Enabled");
        provider.add("gtceu.gui.item_auto_input.tooltip.disabled", "Item Auto-Input Disabled");
        multilineLang(provider, "gtceu.gui.charger_slot.tooltip",
                "§fCharger Slot§r\n§7Draws power from %s batteries§r\n§7Charges %s tools and batteries");
        multilineLang(provider, "gtceu.gui.enchantment_slot.tooltip",
                "§fEnchantment Slot§r\n§7Place an §6Enchanted Book§7 here.\n§7§6Fortune§7 increases drops, §6Efficiency§7 speeds up mining.\n§7§6Unbreaking§7 cuts power use.\n§7The first two draw §cextra power§7 proportional to the boost.\n§7§6Silk Touch§7 disables Fortune.\n§cEffects weaken automatically when power runs short.");
        multilineLang(provider, "gtceu.gui.configurator_slot.tooltip",
                "§fConfigurator Slot§r\n§7Place a §6Programmed Circuit§7 in this slot to\n§7change its configured value.\n§7Hold §6Shift§7 when clicking buttons to change by §65.\n§aA Programmed Circuit in this slot is also valid for recipe inputs.§r");
        provider.add("gtceu.gui.fluid_lock.tooltip.enabled", "Fluid Locking Enabled");
        provider.add("gtceu.gui.fluid_lock.tooltip.disabled", "Fluid Locking Disabled");
        provider.add("gtceu.gui.fluid_voiding_partial.tooltip.enabled", "Fluid Voiding Enabled");
        provider.add("gtceu.gui.fluid_voiding_partial.tooltip.disabled", "Fluid Voiding Disabled");
        provider.add("gtceu.gui.item_lock.tooltip.enabled", "Item Locking Enabled");
        provider.add("gtceu.gui.item_lock.tooltip.disabled", "Item Locking Disabled");
        provider.add("gtceu.gui.item_voiding_partial.tooltip.enabled", "Item Voiding Enabled");
        provider.add("gtceu.gui.item_voiding_partial.tooltip.disabled", "Item Voiding Disabled");
        multilineLang(provider, "gtceu.gui.silktouch.enabled",
                "Silk Touch Enabled: Click to Disable.\n§7Switching requires an idle machine.");
        multilineLang(provider, "gtceu.gui.silktouch.disabled",
                "Silk Touch Disabled: Click to Enable.\n§7Switching requires an idle machine.");
        multilineLang(provider, "gtceu.gui.chunkmode.enabled",
                "Chunk Mode Enabled: Click to Disable.\n§7Switching requires an idle machine.");
        multilineLang(provider, "gtceu.gui.chunkmode.disabled",
                "Chunk Mode Disabled: Click to Enable.\n§7Switching requires an idle machine.");
        multilineLang(provider, "gtceu.gui.multiblock_item_voiding", "Overflow Voiding\n§7Voiding Overflowing §6Items");
        multilineLang(provider, "gtceu.gui.multiblock_fluid_voiding", "Overflow Voiding\n§7Voiding Overflowing §9Fluids");
        multilineLang(provider, "gtceu.gui.multiblock_item_fluid_voiding",
                "Overflow Voiding\n§7Voiding Overflowing §6Items §7and §9Fluids");
        multilineLang(provider, "gtceu.gui.multiblock_no_voiding", "Overflow Voiding\n§7Voiding Nothing");
        multilineLang(provider, "gtceu.gui.fisher_mode.tooltip",
                "Toggle junk items\nOff costs 2 string per operation");
        provider.add("ore.spawnlocation.name", "Ore Spawn Information");
        multiLang(provider, "gtceu.jei.ore.surface_rock",
                "Surface Rocks with this material denote vein spawn locations.",
                "They can be broken for 3 Tiny Piles of the dust, with Fortune giving a bonus.");
        provider.add("gtceu.jei.ore.biome_weighting_title", "§dModified Biome Total Weights:");
        provider.add("gtceu.jei.ore.biome_weighting", "§d%s Weight: §3%d");
        provider.add("gtceu.jei.ore.biome_weighting_no_spawn", "§d%s Weight: §cCannot Spawn");
        provider.add("gtceu.jei.ore.ore_weight", "Weight in vein: %d%%");
        multiLang(provider, "gtceu.jei.ore.primary", "Top Ore", "Spawns in the top %d layers of the vein");
        multiLang(provider, "gtceu.jei.ore.secondary", "Bottom Ore",
                "Spawns in the bottom %d layers of the vein");
        multiLang(provider, "gtceu.jei.ore.between", "Between Ore",
                "Spawns in the middle %d layers of the vein, with other ores");
        multiLang(provider, "gtceu.jei.ore.sporadic", "Sporadic Ore", "Spawns anywhere in the vein");
        provider.add("fluid.spawnlocation.name", "Fluid Vein Information");
        provider.add("gtceu.jei.fluid.vein_weight", "Vein Weight: %d");
        provider.add("gtceu.jei.fluid.min_yield", "Minimum Yield: %d");
        provider.add("gtceu.jei.fluid.max_yield", "Maximum Yield: %d");
        provider.add("gtceu.jei.fluid.depletion_chance", "Depletion Chance: %d%%");
        provider.add("gtceu.jei.fluid.depletion_amount", "Depletion Amount: %d");
        provider.add("gtceu.jei.fluid.depleted_rate", "Depleted Yield: %d");
        provider.add("gtceu.jei.fluid.dimension", "Dimensions:");
        provider.add("gtceu.jei.fluid.weight_hover",
                "The Weight of the vein. Hover over the fluid to see any possible biome modifications");
        provider.add("gtceu.jei.fluid.min_hover",
                "The minimum yield that any fluid vein of this fluid can have");
        provider.add("gtceu.jei.fluid.max_hover",
                "The maximum yield that any fluid vein of this fluid can have");
        provider.add("gtceu.jei.fluid.dep_chance_hover",
                "The percentage chance for the vein to be depleted upon harvest");
        provider.add("gtceu.jei.fluid.dep_amount_hover", "The amount the vein will be depleted by");
        provider.add("gtceu.jei.fluid.dep_yield_hover",
                "The maximum yield of the vein when it is fully depleted");
        provider.add("gtceu.jei.materials.average_mass", "Average mass: %d");
        provider.add("gtceu.jei.materials.average_protons", "Average protons: %d");
        provider.add("gtceu.jei.materials.average_neutrons", "Average neutrons: %d");
        provider.add("gtceu.item_filter.empty_item", "Empty (No Item)");
        provider.add("gtceu.item_filter.footer", "§eClick with item to override");
        provider.add("gtceu.cable.voltage", "Max Voltage: %s");
        provider.add("gtceu.cable.amperage", "Max Amperage: %s");
        provider.add("gtceu.cable.loss_per_block", "Loss: %s");
        provider.add("gtceu.cable.superconductor", "%s §dSuperconductor");
        provider.add("gtceu.cable.current_amperage", "Amperage: %s / %s");
        provider.add("gtceu.cable.current_voltage", "Voltage: %s / %s");
        provider.add("gtceu.fluid_pipe.capacity", "§9Capacity: §f%d mB");
        provider.add("gtceu.fluid_pipe.max_temperature", "§cTemperature Limit: §f%d K");
        provider.add("gtceu.fluid_pipe.channels", "§eChannels: §f%d");
        provider.add("gtceu.fluid_pipe.gas_proof", "§6Can handle Gases");
        provider.add("gtceu.fluid_pipe.acid_proof", "§6Can handle Acids");
        provider.add("gtceu.fluid_pipe.cryo_proof", "§6Can handle Cryogenics");
        provider.add("gtceu.fluid_pipe.plasma_proof", "§6Can handle all Plasmas");
        provider.add("gtceu.fluid_pipe.not_gas_proof", "§4Gases may leak!");
        provider.add("gtceu.item_pipe.priority", "§9Priority: §f%d");
        provider.add("gtceu.duct_pipe.transfer_rate", "§bAir transfer rate: %s");
        provider.add("gtceu.multiblock.work_paused", "Work Paused.");
        provider.add("gtceu.multiblock.running", "Running perfectly.");
        provider.add("gtceu.multiblock.idling", "§6Idling.");
        provider.add("gtceu.multiblock.not_enough_energy", "WARNING: Machine needs more energy.");
        provider.add("gtceu.multiblock.not_enough_energy_output", "WARNING: Energy Dynamo Tier Too Low!");
        provider.add("gtceu.multiblock.waiting", "WARNING: Machine is waiting.");
        provider.add("gtceu.multiblock.batch_enabled", "Batching Mode: Enabled (%sx)");
        provider.add("gtceu.machine.batch_enabled", "Batching Enabled");
        provider.add("gtceu.machine.batch_disabled", "Batching Disabled");
        provider.add("gtceu.machine.recipe_lock_enabled", "Recipe Lock Enabled");
        provider.add("gtceu.machine.recipe_lock_disabled", "Recipe Lock Disabled");
        provider.add("gtceu.multiblock.progress_percent", "Progress: %s%%");
        provider.add("gtceu.multiblock.progress", "Progress: %ss / %ss (%s%%)");
        provider.add("gtceu.multiblock.output_line.0", "%s x §e%s§r (%ss/ea)");
        provider.add("gtceu.multiblock.output_line.1", "%s x §e%s§r (%s/s)");
        provider.add("gtceu.multiblock.output_line.2", "%s ≈ §e%s§r (%ss/ea)");
        provider.add("gtceu.multiblock.output_line.3", "%s ≈ §e%s§r (%s/s)");
        provider.add("gtceu.multiblock.invalid_structure", "Invalid structure.");
        provider.add("gtceu.multiblock.invalid_structure.tooltip",
                "This block is a controller of the multiblock structure. For building help, see structure template in JEI.");
        provider.add("gtceu.multiblock.validation_failed", "Invalid amount of inputs/outputs.");
        provider.add("gtceu.multiblock.max_recipe_tier", "Max Recipe Tier: %s");
        provider.add("gtceu.multiblock.max_recipe_tier_hover", "The maximum tier of recipes that can be run");
        provider.add("gtceu.multiblock.max_energy_per_tick", "Max Voltage: §a%s");
        provider.add("gtceu.multiblock.max_energy_per_tick_hover", "The maximum voltage available for running recipes or overclocking");
        provider.add("gtceu.multiblock.max_energy_per_tick_amps", "Max Output: %s (%s)");
        provider.add("gtceu.multiblock.energy_consumption", "Energy Usage: %s (%s)");
        provider.add("gtceu.multiblock.generation_eu", "Outputting: §a%s");
        provider.add("gtceu.multiblock.universal.no_problems", "No Maintenance Problems!");
        provider.add("gtceu.multiblock.universal.has_problems", "Has Maintenance Problems!");
        provider.add("gtceu.multiblock.universal.has_problems_header",
                "Fix the following issues in a Maintenance Hatch:");
        provider.add("gtceu.multiblock.universal.problem.wrench", "§7Pipe is loose. (§aWrench§7)");
        provider.add("gtceu.multiblock.universal.problem.screwdriver", "§7Screws are loose. (§aScrewdriver§7)");
        provider.add("gtceu.multiblock.universal.problem.soft_mallet", "§7Something is stuck. (§aSoft Mallet§7)");
        provider.add("gtceu.multiblock.universal.problem.hard_hammer", "§7Plating is dented. (§aHard Hammer§7)");
        provider.add("gtceu.multiblock.universal.problem.wire_cutter", "§7Wires burned out. (§aWire Cutter§7)");
        provider.add("gtceu.multiblock.universal.problem.crowbar", "§7That doesn't belong there. (§aCrowbar§7)");
        provider.add("gtceu.multiblock.universal.muffler_obstructed", "Muffler Hatch Obstructed");
        provider.add("gtceu.multiblock.universal.muffler_obstructed.tooltip",
                "Muffler Hatch must have a block of airspace in front of it.");
        provider.add("gtceu.multiblock.universal.rotor_obstructed", "Rotor is Obstructed!");
        provider.add("gtceu.multiblock.universal.distinct", "Distinct Part:");
        provider.add("gtceu.multiblock.universal.distinct.no", "No");
        provider.add("gtceu.multiblock.universal.distinct.yes", "Yes");
        provider.add("gtceu.multiblock.universal.distinct.info",
                "If enabled, each Item Input Bus will be treated as fully distinct from each other for recipe lookup. Useful for things like Programmed Circuits, Extruder Shapes, etc.");
        provider.add("gtceu.machine.anti_clog", "Anti-Clog: ");
        provider.add("gtceu.machine.anti_clog.enabled", "Enabled");
        provider.add("gtceu.machine.anti_clog.disabled", "Disabled");
        provider.add("gtceu.machine.anti_clog.enabled.0", "Each item or fluid occupies at most one input slot");
        provider.add("gtceu.machine.anti_clog.enabled.1", "Prevents a single ingredient from filling all input slots");
        provider.add("gtceu.machine.anti_clog.disabled.0", "The same item or fluid may fill all input slots");
        provider.add("gtceu.multiblock.parallel", "Performing up to %d Recipes in Parallel");
        provider.add("gtceu.multiblock.parallel.exact", "Performing %d Recipes in Parallel");
        provider.add("gtceu.multiblock.multiple_recipemaps.header", "Machine Mode:");
        provider.add("gtceu.multiblock.multiple_recipemaps.tooltip",
                "Screwdriver the controller to change which machine mode to use.");
        provider.add("gtceu.multiblock.multiple_recipemaps_recipes.tooltip", "Machine Modes: §e%s§r");
        provider.add("gtceu.multiblock.multiple_recipemaps.switch_message",
                "The machine must be off to switch modes!");
        provider.add("gtceu.multiblock.preview.zoom", "Use mousewheel or right-click + drag to zoom");
        provider.add("gtceu.multiblock.preview.rotate", "Click and drag to rotate");
        provider.add("gtceu.multiblock.preview.select", "Right-click to check candidates");
        provider.add("gtceu.multiblock.pattern.error.limited_exact", "§cExactly: %d§r");
        provider.add("gtceu.multiblock.pattern.error.limited_within", "§cBetween %d and %d§r");
        multiLang(provider, "gtceu.multiblock.pattern.error.limited", "§cMaximum: %d§r", "§cMinimum: %d§r",
                "§cMaximum: %d per layer§r", "§cMinimum: %d per layer§r");
        provider.add("gtceu.multiblock.pattern.error.coils", "§cAll heating coils must be the same§r");
        provider.add("gtceu.multiblock.pattern.error.filters", "§cAll filters must be the same§r");
        provider.add("gtceu.structure.diagnosis.alternatives", "%s or %s others");
        provider.add("gtceu.structure.diagnosis.amount", "%s");
        provider.add("gtceu.structure.diagnosis.at_least", "At least %s");
        provider.add("gtceu.structure.diagnosis.at_least_layer", "At least %s per layer");
        provider.add("gtceu.structure.diagnosis.at_most", "At most %s");
        provider.add("gtceu.structure.diagnosis.at_most_layer", "At most %s per layer");
        provider.add("gtceu.structure.diagnosis.basis", "Inferred size");
        provider.add("gtceu.structure.diagnosis.basis.choice", "option %s");
        provider.add("gtceu.structure.diagnosis.basis.detail", "Inferred from the size, layer count and optional sections that match the most blocks; complete a section first to diagnose a different size");
        provider.add("gtceu.structure.diagnosis.basis.entry", "%s %s");
        provider.add("gtceu.structure.diagnosis.basis.fixed", "Fixed structure");
        provider.add("gtceu.structure.diagnosis.basis.mirrored", "mirrored");
        provider.add("gtceu.structure.diagnosis.basis.none", "none");
        provider.add("gtceu.structure.diagnosis.basis.separator", ", ");
        provider.add("gtceu.structure.diagnosis.coords", "%s, %s, %s");
        provider.add("gtceu.structure.diagnosis.coords_etc", "%s and more");
        provider.add("gtceu.structure.diagnosis.coords_more", "%s and more (%s in total)");
        provider.add("gtceu.structure.diagnosis.count", "×%s");
        provider.add("gtceu.structure.diagnosis.expected", "Expected");
        provider.add("gtceu.structure.diagnosis.failed", "Diagnosis failed");
        provider.add("gtceu.structure.diagnosis.footer.full", "Click an entry to highlight it; click again to clear");
        provider.add("gtceu.structure.diagnosis.formed", "Formed");
        provider.add("gtceu.structure.diagnosis.found", "Found");
        provider.add("gtceu.structure.diagnosis.hidden", "%s more problem kinds not listed");
        provider.add("gtceu.structure.diagnosis.kinds_more", "%s and more (%s kinds in total)");
        provider.add("gtceu.structure.diagnosis.layers", "%s layers");
        provider.add("gtceu.structure.diagnosis.list", "Problems");
        provider.add("gtceu.structure.diagnosis.locate_hint", "Click to highlight %s blocks in the world");
        provider.add("gtceu.structure.diagnosis.missing", "Missing blocks");
        provider.add("gtceu.structure.diagnosis.over_by", "%s too many");
        provider.add("gtceu.structure.diagnosis.position", "Position");
        provider.add("gtceu.structure.diagnosis.position.free", "Any valid spot");
        provider.add("gtceu.structure.diagnosis.progress", "Progress");
        provider.add("gtceu.structure.diagnosis.result", "Result");
        provider.add("gtceu.structure.diagnosis.result.clean", "No block problems found");
        provider.add("gtceu.structure.diagnosis.result.count", "%s problems");
        provider.add("gtceu.structure.diagnosis.result.none", "No problems");
        provider.add("gtceu.structure.diagnosis.running", "Diagnosing…");
        provider.add("gtceu.structure.diagnosis.short_by", "%s short");
        provider.add("gtceu.structure.diagnosis.show_all", "Highlight All");
        provider.add("gtceu.structure.diagnosis.show_all.clear", "Clear Marks");
        provider.add("gtceu.structure.diagnosis.show_all.none", "No positions to highlight");
        provider.add("gtceu.structure.diagnosis.show_all.tip", "Highlight every problem block in the world");
        provider.add("gtceu.structure.diagnosis.shown", "Highlighted %s blocks");
        provider.add("gtceu.structure.diagnosis.shown_partial", "Highlighted %s of %s blocks");
        provider.add("gtceu.structure.diagnosis.size", "Size");
        provider.add("gtceu.structure.diagnosis.structure", "Structure");
        provider.add("gtceu.structure.diagnosis.subject", "Block");
        provider.add("gtceu.structure.diagnosis.tip", "Note");
        provider.add("gtceu.structure.diagnosis.title", "Structure Diagnosis");
        provider.add("gtceu.structure.diagnosis.too_complex", "Structure too complex to finish");
        provider.add("gtceu.structure.diagnosis.too_few", "Too few");
        provider.add("gtceu.structure.diagnosis.too_few_layer", "Too few in a layer");
        provider.add("gtceu.structure.diagnosis.too_many", "Too many");
        provider.add("gtceu.structure.diagnosis.too_many_layer", "Too many in a layer");
        provider.add("gtceu.structure.diagnosis.unformed", "Not formed");
        provider.add("gtceu.structure.diagnosis.unlocate_hint", "Click again to clear the highlight");
        provider.add("gtceu.structure.diagnosis.unmeasured", "Size not measured; only size problems listed");
        provider.add("gtceu.structure.diagnosis.wait_check", "Wait for the next automatic check");
        provider.add("gtceu.structure.diagnosis.wrong", "Wrong blocks");
        provider.add("gtceu.structure.issue.at_least", "At least %s, found %s");
        provider.add("gtceu.structure.issue.at_most", "At most %s");
        provider.add("gtceu.structure.issue.condition", "Requirement not met");
        provider.add("gtceu.structure.issue.expected", "Expected: %s");
        provider.add("gtceu.structure.issue.forbidden", "Forbidden block inside");
        provider.add("gtceu.structure.issue.found", "Found: %s");
        provider.add("gtceu.structure.issue.mismatch", "Wrong block");
        provider.add("gtceu.structure.issue.mixed", "Mixed %s");
        provider.add("gtceu.structure.issue.more", "%s (%s kinds)");
        provider.add("gtceu.structure.issue.position", "Position: %s, %s, %s");
        provider.add("gtceu.structure.issue.shared", "Part used by another multiblock");
        provider.add("gtceu.structure.issue.size", "Invalid size");
        provider.add("gtceu.structure.issue.size.combination", "Size combination not allowed");
        provider.add("gtceu.structure.issue.size.range", "%s: %s~%s allowed, measured %s");
        provider.add("gtceu.structure.issue.size.unmeasured", "%s: no boundary within %s blocks");
        provider.add("gtceu.structure.issue.subject.coils", "Heating coils");
        provider.add("gtceu.structure.issue.subject.filters", "Filters");
        provider.add("gtceu.structure.issue.too_few", "Not enough %s");
        provider.add("gtceu.structure.issue.too_few_layer", "Not enough %s in a layer");
        provider.add("gtceu.structure.issue.too_many", "Too many %s");
        provider.add("gtceu.structure.issue.too_many_layer", "Too many %s in a layer");
        provider.add("gtceu.structure.issue.unchecked", "Waiting for structure check");
        provider.add("gtceu.structure.issue.unloaded", "Chunk not loaded");
        provider.add("gtceu.structure.issue.variants", "%s (%s variants)");
        provider.add("gtceu.part_ability.export_items", "Items Output");
        provider.add("gtceu.part_ability.import_items", "Items Input");
        provider.add("gtceu.part_ability.export_fluids", "Fluids Output");
        provider.add("gtceu.part_ability.import_fluids", "Fluids Input");
        provider.add("gtceu.part_ability.dual_input", "Dual Input");
        provider.add("gtceu.part_ability.dual_output", "Dual Output");
        provider.add("gtceu.part_ability.export_fluids_1x", "Fluids Output (1x)");
        provider.add("gtceu.part_ability.import_fluids_1x", "Fluids Input (1x)");
        provider.add("gtceu.part_ability.export_fluids_4x", "Fluids Output (4x)");
        provider.add("gtceu.part_ability.import_fluids_4x", "Fluids Input (4x)");
        provider.add("gtceu.part_ability.export_fluids_9x", "Fluids Output (9x)");
        provider.add("gtceu.part_ability.import_fluids_9x", "Fluids Input (9x)");
        provider.add("gtceu.part_ability.input_energy", "Energy Input");
        provider.add("gtceu.part_ability.output_energy", "Energy Output");
        provider.add("gtceu.part_ability.substation_input_energy", "Substation Energy Input");
        provider.add("gtceu.part_ability.substation_output_energy", "Substation Energy Output");
        provider.add("gtceu.part_ability.rotor_holder", "Rotor Holder");
        provider.add("gtceu.part_ability.pump_fluid_hatch", "Pump Fluid Hatch");
        provider.add("gtceu.part_ability.steam", "Steam Hatch");
        provider.add("gtceu.part_ability.steam_output", "Steam Output Hatch");
        provider.add("gtceu.part_ability.exhaust_steam", "Exhaust Steam Hatch");
        provider.add("gtceu.part_ability.steam_import_items", "Steam Import Items");
        provider.add("gtceu.part_ability.steam_export_items", "Steam Export Items");
        provider.add("gtceu.part_ability.maintenance", "Maintenance Hatch");
        provider.add("gtceu.part_ability.muffler", "Muffler");
        provider.add("gtceu.part_ability.tank_valve", "Tank Valve");
        provider.add("gtceu.part_ability.passthrough_hatch", "Passthrough Hatch");
        provider.add("gtceu.part_ability.parallel_hatch", "Parallel Control Hatch");
        provider.add("gtceu.part_ability.input_laser", "Input Laser");
        provider.add("gtceu.part_ability.output_laser", "Output Laser");
        provider.add("gtceu.part_ability.computation_data_reception", "Computation Data Reception");
        provider.add("gtceu.part_ability.computation_data_transmission", "Computation Data Transmission");
        provider.add("gtceu.part_ability.optical_data_reception", "Optical Data Reception");
        provider.add("gtceu.part_ability.optical_data_transmission", "Optical Data Transmission");
        provider.add("gtceu.part_ability.data_access", "Data Access");
        provider.add("gtceu.part_ability.hpca_component", "HPCA Component");
        provider.add("gtceu.part_ability.utility", "Utility Hatch");
        provider.add("gtceu.part_ability.machine_control", "Machine Control Hatch");
        provider.add("gtceu.multiblock.pattern.excluding", "Excluding: %s");
        provider.add("gtceu.pattern_builder.role_except", "%s (excluding %s)");
        provider.add("gtceu.multiblock.distillation_tower.layers", "Middle layers");
        provider.add("gtceu.multiblock.distillation_tower.layers.desc", "Hollow layers between the controller layer and the top");
        provider.add("gtceu.multiblock.power_substation.layers", "Battery layers");
        provider.add("gtceu.multiblock.power_substation.layers.desc", "Number of battery layers");
        provider.add("gtceu.multiblock.charcoal_pile_igniter.left", "Left distance");
        provider.add("gtceu.multiblock.charcoal_pile_igniter.left.desc", "Horizontal distance from the controller to the left wall");
        provider.add("gtceu.multiblock.charcoal_pile_igniter.right", "Right distance");
        provider.add("gtceu.multiblock.charcoal_pile_igniter.right.desc", "Horizontal distance from the controller to the right wall");
        provider.add("gtceu.multiblock.charcoal_pile_igniter.front", "Front distance");
        provider.add("gtceu.multiblock.charcoal_pile_igniter.front.desc", "Horizontal distance from the controller to the front wall");
        provider.add("gtceu.multiblock.charcoal_pile_igniter.back", "Back distance");
        provider.add("gtceu.multiblock.charcoal_pile_igniter.back.desc", "Horizontal distance from the controller to the back wall");
        provider.add("gtceu.multiblock.charcoal_pile_igniter.height", "Height");
        provider.add("gtceu.multiblock.charcoal_pile_igniter.height.desc", "Height difference from the controller to the brick floor");
        provider.add("gtceu.pattern_builder.carried", "Carried %s");
        provider.add("gtceu.structure_preview.project", "Project");
        provider.add("gtceu.pattern_builder.favorite", "Favorite: chosen first by default");
        provider.add("gtceu.pattern_builder.total", "All parts combined: %s");
        provider.add("gtceu.structure_preview.parts.filter", "Middle-click: show only this block (multiple allowed)");
        provider.add("gtceu.structure_preview.back", "Back (Esc / E / mouse back button); Shift+Esc closes all");
        provider.add("gtceu.structure_preview.forward", "Forward (mouse forward button)");
        provider.add("gtceu.structure_preview.root_only", "Only the structure this preview was opened for can be used here");
        provider.add("gtceu.structure_preview.build", "Build Setup");
        provider.add("gtceu.structure_preview.candidates", "Allowed Here");
        provider.add("gtceu.pattern_builder.extras", "Limited Blocks");
        provider.add("gtceu.structure_preview.encode", "Encode Pattern");
        provider.add("gtceu.structure_preview.title", "Structure Preview: %s");
        provider.add("gtceu.structure_preview.config", "Structure Layout");
        provider.add("gtceu.structure_preview.parts", "Required Blocks");
        provider.add("gtceu.structure_preview.layer", "Layer");
        provider.add("gtceu.structure_preview.layer.all", "All");
        provider.add("gtceu.structure_preview.layer.n", "Layer %s");
        provider.add("gtceu.structure_preview.open", "View Full Structure");
        provider.add("gtceu.structure_build.blocked", "Required hatches are not all chosen, or there is nothing to place");
        provider.add("gtceu.multiblock.cleanroom.left.desc", "Blocks from the controller to the left edge; the controller's front counts as forward");
        provider.add("gtceu.multiblock.cleanroom.right.desc", "Blocks from the controller to the right edge; the controller's front counts as forward");
        provider.add("gtceu.multiblock.cleanroom.front.desc", "Blocks from the controller to the front edge");
        provider.add("gtceu.multiblock.cleanroom.back.desc", "Blocks from the controller to the back edge");
        provider.add("gtceu.multiblock.cleanroom.rings.desc", "Wall layers between the ceiling and the floor");
        provider.add("gtceu.multiblock.assembly_line.sections.desc", "Middle sections between the head and the tail");
        provider.add("gtceu.pattern_builder.role_more", "%s etc. (%s types)");
        provider.add("gtceu.pattern_builder.back", "Back");
        provider.add("gtceu.structure_config.segment", "Variable section");
        provider.add("gtceu.structure_config.summary", "Size %s×%s×%s · %s blocks");
        provider.add("gtceu.structure_config.invalid", "This combination does not meet the structure requirements");
        provider.add("gtceu.structure_config.root", "Main structure");
        provider.add("gtceu.structure_config.part", "Fixed part");
        provider.add("gtceu.structure_config.optional", "Optional part");
        provider.add("gtceu.structure_config.choice", "Part selection");
        provider.add("gtceu.structure_config.branch", "Variant %s");
        provider.add("gtceu.structure_config.none", "Not built");
        provider.add("gtceu.structure_config.enabled", "Build");
        provider.add("gtceu.structure_config.repeat", "×%s");
        provider.add("gtceu.structure_config.inactive", "The part this attaches to is not built");
        provider.add("gtceu.structure_config.machines", "Machine port");
        provider.add("gtceu.structure_config.machines.accept", "Accepts:");
        provider.add("gtceu.structure_config.machines.open", "Click to view this structure");
        provider.add("gtceu.structure_config.hosts", "Can mount on");
        provider.add("gtceu.structure_config.listed", "Include in list");
        provider.add("gtceu.structure_config.hosts.port", "Via %s:");
        provider.add("gtceu.structure_build.title", "Build Structure: %s");
        provider.add("gtceu.structure_build.confirm", "Build");
        provider.add("gtceu.structure_build.include", "Place this block");
        provider.add("gtceu.structure_build.result", "Placed %s blocks");
        provider.add("gtceu.structure_build.missing", "%s blocks were not placed: not enough materials");
        provider.add("gtceu.structure_build.invalid", "The structure configuration is invalid; nothing was built");
        provider.add("gtceu.structure_build.mirror", "Mirror mode");
        provider.add("gtceu.structure_build.mirror.desc", "Projects and builds the mirrored structure");
        provider.add("gtceu.structure_build.mirror.unsupported", "This machine cannot be mirrored");
        provider.add("gtceu.structure_build.network", "Use ME network");
        provider.add("gtceu.structure_build.network.desc", "Blocks missing from your inventory are taken from the ME network bound to a wireless terminal you carry; demolished blocks are returned to it");
        provider.add("gtceu.structure_build.replace", "Replace mode");
        provider.add("gtceu.structure_build.replace.desc", "When on, the preview frames the blocks to be replaced in orange; the build step also swaps blocks in the structure that differ from the chosen ones and returns the removed blocks. Blocks with block entities, such as hatches, machines and containers, are never swapped");
        provider.add("gtceu.structure_build.replace.confirm", "Replace");
        provider.add("gtceu.structure_build.replace.section", "Blocks to Replace");
        provider.add("gtceu.structure_build.replace.count", "%s blocks");
        provider.add("gtceu.structure_build.replace.to", "→ %s");
        provider.add("gtceu.structure_build.replace.kept", "Kept");
        provider.add("gtceu.structure_build.replace.toggle", "Replace these blocks");
        provider.add("gtceu.structure_build.replace.none", "No blocks in the structure need replacing");
        provider.add("gtceu.structure_build.replaced", "Replaced %s blocks");
        provider.add("gtceu.structure_build.demolish", "Demolish mode");
        provider.add("gtceu.structure_build.demolish.confirm", "Demolish");
        provider.add("gtceu.structure_build.demolish.desc", "When on, the preview frames the blocks to be removed in red and each part can be kept or removed; the build step then removes those blocks and returns them, keeping the controller");
        provider.add("gtceu.structure_build.demolish.node", "Demolish");
        provider.add("gtceu.structure_build.demolish.node.desc", "When off, this part is kept; blocks it shares with other parts are kept as well");
        provider.add("gtceu.structure_build.demolished", "Removed %s blocks");
        provider.add("gtceu.structure_build.no_network", "No ME network found: carry a wireless terminal bound to a network");
        provider.add("gtceu.structure_build.plan_missing", "The terminal has no build record for %s yet: right-click the controller and build it once through the panel; afterwards sneak right-click builds it directly with the same plan");
        provider.add("gtceu.structure_build.plan_too_large", "This structure has too many blocks for the terminal to record; sneak right-click building is unavailable for it");
        provider.add("gtceu.structure_build.plan_outdated", "The last build plan for %s no longer matches this structure; right-click the controller and build it once again");
        provider.add("gtceu.multiblock.assembly_line.sections", "Assembly line sections");
        provider.add("gtceu.multiblock.cleanroom.left", "Distance to left edge");
        provider.add("gtceu.multiblock.cleanroom.right", "Distance to right edge");
        provider.add("gtceu.multiblock.cleanroom.front", "Distance to front edge");
        provider.add("gtceu.multiblock.cleanroom.back", "Distance to back edge");
        provider.add("gtceu.multiblock.cleanroom.rings", "Wall layers");
        provider.add("gtceu.multiblock.cleanroom.width", "Width");
        provider.add("gtceu.multiblock.cleanroom.width.desc", "Outer width; the controller stays centred");
        provider.add("gtceu.multiblock.cleanroom.depth", "Depth");
        provider.add("gtceu.multiblock.cleanroom.depth.desc", "Outer depth; the controller stays centred");
        provider.add("gtceu.multiblock.charcoal_pile_igniter.width", "Width");
        provider.add("gtceu.multiblock.charcoal_pile_igniter.width.desc", "Outer width of the pile; the controller stays centred");
        provider.add("gtceu.multiblock.charcoal_pile_igniter.depth", "Depth");
        provider.add("gtceu.multiblock.charcoal_pile_igniter.depth.desc", "Outer depth of the pile; the controller stays centred");
        provider.add("gtceu.multiblock.pattern.error.batteries", "§cAll batteries must be the same§r");
        provider.add("gtceu.multiblock.pattern.clear_amount_1", "§6Must have a clear 1x1x1 space in front§r");
        provider.add("gtceu.multiblock.pattern.clear_amount_3", "§6Must have a clear 3x3x1 space in front§r");
        provider.add("gtceu.multiblock.pattern.single", "§6Only this block can be used§r");
        provider.add("gtceu.multiblock.pattern.location_end", "§cVery End§r");
        provider.add("gtceu.multiblock.pattern.replaceable_air", "Replaceable by Air");

        provider.add("gtceu.multiblock.computation.usable", "Usable CWU/t: %s");
        provider.add("gtceu.multiblock.computation.non_bridging", "Non-bridging connection found");
        provider.add("gtceu.multiblock.computation.non_bridging.detailed",
                "A Reception Hatch is linked to a machine which cannot bridge");
        provider.add("gtceu.multiblock.computation.not_enough_computation", "Not Enough Computation");

        provider.add("gtceu.command.usage", "Usage: /gtceu <worldgen/hand/recipecheck>");
        provider.add("gtceu.command.worldgen.usage", "Usage: /gtceu worldgen <reload>");
        provider.add("gtceu.command.worldgen.reload.usage", "Usage: /gtceu worldgen reload");
        provider.add("gtceu.command.worldgen.reload.success", "Worldgen successfully reloaded from config.");
        provider.add("gtceu.command.worldgen.reload.failed",
                "Worldgen reload failed. Check console for errors.");
        provider.add("gtceu.command.hand.groovy", "Consider using §6/gs hand");
        provider.add("gtceu.command.hand.usage", "Usage: /gtceu hand");
        provider.add("gtceu.command.hand.item_id", "Item: %s (Metadata: %d)");
        provider.add("gtceu.command.hand.electric", "Electric Info: %d / %d EU - Tier: %d; Is Battery: %s");
        provider.add("gtceu.command.hand.fluid", "Fluid Info: %d / %d mB; Can Fill: %s; Can Drain: %s");
        provider.add("gtceu.command.hand.fluid2", "Fluid Id:");
        provider.add("gtceu.command.hand.material", "Material Id:");
        provider.add("gtceu.command.hand.ore_prefix", "Ore prefix:");
        provider.add("gtceu.command.hand.meta_item", "MetaItem Id:");
        provider.add("gtceu.command.hand.tag_entries", "§3Tag entries:");
        provider.add("gtceu.command.hand.tool_stats", "Tool Stats Class: %s");
        provider.add("gtceu.command.hand.not_a_player", "This command is only usable by a player.");
        provider.add("gtceu.command.hand.no_item",
                "You must hold something in main hand or off hand before executing this command.");
        provider.add("gtceu.command.recipecheck.usage", "Usage: /gtceu recipecheck");
        provider.add("gtceu.command.recipecheck.begin", "Starting recipe conflict check...");
        provider.add("gtceu.command.recipecheck.end",
                "Recipe conflict check found %d possible conflicts. Check the server log for more info");
        provider.add("gtceu.command.recipecheck.end_no_conflicts", "No recipe conflicts found!");
        provider.add("gtceu.command.copy.copied_and_click", "copied to clipboard. Click to copy again");
        provider.add("gtceu.command.copy.click_to_copy", "Click to copy");
        provider.add("gtceu.command.copy.copied_start", "Copied [");
        provider.add("gtceu.command.copy.copied_end", "] to the clipboard");
        provider.add("gtceu.chat.cape",
                "§5Congrats: you just unlocked a new cape! See the Cape Selector terminal app to use it.§r");
        provider.add("gtceu.universal.clear_nbt_recipe.tooltip", "§cThis will destroy all contents!");
        provider.add("gtceu.cover.energy_detector.message_electricity_storage_normal",
                "Monitoring Normal Electricity Storage");
        provider.add("gtceu.cover.energy_detector.message_electricity_storage_inverted",
                "Monitoring Inverted Electricity Storage");
        provider.add("gtceu.cover.fluid_detector.message_fluid_storage_normal",
                "Monitoring Normal Fluid Storage");
        provider.add("gtceu.cover.fluid_detector.message_fluid_storage_inverted",
                "Monitoring Inverted Fluid Storage");
        provider.add("gtceu.cover.item_detector.message_item_storage_normal", "Monitoring Normal Item Storage");
        provider.add("gtceu.cover.item_detector.message_item_storage_inverted",
                "Monitoring Inverted Item Storage");
        provider.add("gtceu.cover.activity_detector.message_activity_normal",
                "Monitoring Normal Activity Status");
        provider.add("gtceu.cover.activity_detector.message_activity_inverted",
                "Monitoring Inverted Activity Status");
        provider.add("gtceu.cover.activity_detector_advanced.message_activity_normal",
                "Monitoring Normal Progress Status");
        provider.add("gtceu.cover.activity_detector_advanced.message_activity_inverted",
                "Monitoring Inverted Progress Status");

        multiLang(provider, "metaitem.cover.digital.wireless.tooltip",
                "§fWirelessly§7 connects machines to the §fCentral Monitor§7 as §fCover§7.",
                "§fRight Click§7 on the §fCentral Monitor§7 to remotely bind to it.",
                "§fSneak Right Click§7 to remove the current binding.",
                "§aBinding: §f%s");
        provider.add("monitor.gui.title.back", "Back");
        provider.add("monitor.gui.title.scale", "Scale:");
        provider.add("monitor.gui.title.argb", "ARGB:");
        provider.add("monitor.gui.title.slot", "Slot:");
        provider.add("monitor.gui.title.plugin", "Plugin:");
        provider.add("monitor.gui.title.config", "Config");
        provider.add("fluid.tile.lava", "Lava");
        provider.add("fluid.tile.water", "Water");
        provider.add("gtceu.key.armor_hover", "Armor Hover Toggle");
        provider.add("gtceu.key.armor_emergency_hover", "Armor Emergency Hover Toggle");
        provider.add("gtceu.key.enable_jetpack", "Enable Jetpack");
        provider.add("gtceu.key.enable_boots", "Enable Boosted Jump");
        provider.add("gtceu.key.armor_charging", "Armor Charging to Inventory Toggle");
        provider.add("gtceu.key.armor_speed", "Armor Speed Multiplier");
        provider.add("gtceu.key.armor_life", "Armor Life Boost");
        provider.add("gtceu.key.armor_step_assist", "Boots Step Assist");
        provider.add("gtceu.debug.f3_h.enabled",
                "GregTech has modified the debug info! For Developers: enable the misc:debug config option in the GregTech config file to see more");
        provider.add("config.jade.plugin_gtceu.block_entity_provider", "[GTCEu] Block Entity General");
        provider.add("config.jade.plugin_gtceu.controllable_provider", "[GTCEu] Controllable");
        provider.add("config.jade.plugin_gtceu.workable_provider", "[GTCEu] Workable");
        provider.add("config.jade.plugin_gtceu.electric_container_provider", "[GTCEu] Electric Container");
        provider.add("config.jade.plugin_gtceu.recipe_logic_provider", "[GTCEu] Recipe Logic");
        provider.add("config.jade.plugin_gtceu.tick_time_info", "[GTCEu] Tick Time");
        provider.add("config.jade.plugin_gtceu.hazard_cleaner_provider", "[GTCEu] Hazard Cleaner");
        provider.add("config.jade.plugin_gtceu.recipe_output_info", "[GTCEu] Recipe Output Info");
        provider.add("config.jade.plugin_gtceu.auto_output_info", "[GTCEu] Auto Output Info");
        provider.add("config.jade.plugin_gtceu.cable_info", "[GTCEu] Cable Info");
        provider.add("config.jade.plugin_gtceu.exhaust_vent_info", "[GTCEu] Exhaust Vent Info");
        provider.add("config.jade.plugin_gtceu.machine_mode", "[GTCEu] Machine Mode");
        provider.add("config.jade.plugin_gtceu.maintenance_info", "[GTCEu] Maintenance Info");
        provider.add("config.jade.plugin_gtceu.multiblock_structure", "[GTCEu] MultiBlock Structure");
        provider.add("config.jade.plugin_gtceu.parallel_info", "[GTCEu] Parallel Info");
        provider.add("config.jade.plugin_gtceu.stained_color", "[GTCEu] Stained Block Info");
        provider.add("config.jade.plugin_gtceu.me_pattern_buffer", "[GTCEu] Pattern Buffer Info");
        provider.add("config.jade.plugin_gtceu.me_pattern_buffer_proxy", "[GTCEu] Pattern Buffer Proxy Info");
        provider.add("config.jade.plugin_gtceu.energy_converter_provider", "[GTCEu] Energy Converter Mode");

        // gui
        provider.add("gtceu.button.ore_veins", "Show GT Ore Veins");
        provider.add("gtceu.button.bedrock_fluids", "Show Bedrock Fluid Veins");
        provider.add("gtceu.button.hide_depleted", "Hide Depleted Veins");
        provider.add("gtceu.button.show_depleted", "Show Depleted Veins");
        provider.add("gtceu.recipe_type.show_recipes", "Show Recipes");
        provider.add("gtceu.recipe_logic.insufficient_fuel", "Insufficient Fuel");
        provider.add("gtceu.recipe_logic.insufficient_in", "Insufficient Inputs");
        provider.add("gtceu.recipe_logic.insufficient_out", "Insufficient Outputs");
        provider.add("gtceu.recipe_logic.insufficient_tier", "Insufficient Tier");
        provider.add("gtceu.recipe_logic.condition_fails", "Condition Fails");
        provider.add("gtceu.recipe_logic.no_contents", "Recipe has no Contents");
        provider.add("gtceu.recipe_logic.no_recipe_found", "No Recipe found");
        provider.add("gtceu.recipe_logic.no_capabilities", "Machine has no Capabilities");
        provider.add("gtceu.recipe_logic.amount_not_enough", "%s, need %s but only %s is available");
        provider.add("gtceu.recipe_logic.unable_handle", "Unable to handle %s");
        provider.add("gtceu.recipe_logic.ordered_item", "Item ordered not satisfies");
        provider.add("gtceu.recipe_logic.ordered_fluid", "Fluid ordered not satisfies");
        provider.add("gtceu.gui.cover_setting.title", "Cover Settings");
        provider.add("gtceu.gui.filter.empty", "No filter");
        provider.add("cover.advanced_energy_detector.inverted.tooltip", "Off: outputs 15 when energy is at or below the minimum and 0 when at or above the maximum; between the two, the current output is kept. On: the two outputs are swapped.");
        provider.add("cover.advanced_energy_detector.mode.tooltip", "Compares stored energy with the thresholds as an EU amount or as a percentage of capacity");
        provider.add("cover.advanced_detector.inverted.tooltip", "Off: 0 at or below the minimum, 15 at or above the maximum, proportional in between. On: the signal is reversed.");
        provider.add("cover.advanced_detector.latched.tooltip", "When on, the output is either 0 or 15: 15 once the amount drops to the minimum or below, 0 once it reaches the maximum or above, unchanged in between. Inverted output swaps the two.");
        provider.add("cover.machine_controller.inverted.tooltip", "Off: the target runs while the input signal is below the minimum strength and pauses once it is reached. On: the target runs only while the input signal is at or above the minimum strength.");
        provider.add("cover.ui.transfer", "Transfer Settings");
        provider.add("cover.ui.modes", "Modes");
        provider.add("cover.ui.io", "Direction");
        provider.add("cover.ui.manual_io", "Manual I/O");
        provider.add("cover.ui.voiding", "Voiding");
        provider.add("cover.ui.voiding.enabled", "Enable Voiding");
        provider.add("cover.conveyor.ui.transfer_rate", "Transfer Rate (items/s)");
        provider.add("cover.conveyor.ui.io.tooltip", "Import: moves items from the adjacent block into this block. Export: moves items from this block to the adjacent block.");
        provider.add("cover.conveyor.ui.distribution", "Distribution");
        provider.add("cover.conveyor.ui.distribution_no_pipe", "Applies only when this block or the adjacent block is an item pipe");
        provider.add("cover.conveyor.ui.amount_from_filter", "The current filter specifies the amounts");
        provider.add("cover.robotic_arm.ui.transfer_mode", "Transfer Mode");
        provider.add("cover.robotic_arm.ui.supply_amount", "Supply Amount");
        provider.add("cover.robotic_arm.ui.keep_amount", "Keep Amount");
        provider.add("cover.robotic_arm.ui.amount.tooltip", "Used when no filter is installed or the filter does not specify amounts. Otherwise the amounts set in the filter apply.");
        provider.add("cover.robotic_arm.ui.amount_unused", "Not used in Transfer Any mode");
        provider.add("cover.item_voiding.ui.mode", "Voiding Mode");
        provider.add("cover.item_voiding.ui.keep_amount", "Amount to Keep");
        provider.add("cover.item_voiding.ui.keep_amount.tooltip", "In Void Overflow mode, items beyond this amount are voided. When a whitelist filter is installed, the amounts set in the filter apply.");
        provider.add("cover.item_voiding.ui.amount_unused", "Not used in Void Matching mode");
        provider.add("cover.pump.ui.transfer_rate", "Transfer Rate (%s/t)");
        provider.add("cover.fluid_regulator.ui.regulation", "Regulation");
        provider.add("cover.fluid_regulator.ui.transfer_mode", "Transfer Mode");
        provider.add("cover.fluid_regulator.ui.supply_amount", "Supply Amount (%s)");
        provider.add("cover.fluid_regulator.ui.keep_amount", "Keep Amount (%s)");
        provider.add("cover.fluid_regulator.ui.amount_unused", "Not used in Transfer Any mode");
        provider.add("cover.fluid_regulator.ui.amount_from_filter", "Set per fluid by the filter");
        provider.add("cover.fluid.voiding.ui.mode_settings", "Voiding Mode");
        provider.add("cover.fluid.voiding.ui.mode", "Mode");
        provider.add("cover.fluid.voiding.ui.keep_amount", "Keep Amount (%s)");
        provider.add("cover.fluid.voiding.ui.amount_unused", "Only used in Void Overflow mode");
        provider.add("cover.fluid.voiding.ui.amount_from_filter", "Set per fluid by the whitelist filter");
        provider.add("cover.filter.mode.title", "Filter Mode");
        provider.add("cover.item_smart_filter.target_machine", "Target Machine");
        provider.add("cover.tag_filter.lookup_item", "Insert an item to view its tags");
        provider.add("cover.tag_filter.lookup_fluid", "Click with a fluid container or drag a fluid from EMI to view its tags");
        provider.add("cover.tag_filter.lookup_only", "For lookup only; does not affect filtering");
        provider.add("behavior.item_magnet.filter_type", "Filter Type");
        provider.add("cover.advanced_detector.output", "Output");
        provider.add("cover.advanced_detector.thresholds", "Thresholds");
        provider.add("cover.advanced_detector.inverted", "Inverted Output");
        provider.add("cover.advanced_detector.latched", "Latched Mode");
        provider.add("cover.advanced_energy_detector.mode", "Compare By");
        provider.add("cover.advanced_energy_detector.mode.eu", "EU");
        provider.add("cover.advanced_energy_detector.mode.percent", "Percentage");
        provider.add("cover.advanced_energy_detector.min.eu", "Min (EU)");
        provider.add("cover.advanced_energy_detector.max.eu", "Max (EU)");
        provider.add("cover.advanced_energy_detector.min.percent", "Min (%%)");
        provider.add("cover.advanced_energy_detector.max.percent", "Max (%%)");
        provider.add("cover.machine_controller.section.target", "Target");
        provider.add("cover.machine_controller.section.signal", "Redstone");
        provider.add("cover.machine_controller.min_strength", "Min Redstone Strength");
        provider.add("cover.machine_controller.min_strength.tooltip", "Threshold signal strength (1~15) required at the front face to trigger control.");
        provider.add("cover.machine_controller.redstone_mode", "Redstone Mode");
        provider.add("cover.machine_controller.redstone_mode.tooltip", "When enabled, machine operation is controlled by redstone signals received at the front face. When disabled, redstone is ignored and the machine runs normally.");
        provider.add("cover.machine_controller.target.machine", "Machine");
        provider.add("cover.machine_controller.target.cover_up", "Top Cover");
        provider.add("cover.machine_controller.target.cover_down", "Bottom Cover");
        provider.add("cover.machine_controller.target.cover_north", "North Cover");
        provider.add("cover.machine_controller.target.cover_east", "East Cover");
        provider.add("cover.machine_controller.target.cover_south", "South Cover");
        provider.add("cover.machine_controller.target.cover_west", "West Cover");
        provider.add("cover.machine_controller.target_unavailable", "No controllable target");
        provider.add("cover.machine_controller.status.target", "Controlled");
        provider.add("cover.machine_controller.status.signal", "Input Signal");
        provider.add("cover.machine_controller.status.working", "Target State");
        provider.add("cover.advanced_machine_controller.section", "Auto Restart");
        provider.add("cover.advanced_machine_controller.status", "Restart State");
        provider.add("cover.advanced_machine_controller.status.off", "Off");
        provider.add("cover.advanced_machine_controller.status.standby", "Standby");
        provider.add("cover.advanced_machine_controller.status.waiting", "Restarting in %s s");
        provider.add("cover.advanced_machine_controller.auto", "Restart After Shutdown");
        provider.add("cover.advanced_machine_controller.auto.tooltip", "After the machine shuts itself down for lack of power or another per-tick input, it restarts once the delay has passed. It does not restart while the redstone condition forbids running.");
        provider.add("cover.advanced_machine_controller.delay", "Restart Delay (s)");
        provider.add("cover.advanced_machine_controller.delay.tooltip", "0 restarts on the next tick.");
        provider.add("cover.advanced_machine_controller.delay.disabled", "Auto restart is off");
        provider.add("item.gtceu.machine_controller_cover.tip.summary", "Turns a machine or a pipe, or a cover on another side of the same block, on and off by redstone");
        provider.add("item.gtceu.machine_controller_cover.tip.normal", "Normal: runs while the input signal is below the minimum strength and pauses once it is reached");
        provider.add("item.gtceu.machine_controller_cover.tip.inverted", "Inverted: runs only while the input signal is at or above the minimum strength");
        provider.add("item.gtceu.machine_controller_cover.tip.multiple", "With several controller covers on one target, it runs only when all of them allow it");
        provider.add("item.gtceu.machine_controller_cover.tip.pause", "Pausing keeps the recipe progress; a paused pipe stops transferring");
        provider.add("item.gtceu.machine_controller_cover.tip.open", "Right-click with a screwdriver: open settings");
        provider.add("item.gtceu.advanced_machine_controller_cover.tip.summary", "Includes every function of the Machine Controller");
        provider.add("item.gtceu.advanced_machine_controller_cover.tip.restart", "Restarts the machine after it shuts itself down for lack of power");
        provider.add("item.gtceu.advanced_machine_controller_cover.tip.delay", "Restart delay of 0 to 3600 s; 0 restarts on the next tick");
        provider.add("item.gtceu.advanced_machine_controller_cover.tip.rule", "Only takes effect when power loss shuts machines down (Power-Loss Shutdown rule, on by default in Expert)");
        provider.add("item.gtceu.advanced_machine_controller_cover.tip.attach", "Attach to a machine or multiblock controller");
        provider.add("item.gtceu.advanced_machine_controller_cover.tip.warning", "Restarting before power returns shuts the machine down again and consumes the recipe inputs again");
        provider.add("item.gtceu.advanced_machine_controller_cover.tip.redstone", "No restart while the redstone condition forbids running");
        provider.add("item.gtceu.advanced_machine_controller_cover.tip.manual", "Machines turned off by hand or paused by redstone are not restarted");
        provider.add("item.gtceu.advanced_machine_controller_cover.tip.reload", "A pending restart continues after the world is reloaded");
        provider.add("item.gtceu.recipe_handler_control_cover.tip.summary", "Controls whether the hatch it is attached to takes part in recipes");
        provider.add("item.gtceu.recipe_handler_control_cover.tip.hatch", "Only attaches to item buses and fluid hatches of a multiblock");
        provider.add("item.gtceu.recipe_handler_control_cover.tip.switch", "A switch turns recipe handling on and off; the hatch's own button shows and changes the same state");
        provider.add("item.gtceu.recipe_handler_control_cover.tip.shared", "The cover switch and the hatch button are the same state: changing either one changes the other");
        provider.add("item.gtceu.recipe_handler_control_cover.tip.ignore", "A disabled hatch supplies nothing, consumes nothing and accepts no outputs when recipes are matched or run");
        provider.add("item.gtceu.recipe_handler_control_cover.tip.automatic", "Auto I/O, pipes and ME access keep working while recipes are off");
        provider.add("item.gtceu.recipe_handler_control_cover.tip.redstone", "Minimum signal 0 ignores redstone; higher values cut recipe handling while the signal forbids it and restore it afterwards (can be inverted)");
        provider.add("item.gtceu.recipe_handler_control_cover.tip.open", "Right-click with a screwdriver: open settings");
        provider.add("cover.recipe_handler_control.status.target", "Target");
        provider.add("cover.recipe_handler_control.status.state", "Recipe Handling");
        provider.add("cover.recipe_handler_control.status.signal", "Redstone");
        provider.add("cover.recipe_handler_control.status.on", "Enabled");
        provider.add("cover.recipe_handler_control.status.off", "Disabled");
        provider.add("cover.recipe_handler_control.status.none", "No recipe hatch");
        provider.add("cover.recipe_handler_control.status.missing", "Hatch unavailable");
        provider.add("cover.recipe_handler_control.section.control", "Recipe Control");
        provider.add("cover.recipe_handler_control.enabled", "Recipe Handling");
        provider.add("cover.recipe_handler_control.enabled.tooltip", "Same switch as the hatch's own button: off means recipes ignore this hatch; on means it supplies inputs and accepts outputs.");
        provider.add("cover.recipe_handler_control.inverted", "Inverted");
        provider.add("cover.recipe_handler_control.inverted.tooltip", "Normal: allows while the signal is at or above the minimum strength. Inverted: allows while it is below.");
        provider.add("cover.recipe_handler_control.min_strength", "Minimum Signal");
        provider.add("cover.recipe_handler_control.min_strength.tooltip", "0 ignores redstone, so only the switch decides.");
        provider.add("cover.recipe_handler_control.redstone_blocked", "Redstone forbids recipe handling");
        provider.add("gtceu.machine.recipe_handling", "Recipe Handling: ");
        provider.add("gtceu.machine.recipe_handling.on", "Enabled");
        provider.add("gtceu.machine.recipe_handling.off", "Disabled");
        provider.add("gtceu.machine.recipe_handling.on.desc", "This hatch takes part in recipe matching and processing; click to disable it.");
        provider.add("gtceu.machine.recipe_handling.off.desc", "Recipes ignore this hatch: no matching, no consumption and no output insertion. Auto I/O keeps working; click to enable it.");
        provider.add("cover.machine_controller.status.none", "None");
        provider.add("cover.machine_controller.status.missing", "Not found");
        provider.add("cover.machine_controller.status.enabled", "Running allowed");
        provider.add("cover.machine_controller.status.paused", "Paused");
        provider.add("cover.ender_link.permission.public", "Public: channels shared by all players");
        provider.add("cover.ender_link.permission.private", "Private: channels of the machine owner");
        provider.add("cover.ender_link.ui.channel", "Channel");
        provider.add("cover.ender_link.ui.permission", "Access");
        provider.add("cover.ender_link.ui.channel_name.tooltip", "Channel name: 8-digit hex color (RRGGBBAA); missing digits are filled with F. Press Enter to apply");
        provider.add("cover.ender_link.ui.description.placeholder", "Channel description");
        provider.add("cover.ender_link.ui.description.tooltip", "Shown in the channel list. Channels with a description are kept when no cover uses them");
        provider.add("cover.ender_link.ui.open_list", "Channel List");
        provider.add("cover.ender_link.ui.private_no_access", "Private channels are limited to the machine owner and their team");
        provider.add("cover.ender_link.ui.working", "Enabled");
        provider.add("cover.ender_link.ui.io.tooltip", "Input: machine to channel; Output: channel to machine");
        provider.add("cover.ender_link.ui.io.redstone.tooltip", "Input: writes the signal received on this side to the channel; Output: emits the strongest channel signal on this side");
        provider.add("cover.ender_link.ui.back", "Back");
        provider.add("cover.ender_link.ui.list.public", "Public Channels");
        provider.add("cover.ender_link.ui.list.private", "Private Channels");
        provider.add("cover.ender_link.ui.list.empty", "No channels");
        provider.add("cover.ender_link.ui.select", "Select");
        provider.add("cover.ender_link.ui.current", "Current");
        provider.add("cover.ender_link.ui.already_current", "Already the current channel");
        provider.add("cover.ender_link.ui.no_description", "No description");
        provider.add("cover.ender_link.ui.clear_description", "Clear channel description");
        provider.add("cover.ender_link.ui.empty", "Empty");
        provider.add("cover.ender_link.ui.fluid", "Fluid");
        provider.add("cover.ender_link.ui.amount", "Stored");
        provider.add("cover.ender_link.ui.item", "Item");
        provider.add("cover.ender_link.ui.count", "Count");
        provider.add("cover.ender_link.ui.signal", "Channel Signal");
        provider.add("cover.ender_link.ui.members", "Linked Covers");
        provider.add("cover.ender_link.ui.summary.signal", "Signal %s");
        provider.add("gtceu.gui.storage_appearance", "Casing Appearance");
        provider.add("gtceu.gui.storage_appearance.sample", "Block Sample");
        provider.add("gtceu.gui.storage_appearance.help", "Select a block to copy its casing texture without consuming it. Clear the sample to restore the default appearance.");
        provider.add("gtceu.gui.output_setting.title", "Output Settings");
        provider.add("gtceu.gui.circuit.title", "Circuit Settings");
        provider.add("gtceu.gui.circuit.clear", "Clear circuit");
        provider.add("gtceu.gui.overclock_count.title", "Overclock Count Limit");
        provider.add("gtceu.gui.overclock_count.tooltip", "How many overclock levels this machine may take. 0 disables overclocking.");
        provider.add("gtceu.gui.output_side.items", "Items");
        provider.add("gtceu.gui.output_side.fluids", "Fluids");
        provider.add("gtceu.gui.output_side.face", "%s (%s)");
        provider.add("gtceu.gui.output_side.item_current", "%s: item output side, click to clear");
        provider.add("gtceu.gui.output_side.fluid_current", "%s: fluid output side, click to clear");
        provider.add("gtceu.gui.output_side.set_item", "%s: click to set as the item output side");
        provider.add("gtceu.gui.output_side.set_fluid", "%s: click to set as the fluid output side");
        provider.add("gtceu.gui.output_side.front", "The front side cannot be an output side");
        provider.add("gtceu.gui.output_side.no_face", "No output side is set");
        provider.add("gtceu.gui.output_side.auto", "Auto output");
        provider.add("gtceu.gui.output_side.auto.tooltip", "When on, outputs are pushed into the container adjacent to the output side");
        provider.add("gtceu.gui.output_side.allow_input", "Input on output side");
        provider.add("gtceu.gui.output_side.allow_input.tooltip", "When off, the output side does not accept input");
        provider.add("gtceu.gui.output_side.dir.up", "Up");
        provider.add("gtceu.gui.output_side.dir.down", "Down");
        provider.add("gtceu.gui.output_side.dir.north", "North");
        provider.add("gtceu.gui.output_side.dir.south", "South");
        provider.add("gtceu.gui.output_side.dir.west", "West");
        provider.add("gtceu.gui.output_side.dir.east", "East");
        provider.add("gtceu.gui.face_net.pass_through", "Access side: follows the accessing side");
        provider.add("gtceu.gui.face_net.pass_through.detail", "Accessing this block from a side accesses the same side of the target");
        provider.add("gtceu.gui.face_net.single", "Access side: %s");
        provider.add("gtceu.gui.face_net.none", "No access side");
        provider.add("gtceu.gui.face_net.legend", "Top-down net: center is up, bottom right is down");
        provider.add("gtceu.gui.face_net.click", "Click to change the access side");
        provider.add("gtceu.gui.side_overview.title", "Side Overview");
        provider.add("gtceu.gui.side_overview.no_cover", "No cover");
        provider.add("gtceu.gui.side_overview.item_output", "Item output side (%s)");
        provider.add("gtceu.gui.side_overview.fluid_output", "Fluid output side (%s)");
        provider.add("gtceu.gui.side_overview.auto_on", "auto output on");
        provider.add("gtceu.gui.side_overview.auto_off", "auto output off");
        provider.add("gtceu.gui.side_overview.show_face", "Click to select this side and configure its output");
        provider.add("gtceu.gui.side_overview.hint.both", "Left click cycles item output, right click cycles fluid output (none → output → auto)");
        provider.add("gtceu.gui.side_overview.hint.item", "Click to cycle item output (none → output → auto)");
        provider.add("gtceu.gui.side_overview.hint.fluid", "Click to cycle fluid output (none → output → auto)");
        provider.add("gtceu.gui.side_overview.open_cover", "Open cover settings");
        provider.add("gtceu.gui.side_overview.no_cover_settings", "This side has no configurable cover");
        provider.add("gtceu.gui.side_overview.open_cover_short", "Settings");
        provider.add("gtceu.gui.side_overview.no_selection", "Select a side in the slots above or in the preview first");
        provider.add("gtceu.gui.side_overview.cover_slot.place", "Click with a cover in hand to install it on this side; an existing cover is swapped out");
        provider.add("gtceu.gui.side_overview.cover_slot.take", "Click with an empty hand to take the cover; hold Shift to send it to the inventory");
        provider.add("gtceu.gui.side_overview.cover_slot.not_cover", "Not a cover");
        provider.add("gtceu.gui.side_overview.cover_slot.cannot_place", "Cannot be installed on this side");
        provider.add("gtceu.gui.side_overview.cover_slot.front", "Covers cannot be installed on the front side");
        provider.add("gtceu.gui.side_overview.none_selected", "No side selected");
        provider.add("gtceu.gui.side_overview.selected_cover", "%s: %s");
        provider.add("gtceu.gui.side_overview.item_mode", "Item output");
        provider.add("gtceu.gui.side_overview.fluid_mode", "Fluid output");
        provider.add("gtceu.gui.side_overview.item_allow_input", "Item input on output side");
        provider.add("gtceu.gui.side_overview.fluid_allow_input", "Fluid input on output side");
        provider.add("gtceu.gui.side_overview.not_item_output", "This side is not the item output side");
        provider.add("gtceu.gui.side_overview.not_fluid_output", "This side is not the fluid output side");
        provider.add("gtceu.gui.side_overview.mode.none", "None");
        provider.add("gtceu.gui.side_overview.mode.output", "Output");
        provider.add("gtceu.gui.side_overview.mode.auto", "Auto");
        provider.add("gtceu.gui.side_overview.mode.none.tooltip", "This side is not an output side");
        provider.add("gtceu.gui.side_overview.mode.output.tooltip", "Set as the output side without pushing outputs; the previous output side is cleared");
        provider.add("gtceu.gui.side_overview.mode.auto.tooltip", "Set as the output side and push outputs into the adjacent container; the previous output side is cleared");
        provider.add("gtceu.gui.face_picker.select", "Use the %s side");
        provider.add("gtceu.gui.face_picker.short.up", "U");
        provider.add("gtceu.gui.face_picker.short.down", "D");
        provider.add("gtceu.gui.face_picker.short.north", "N");
        provider.add("gtceu.gui.face_picker.short.south", "S");
        provider.add("gtceu.gui.face_picker.short.west", "W");
        provider.add("gtceu.gui.face_picker.short.east", "E");
        multiLang(provider, "gtceu.gui.output_setting.tooltips", "left-click to tune the item auto output",
                "right-click to tune the fluid auto output.");
        provider.add("gtceu.gui.item_auto_output.allow_input.enabled",
                "allow items input from the output side");
        provider.add("gtceu.gui.item_auto_output.allow_input.disabled",
                "disable items input from the output side");
        provider.add("gtceu.gui.fluid_auto_output.allow_input.enabled",
                "allow fluids input from the output side");
        provider.add("gtceu.gui.fluid_auto_output.allow_input.disabled",
                "disable fluids input from the output side");
        provider.add("gtceu.gui.auto_output.name", "auto");
        provider.add("gtceu.gui.overclock.title", "Overclock Tier");
        provider.add("gtceu.gui.overclock.range", "Available Tiers [%s, %s]");

        provider.add("gtceu.gui.machinemode.title", "Active Machine Mode");
        provider.add("gtceu.gui.machinemode", "Active Machine Mode: %s");
        provider.add("gtceu.gui.machinemode.tab_tooltip", "Change active Machine Mode");
        provider.add("gtceu.machine.available_recipe_map_1.tooltip", "Available Recipe Types: %s");
        provider.add("gtceu.machine.available_recipe_map_2.tooltip", "Available Recipe Types: %s, %s");
        provider.add("gtceu.machine.available_recipe_map_3.tooltip", "Available Recipe Types: %s, %s, %s");
        provider.add("gtceu.machine.available_recipe_map_4.tooltip", "Available Recipe Types: %s, %s, %s, %s");

        provider.add("gtceu.gui.content.chance_nc", "§cNot Consumed§r");
        provider.add("gtceu.gui.content.chance_nc_short", "§cNC§r");
        provider.add("gtceu.gui.content.chance_base", "Base Chance: %s%%");
        provider.add("gtceu.gui.content.chance_base_logic", "Base Chance: %s%% (%s)");
        provider.add("gtceu.gui.content.chance_tier_boost_plus", "Per Overclock: +%s%%");
        provider.add("gtceu.gui.content.chance_tier_boost_minus", "Per Overclock: -%s%%");
        provider.add("gtceu.gui.content.consume_chance", "Consumption Chance: %s%%");
        provider.add("gtceu.gui.content.consume_chance_base", "Base Consumption Chance: %s%%");
        provider.add("gtceu.gui.content.consume_chance_boosted", "Current Consumption Chance: %s%%");
        provider.add("gtceu.gui.content.output_chance", "Output Chance: %s%%");
        provider.add("gtceu.gui.content.output_chance_base", "Base Output Chance: %s%%");
        provider.add("gtceu.gui.content.output_chance_boosted", "Current Output Chance: %s%%");
        provider.add("gtceu.gui.content.chance_boosted", "Chance at Tier: %s%%");
        provider.add("gtceu.gui.content.chance_boosted_logic", "Chance at Tier: %s%% (%s)");
        provider.add("gtceu.gui.content.count_range", "%s-%sx");

        provider.add("gtceu.chance_logic.or", "OR");
        provider.add("gtceu.chance_logic.and", "AND");
        provider.add("gtceu.chance_logic.xor", "XOR");
        provider.add("gtceu.chance_logic.first", "FIRST");
        provider.add("gtceu.chance_logic.none", "NONE");

        provider.add("gtceu.gui.content.per_tick", "§aConsumed/Produced Per Tick§r");
        provider.add("gtceu.gui.content.tips.per_tick_short", "§a/tick§r");
        provider.add("gtceu.gui.content.tips.per_second_short", "§a/second§r");

        provider.add("gtceu.gui.content.units.per_tick", "/t");
        provider.add("gtceu.gui.content.units.per_second", "/s");

        provider.add("gtceu.gui.me_network.online", "Network Status: §2Online§r");
        provider.add("gtceu.gui.me_network.offline", "Network Status: §4Offline§r");
        provider.add("gtceu.gui.waiting_list", "Sending Queue:");
        provider.add("gtceu.gui.output_priority", "Multiblock Output Priority");
        provider.add("gtceu.gui.output_priority.desc", "Higher values receive multiblock outputs first");
        provider.add("gtceu.gui.input_priority", "Multiblock Input Priority");
        provider.add("gtceu.gui.input_priority.desc", "Higher values are checked for recipes first, and required ingredients are drawn from here first");
        provider.add("gtceu.gui.input_priority.single", "Has no effect when the multiblock has only one input part");
        provider.add("gtceu.gui.config_slot", "§fConfig Slot§r");
        provider.add("gtceu.gui.config_slot.set", "§7Click to §bset/select§7 config slot.§r");
        provider.add("gtceu.gui.config_slot.scroll", "§7Scroll wheel to §achange§7 config amount.§r");
        provider.add("gtceu.gui.config_slot.remove", "§7Right click to §4clear§7 config slot.§r");
        provider.add("gtceu.gui.config_slot.set_only", "§7Click to §bset§7 config slot.§r");
        provider.add("gtceu.gui.config_slot.auto_pull_managed", "§4Disabled:§7 Managed by Auto-Pull");
        provider.add("gtceu.gui.me_bus.auto_pull_button", "Click to toggle automatic item pulling from ME");

        provider.add("gtceu.pattern_builder.sort", "Sort");
        provider.add("gtceu.pattern_builder.sort.stock", "In stock first");
        provider.add("gtceu.pattern_builder.sort.craftable", "Craftable first");
        provider.add("gtceu.pattern_builder.sort.none", "No sorting");
        provider.add("gtceu.pattern_builder.craftable", "Craftable");
        provider.add("gtceu.pattern_builder.stock", "Stock %s");
        provider.add("gtceu.pattern_builder.selected", "Selected");
        provider.add("gtceu.pattern_builder.select", "Select");
        provider.add("gtceu.pattern_builder.title", "Encode Pattern: %s");
        provider.add("gtceu.pattern_builder.blocks", "Structure Blocks");
        provider.add("gtceu.pattern_builder.include", "Include in pattern");
        provider.add("gtceu.pattern_builder.change_block", "Choose block");
        provider.add("gtceu.pattern_builder.optional", "Optional");
        provider.add("gtceu.pattern_builder.inputs", "Pattern inputs");
        provider.add("gtceu.pattern_builder.write", "Write");
        provider.add("gtceu.pattern_builder.cancel", "Cancel");
        provider.add("gtceu.pattern_builder.cannot_write", "Nothing to write, or more inputs than the pattern can hold");
        provider.add("gtceu.pattern_builder.open_hint", "Left click: open the pattern builder, pick blocks and hatches, then write");
        provider.add("gtceu.pattern_builder.no_hatches.on", "No Hatches: On");
        provider.add("gtceu.pattern_builder.no_hatches.off", "No Hatches: Off");
        provider.add("gtceu.pattern_builder.no_hatches.desc", "When on, hatch counts default to 0 each time this panel opens; they can still be changed");
        provider.add("gtceu.structure_preview.favorite", "Add to or remove from EMI favorites");
        provider.add("gtceu.structure_preview.tree", "Add to Craft Tree");
        provider.add("gtceu.structure_tree.title", "Add to Craft Tree: %s");
        provider.add("gtceu.structure_tree.confirm", "Add");
        provider.add("gtceu.structure_tree.include", "Include in craft tree");
        provider.add("gtceu.structure_tree.blocked", "Nothing selected, or more blocks than the structure can hold");
        provider.add("gtceu.structure_tree.category", "Build Multiblock Structure");
        // 新式 UI 框架（uipro）
        provider.add("gtceu.uipro.confirm.armed", "Click again to confirm");
        provider.add("gtceu.uipro.disabled", "Operation not allowed");
        provider.add("gtceu.uipro.fault.open", "This interface failed to open. Details are in the server log.");
        provider.add("gtceu.uipro.fault.closed", "This interface was closed due to an error. Details are in the server log.");
        provider.add("gtceu.uipro.popup.close", "Close");
        provider.add("gtceu.gui.details", "Details");
        provider.add("gtceu.gui.multiblock.state", "State");
        provider.add("gtceu.gui.multiblock.state.unformed", "Not Formed");
        provider.add("gtceu.gui.multiblock.state.paused", "Paused");
        provider.add("gtceu.gui.multiblock.state.running", "Running");
        provider.add("gtceu.gui.multiblock.state.waiting", "Waiting");
        provider.add("gtceu.gui.multiblock.state.idle", "Idle");
        provider.add("gtceu.gui.multiblock.recipe_type", "Recipe Type");
        provider.add("gtceu.gui.multiblock.progress", "Progress");
        provider.add("gtceu.gui.multiblock.parallel", "Parallel");
        provider.add("gtceu.gui.multiblock.steam", "Steam");
        provider.add("gtceu.gui.multiblock.steam_usage", "Steam Usage");
        provider.add("gtceu.gui.steam.amount", "§f%s / %s mB");

        // Steam pressure tiers (display only; calculations use raw kPa)
        provider.add("gtceu.steam_pressure.ultra_low", "Ultra-Low Pressure");
        provider.add("gtceu.steam_pressure.low", "Low Pressure");
        provider.add("gtceu.steam_pressure.medium", "Medium Pressure");
        provider.add("gtceu.steam_pressure.high", "High Pressure");
        provider.add("gtceu.steam_pressure.ultra_high", "Ultra-High Pressure");
        provider.add("gtceu.steam_pressure.supercritical", "Supercritical");
        provider.add("gtceu.steam_pressure.overpressure", "Overpressure!");
        provider.add("gtceu.multiblock.large_boiler.pressure", "Steam Pressure: %s");
        provider.add("gtceu.machine.steam_tank.tooltip", "Stores steam without a fluid tank");
        provider.add("gtceu.machine.steam_tank_valve.tooltip",
                "Fluid steam in, ultra-low pressure steam out; also outputs stored steam");
        provider.add("gtceu.machine.steam_pressure_reducer.tooltip",
                "Injects water into steam to reduce its pressure, conserving total steam energy");
        provider.add("gtceu.machine.exhaust_hatch.tooltip", "Accepts exhaust steam from turbines");
        provider.add("gtceu.machine.cooling_tower.tooltip", "Condenses exhaust steam into distilled water");
        provider.add("gtceu.machine.cooling_tower.rate", "§bProcessing Rate: §f%s mB/s");
        provider.add("gtceu.multiblock.cooling_tower.exhaust", "Exhaust Steam");
        provider.add("gtceu.multiblock.status", "Status");
        provider.add("gtceu.multiblock.status.working", "Working");
        provider.add("gtceu.multiblock.status.idle", "Idle");
        provider.add("gtceu.machine.steam_turbine.status.no_steam", "No steam");
        provider.add("gtceu.machine.steam_turbine.status.output", "Output: %s EU/t");
        provider.add("gtceu.machine.steam_pressure_reducer.status.no_steam", "No steam or exhaust");
        provider.add("gtceu.machine.steam_pressure_reducer.status.output", "Output: %s");
        provider.add("gtceu.machine.cooling_tower.status.no_exhaust", "Waiting for exhaust steam");
        provider.add("gtceu.machine.cooling_tower.output", "Distilled Water");
        provider.add("gtceu.gui.multiblock.max_power", "Max Voltage");
        provider.add("gtceu.gui.multiblock.cleanliness", "Cleanliness");
        provider.add("gtceu.gui.multiblock.clean_per_cycle", "Cleanliness per Cycle");
        provider.add("gtceu.gui.multiblock.energy_usage", "Energy Usage");
        provider.add("gtceu.gui.multiblock.energy_output", "Energy Output");
        provider.add("gtceu.gui.multiblock.on", "On");
        provider.add("gtceu.gui.multiblock.off", "Off");
        provider.add("gtceu.gui.multiblock.slot_empty", "Empty");
        provider.add("gtceu.gui.multiblock.energy", "Energy");
        provider.add("gtceu.gui.internal_energy", "Internal Energy");
        provider.add("gtceu.multiblock.large_boiler.throttle.label", "Throttle (%%)");
        provider.add("gtceu.multiblock.large_boiler.temperature.label", "Temperature");
        provider.add("gtceu.multiblock.large_boiler.steam_output.label", "Steam Output");
        provider.add("gtceu.multiblock.large_boiler.steam_buffer.label", "Steam Buffer");
        provider.add("gtceu.maintenance.configurable_duration.label", "Duration Multiplier");
        provider.add("gtceu.multiblock.large_miner.chunk_mode", "Chunk Mode");
        provider.add("gtceu.multiblock.large_miner.chunk_mode.locked", "Cannot be changed while working");
        provider.add("gtceu.multiblock.large_miner.enchantment", "Enchanted Book");
        provider.add("gtceu.multiblock.large_miner.enchantment.tooltip", "Insert an enchanted book to apply Fortune or Efficiency; Silk Touch and Fortune do not apply together");
        provider.add("gtceu.machine.maintenance_hatch.tape", "Tape");
        provider.add("gtceu.machine.maintenance_hatch.fix", "Maintenance");
        provider.add("gtceu.multiblock.large_miner.working_area", "Working Area");
        provider.add("gtceu.multiblock.large_miner.working_area_chunks", "%sx%s Chunks");
        provider.add("gtceu.gui.recipe_io.inputs", "Inputs");
        provider.add("gtceu.gui.recipe_io.outputs", "Outputs");
        provider.add("gtceu.gui.vein_drill.vein", "Vein: %s");
        provider.add("gtceu.gui.vein_drill.no_vein", "None below");
        provider.add("gtceu.gui.recipe_io.none", "No active recipe");
        provider.add("gtceu.gui.recipe_io.not_consumed", "Not consumed");
        provider.add("gtceu.gui.recipe_io.per_second", "%s/s");
        provider.add("gtceu.gui.recipe_io.exact", "Exact: %s");
        provider.add("gtceu.flow.amount", "%s mB");
        provider.add("gtceu.flow.issue.ok", "Normal");
        provider.add("gtceu.flow.issue.ok.desc", "The requirement for this cycle is met.");
        provider.add("gtceu.flow.issue.running", "Running");
        provider.add("gtceu.flow.issue.running.desc", "Running.");
        provider.add("gtceu.flow.issue.idle", "Idle");
        provider.add("gtceu.flow.issue.idle.desc", "Not running.");
        provider.add("gtceu.flow.issue.offline", "Unlinked");
        provider.add("gtceu.flow.issue.offline.desc", "The structure is not formed; its hatches cannot be read.");
        provider.add("gtceu.flow.issue.input_stocked", "Stocked");
        provider.add("gtceu.flow.issue.input_stocked.desc", "Stock is sufficient to start the cycle.");
        provider.add("gtceu.flow.issue.input_next_ok", "Next Ready");
        provider.add("gtceu.flow.issue.input_next_ok.desc", "This cycle's input is supplied; stock is sufficient for the next cycle.");
        provider.add("gtceu.flow.issue.output_active", "Outputting");
        provider.add("gtceu.flow.issue.output_active.desc", "Products are sent to the output hatches when the cycle ends.");
        provider.add("gtceu.flow.issue.output_clear", "Space OK");
        provider.add("gtceu.flow.issue.output_clear.desc", "The output hatches can hold the products of this cycle.");
        provider.add("gtceu.flow.issue.output_void_overflow", "Overflow Voiding");
        provider.add("gtceu.flow.issue.output_void_overflow.desc", "Overflowing products are voided.");
        provider.add("gtceu.flow.issue.output_voided", "Voiding All");
        provider.add("gtceu.flow.issue.output_voided.desc", "Output hatches are full. Products of this cycle are voided.");
        provider.add("gtceu.flow.issue.energy_active", "Supplying");
        provider.add("gtceu.flow.issue.energy_active.desc", "The energy hatches are powering the current cycle.");
        provider.add("gtceu.flow.issue.energy_ready", "Power Ready");
        provider.add("gtceu.flow.issue.energy_ready.desc", "Voltage, power and buffer all meet the recipe requirement.");
        provider.add("gtceu.flow.issue.no_input_hatch", "No Input Hatch");
        provider.add("gtceu.flow.issue.no_input_hatch.desc", "The structure has no input hatch that accepts fluids.");
        provider.add("gtceu.flow.issue.input_short", "Input Short");
        provider.add("gtceu.flow.issue.input_short.desc", "Stock is insufficient to start the cycle.");
        provider.add("gtceu.flow.issue.next_short", "Next Cycle Short");
        provider.add("gtceu.flow.issue.next_short.desc", "This cycle's input is supplied; stock is insufficient for the next cycle.");
        provider.add("gtceu.flow.issue.no_output_hatch", "No Output Hatch");
        provider.add("gtceu.flow.issue.no_output_hatch.desc", "The structure has no output hatch that accepts fluids.");
        provider.add("gtceu.flow.issue.output_full", "Output Full");
        provider.add("gtceu.flow.issue.output_full.desc", "The output hatches cannot hold the products of this cycle.");
        provider.add("gtceu.flow.issue.no_energy_hatch", "No Energy Hatch");
        provider.add("gtceu.flow.issue.no_energy_hatch.desc", "The structure has no energy hatch.");
        provider.add("gtceu.flow.issue.low_voltage", "Low Voltage");
        provider.add("gtceu.flow.issue.low_voltage.desc", "The energy hatch voltage tier is below the recipe requirement.");
        provider.add("gtceu.flow.issue.low_power", "Low Power");
        provider.add("gtceu.flow.issue.low_power.desc", "The maximum input power is below the recipe usage.");
        provider.add("gtceu.flow.issue.low_buffer", "Low Buffer");
        provider.add("gtceu.flow.issue.low_buffer.desc", "The energy buffer is below the usage per tick and is charging.");
        provider.add("gtceu.flow.issue.unformed", "Not Formed");
        provider.add("gtceu.flow.issue.unformed.desc", "The structure is not formed.");
        provider.add("gtceu.flow.issue.disabled", "Disabled");
        provider.add("gtceu.flow.issue.disabled.desc", "Working is disabled.");
        provider.add("gtceu.flow.issue.condition", "Condition Unmet");
        provider.add("gtceu.flow.issue.condition.desc", "A recipe condition is not met.");
        provider.add("gtceu.flow.issue.waiting", "Waiting");
        provider.add("gtceu.flow.issue.waiting.desc", "Waiting for conditions to recover.");
        provider.add("gtceu.flow.detail.required", "Required: %s");
        provider.add("gtceu.flow.detail.available", "Available: %s");
        provider.add("gtceu.flow.detail.produced", "Produced: %s");
        provider.add("gtceu.flow.detail.usage", "Usage: %s");
        provider.add("gtceu.flow.detail.power", "Max input: %s");
        provider.add("gtceu.flow.detail.tier", "Voltage tier: %s (requires %s)");
        provider.add("gtceu.flow.detail.buffer", "Buffer: %s");
        provider.add("gtceu.uipro.scroller.resize", "Drag: resize");
        provider.add("gtceu.uipro.scroller.lock", "Right-click: lock height (kept after reopening)");
        provider.add("gtceu.uipro.scroller.locked", "Height locked");
        provider.add("gtceu.uipro.scroller.unlock", "Right-click: unlock");
        provider.add("gtceu.uipro.stepper.at_min", "Already at the minimum");
        provider.add("gtceu.uipro.stepper.at_max", "Already at the maximum");
        provider.add("gtceu.uipro.adjuster.range", "Range: %s ~ %s");
        provider.add("gtceu.uipro.adjuster.step", "Step: %s");
        provider.add("gtceu.uipro.adjuster.step_modified", "Step: %s (%s)");
        provider.add("gtceu.uipro.adjuster.step_separator", ", ");
        provider.add("gtceu.uipro.adjuster.unbounded", "unlimited");
        provider.add("gtceu.uipro.percent_field.tooltip", "Adjusts a percentage: 100%% = ×1.00, 150%% = ×1.50");
        provider.add("gtceu.uipro.canvas.resize", "Drag: resize");
        provider.add("gtceu.uipro.canvas.lock", "Right-click: lock size (kept after reopening)");
        provider.add("gtceu.uipro.scene.controls", "Controls");
        provider.add("gtceu.uipro.scene.controls.hover", "With the cursor over the preview:");
        provider.add("gtceu.uipro.scene.controls.move", "%s %s %s %s: move forward, left, back, right");
        provider.add("gtceu.uipro.scene.controls.lift", "%s / %s: move up / down");
        provider.add("gtceu.uipro.scene.controls.sprint", "Hold %s: double movement speed");
        provider.add("gtceu.uipro.scene.controls.turn", "Drag with left button: turn the view");
        provider.add("gtceu.uipro.scene.controls.speed", "Scroll: change movement speed (shared by all previews)");
        provider.add("gtceu.structure_preview.minimap.tip", "Red dot: camera position. Click or drag to move the camera");
        provider.add("gtceu.uipro.canvas.locked", "Size locked");
        provider.add("gtceu.uipro.canvas.unlock", "Right-click: unlock");
        provider.add("gtceu.uipro.canvas.help.pan", "Drag with left or middle mouse, or hold %s%s%s%s: pan (Shift: faster)");
        provider.add("gtceu.uipro.canvas.help.zoom", "Scroll wheel: zoom around the cursor");
        provider.add("gtceu.uipro.canvas.zoom_in", "Zoom in");
        provider.add("gtceu.uipro.canvas.zoom_out", "Zoom out");
        provider.add("gtceu.uipro.canvas.fit", "Fit all");
        provider.add("gtceu.uipro.canvas.minimap", "Minimap (click or drag it to jump)");
        provider.add("gtceu.uipro.view.zoom_percent", "Current zoom. Click to fit the view. Scroll over the view to zoom, Shift + scroll to pan, drag to pan.");
        provider.add("gtceu.uipro.view.reset", "Reset view");
        provider.add("gtceu.uipro.view.zoom_distance", "Distance relative to the default view. Click to return to the default distance");
        provider.add("gtceu.uipro.view.zoom_locked", "Zoom locked");
        provider.add("gtceu.uipro.view.zoom_locked.hint", "The scroll wheel no longer zooms the view. Click to unlock");
        provider.add("gtceu.uipro.view.zoom_locked.reason", "Zoom is locked. Click the lock button to unlock");
        provider.add("gtceu.uipro.view.zoom_unlocked", "Zoom unlocked");
        provider.add("gtceu.uipro.view.zoom_unlocked.hint", "Click to lock, so the scroll wheel cannot change the zoom by accident");
        provider.add("gtceu.structure_preview.highlight", "Highlight part positions: positions that accept hatches, buses and other parts");
        provider.add("gtceu.gui.part_cells.title", "Show Part Positions in World");
        provider.add("gtceu.gui.part_cells.legend", "Green boxes: casings that can be replaced with hatches, buses and other parts; blue boxes: parts already placed");
        provider.add("gtceu.gui.part_cells.hint", "Click again to hide. Hidden automatically when you move away, the controller is removed or the structure breaks");
        provider.add("gtceu.gui.part_cells.hide", "Click to hide");
        provider.add("gtceu.gui.part_cells.not_formed", "The structure is not formed, so part positions cannot be determined");
        provider.add("gtceu.gui.part_cells.none", "This structure has no positions that accept parts");
        provider.add("gtceu.gui.part_cells.truncated", "Too many positions: showing the %s nearest to you (%s in total)");

        // 配方页（uipro）
        provider.add("gtceu.emi.recipe_detail.adjacent_fluid", "Adjacent Fluid Sources");
        provider.add("gtceu.emi.recipe_detail.dimension", "Dimension: %s");
        provider.add("gtceu.emi.recipe_detail.heating_coils", "Compatible Heating Coils");
        provider.add("gtceu.emi.recipe_detail.minimum_coil", "Coil: %s or higher");
        provider.add("gtceu.recipe.info.duration", "Duration");
        provider.add("gtceu.recipe.info.seconds", "%s s");
        provider.add("gtceu.recipe.info.total_eu", "Total");
        provider.add("gtceu.recipe.info.max_eu", "Max Total");
        provider.add("gtceu.recipe.info.eu_usage", "Usage");
        provider.add("gtceu.recipe.info.eu_generation", "Output");
        provider.add("gtceu.recipe.info.amperage", "Amperage");
        provider.add("gtceu.recipe.info.link", "Click to open");
        provider.add("gtceu.recipe.info.cwut", "Min. Computation");
        provider.add("gtceu.recipe.info.total_cwu", "Total Computation");
        provider.add("gtceu.recipe.info.overclock", "Overclock preview: change the voltage tier to see duration and power after overclocking (minimum: %s)");
        provider.add("gtceu.recipe.info.overclock_perfect", "Hold Shift while changing to preview perfect overclocking");
        provider.add("gtceu.recipe.info.shift_click", "Shift-click: %s");
        provider.add("gtceu.recipe.info.preview_tier", "Overclock preview");
        provider.add("gtceu.recipe.info.more", "+%s more");
        provider.add("gtceu.recipe.info.temperature", "Temp");
        provider.add("gtceu.recipe.info.kelvin", "%s K");
        provider.add("gtceu.recipe.info.coil", "Coil");
        provider.add("gtceu.recipe.info.requires", "Requires");
        provider.add("gtceu.recipe.info.eu_to_start", "To Start");
        provider.add("gtceu.recipe.info.adjacent_block", "Adjacent");
        provider.add("gtceu.recipe.info.adjacent_fluid", "Adjacent");
        provider.add("gtceu.recipe.info.fluid_source", "Fluid source");
        provider.add("gtceu.recipe.info.biome", "Biome");
        provider.add("gtceu.recipe.info.daytime", "Time");
        provider.add("gtceu.recipe.info.day", "Day");
        provider.add("gtceu.recipe.info.night", "Night");
        provider.add("gtceu.recipe.info.quest", "Quest done");
        provider.add("gtceu.recipe.info.quest_not_completed", "Quest not done");
        provider.add("gtceu.recipe.info.height", "Y");
        provider.add("gtceu.recipe.info.range", "%s ~ %s");
        provider.add("gtceu.recipe.info.rain", "Rain");
        provider.add("gtceu.recipe.info.thunder", "Thunder");
        provider.add("gtceu.recipe.info.at_least", "≥ %s");
        provider.add("gtceu.recipe.info.vent", "Vent");
        provider.add("gtceu.recipe.info.vent_clear", "Not blocked");
        provider.add("gtceu.recipe.info.research", "Research");
        provider.add("gtceu.gui.hatch.lock_on", "Fluid locked: only the locked fluid is accepted");
        provider.add("gtceu.gui.hatch.lock_off", "Fluid not locked");
        provider.add("gtceu.gui.hatch.stored", "Stored");
        provider.add("gtceu.gui.hatch.extract_stack", "Take out one stack");
        provider.add("gtceu.gui.inventory.sort", "Sort: merge identical items and order them by item ID");
        provider.add("gtceu.gui.hatch.capacity_limit", "Capacity limit");
        provider.add("gtceu.gui.hatch.capacity_limit.tooltip", "Stops accepting once this amount is stored; with overflow voiding on, the excess is destroyed");
        provider.add("gtceu.gui.hatch.amount_of", "%s / %s");
        provider.add("gtceu.gui.hatch.amount_of_unit", "%s / %s %s");
        provider.add("gtceu.gui.hatch.lock_need_empty", "Empty the tank to change the locked fluid");
        provider.add("gtceu.gui.steam_machine.steam", "Steam");
        provider.add("gtceu.gui.steam_machine.waiting", "Waiting: not enough steam, or the exhaust vent is blocked");

        provider.add("gtceu.gui.programmed_circuit_configuration", "Programmed Circuit Configuration");

        // Decor Stuff
        replace(provider, "block.gtceu.yellow_stripes_block.a", "Yellow Stripes Block");
        replace(provider, "block.gtceu.yellow_stripes_block.b", "Yellow Stripes Block");
        replace(provider, "block.gtceu.yellow_stripes_block.c", "Yellow Stripes Block");
        replace(provider, "block.gtceu.yellow_stripes_block.d", "Yellow Stripes Block");

        // Subtitles
        provider.add("gtceu.subtitle.boiler", "Boiler heating");
        provider.add("gtceu.subtitle.computation", "Computer beeps");
        provider.add("gtceu.subtitle.assembler", "Assembler constructing");
        provider.add("gtceu.subtitle.chainsaw", "Chainsaw revving");
        provider.add("gtceu.subtitle.compressor", "Compressor squeezing");
        provider.add("gtceu.subtitle.centrifuge", "Centrifuge spinning");
        provider.add("gtceu.subtitle.mortar", "Mortar crushing");
        provider.add("gtceu.subtitle.screwdriver", "Screwing");
        provider.add("gtceu.subtitle.saw", "Sawing");
        provider.add("gtceu.subtitle.miner", "Miner excavating");
        provider.add("gtceu.subtitle.turbine", "Turbine whizzing");
        provider.add("gtceu.subtitle.wrench", "Wrench rattling");
        provider.add("gtceu.subtitle.portal_opening", "Portal opens");
        provider.add("gtceu.subtitle.replicator", "Replicator copying");
        provider.add("gtceu.subtitle.arc", "Arcs buzzing");
        provider.add("gtceu.subtitle.combustion", "Combusting");
        provider.add("gtceu.subtitle.portable_scanner", "Scanning");
        provider.add("gtceu.subtitle.macerator", "Macerator crushing");
        provider.add("gtceu.subtitle.jet_engine", "Jet roaring");
        provider.add("gtceu.subtitle.spray_can", "Spraying");
        provider.add("gtceu.subtitle.spraycan_shake", "Spray can rattling");
        provider.add("gtceu.subtitle.mixer", "Mixer sloshing");
        provider.add("gtceu.subtitle.fire", "Fire crackling");
        provider.add("gtceu.subtitle.forge_hammer", "Forge Hammer thumping");
        provider.add("gtceu.subtitle.bath", "Bath fizzing");
        provider.add("gtceu.subtitle.soft_hammer", "Soft tap");
        provider.add("gtceu.subtitle.wirecutter", "Wire snipped");
        provider.add("gtceu.subtitle.chemical", "Chemical bubbling");
        provider.add("gtceu.subtitle.file", "File rasping");
        provider.add("gtceu.subtitle.portal_closing", "Portal closes");
        provider.add("gtceu.subtitle.motor", "Motor humming");
        provider.add("gtceu.subtitle.drill", "Drilling");
        provider.add("gtceu.subtitle.cut", "Cutter whirring");
        provider.add("gtceu.subtitle.furnace", "Furnace heating");
        provider.add("gtceu.subtitle.electrolyzer", "Electrolyzer sparking");
        provider.add("gtceu.subtitle.cooling", "Freezer humming");
        provider.add("gtceu.subtitle.plunger", "Plunger popping");
        provider.add("gtceu.subtitle.sus", "Sus...");
        provider.add("gtceu.subtitle.science", "s c i e n c e");
        provider.add("gtceu.subtitle.metal_pipe", "Destruction_Metal_Pole_L_Wave_2_0_0.wav");

        provider.add("effect.gtceu.weak_poison", "Weak Poison");

        provider.add("gtceu.tooltip.potion.header", "§6Contains effects:");
        provider.add("gtceu.tooltip.potion.each", "%s %s §7for§r %s §7ticks with a§r %s%% §7chance of happening§r");

        provider.add("gtceu.direction.tooltip.up", "Up");
        provider.add("gtceu.direction.tooltip.down", "Down");
        provider.add("gtceu.direction.tooltip.left", "Left");
        provider.add("gtceu.direction.tooltip.right", "Right");
        provider.add("gtceu.direction.tooltip.back", "Back");
        provider.add("gtceu.direction.tooltip.front", "Front");

        provider.add("gtceu.tooltip.status.trinary.false", "False");
        provider.add("gtceu.tooltip.status.trinary.true", "True");
        provider.add("gtceu.tooltip.status.trinary.unknown", "Unknown");
    }

    /**
     * Returns the sub-key consisting of the given key plus the given index.<br>
     * E.g.,<br>
     *
     * <pre>
     * <code>getSubKey("terminal.fluid_prospector.tier", 0)</code>
     * </pre>
     *
     * returns the <code>String</code>:
     *
     * <pre>
     * <code>
     * "terminal.fluid_prospector.tier.0"</code>
     * </pre>
     *
     * @param key   Base key of the sub-key.
     * @param index Index of the sub-key.
     * @return Sub-key consisting of key and index.
     */
    protected static String getSubKey(String key, int index) {
        return key + "." + index;
    }

    /**
     * Registers multiple values under the same key with a given provider.<br>
     * <br>
     * For example, a cumbersome way to add translations would be the following:<br>
     *
     * <pre>
     * <code>provider.add("terminal.fluid_prospector.tier.0", "radius size 1");
     * provider.add("terminal.fluid_prospector.tier.1", "radius size 2");
     * provider.add("terminal.fluid_prospector.tier.2", "radius size 3");</code>
     * </pre>
     *
     * Instead, <code>multiLang</code> can be used for the same result:
     *
     * <pre>
     * <code>multiLang(provider, "terminal.fluid_prospector.tier", "radius size 1", "radius size 2", "radius size 3");</code>
     * </pre>
     *
     * In situations requiring a large number of generated translations, the
     * following could be used instead, which
     * generates translations for 100 tiers:
     *
     * <pre>
     * <code>multiLang(provider, "terminal.fluid_prospector.tier", IntStream.of(100)
     *                 .map(i -> i + 1)
     *                 .mapToObj(Integer::toString)
     *                 .map(i -> "radius size " + i)
     *                 .toArray(String[]::new));</code>
     * </pre>
     *
     * @param provider The provider to add to.
     * @param key      Base key of the key-value-pairs. The real key for each
     *                 translation will be appended by ".0" for
     *                 the first, ".1" for the second, etc. This ensures that the
     *                 keys are unique.
     * @param values   All translation values.
     */
    protected static void multiLang(RegistrateLangProvider provider, String key, String... values) {
        for (var i = 0; i < values.length; i++) {
            provider.add(getSubKey(key, i), values[i]);
        }
    }

    /**
     * Gets all translation components from a multi lang's sub-keys.<br>
     * E.g., given a multi lang:
     *
     * <pre>
     * <code>multiLang(provider, "terminal.fluid_prospector.tier", "radius size 1", "radius size 2", "radius size 3");</code>
     * </pre>
     *
     * The following code can be used to print out the translations:
     *
     * <pre>
     * <code>for (var component : getMultiLang("terminal.fluid_prospector.tier")) {
     *     System.out.println(component.getString());
     * }</code>
     * </pre>
     *
     * Result:
     *
     * <pre>
     * <code>radius size 1
     * radius size 2
     * radius size 3</code>
     * </pre>
     *
     * @param key Base key of the multi lang. E.g. "terminal.fluid_prospector.tier".
     * @return Returns all translation components from a multi lang's sub-keys
     */
    public static List<MutableComponent> getMultiLang(String key) {
        var outputKeys = new ArrayList<String>();
        var i = 0;
        var next = getSubKey(key, i);
        while (Language.getInstance().has(next)) {
            outputKeys.add(next);
            next = getSubKey(key, ++i);
        }
        return outputKeys.stream().map(Component::translatable).collect(Collectors.toList());
    }

    /**
     * Gets all translation components from a multi lang's sub-keys. Supports
     * additional arguments for the translation
     * components.<br>
     * E.g., given a multi lang:
     *
     * <pre>
     * <code>multiLang(provider, "terminal.fluid_prospector.tier", "radius size 1", "radius size 2", "radius size 3");</code>
     * </pre>
     *
     * The following code can be used to print out the translations:
     *
     * <pre>
     * <code>for (var component : getMultiLang("terminal.fluid_prospector.tier")) {
     *     System.out.println(component.getString());
     * }</code>
     * </pre>
     *
     * Result:
     *
     * <pre>
     * <code>radius size 1
     * radius size 2
     * radius size 3</code>
     * </pre>
     *
     * @param key Base key of the multi lang. E.g. "terminal.fluid_prospector.tier".
     * @return Returns all translation components from a multi lang's sub-keys.
     */
    public static List<MutableComponent> getMultiLang(String key, Object... args) {
        var outputKeys = new ArrayList<String>();
        var i = 0;
        var next = getSubKey(key, i);
        while (Language.getInstance().has(next)) {
            outputKeys.add(next);
            next = getSubKey(key, ++i);
        }
        return outputKeys.stream().map(k -> Component.translatable(k, args)).collect(Collectors.toList());
    }

    /**
     * See {@link #getMultiLang(String)}. If no multiline key is available, get
     * single instead.
     *
     * @param key Base key of the multi lang. E.g. "terminal.fluid_prospector.tier".
     * @return Returns all translation components from a multi lang's sub-keys.
     */
    public static List<MutableComponent> getSingleOrMultiLang(String key) {
        List<MutableComponent> multiLang = getMultiLang(key);

        if (!multiLang.isEmpty()) {
            return multiLang;
        }

        return List.of(Component.translatable(key));
    }

    /**
     * Gets a single translation from a multi lang.
     *
     * @param key   Base key of the multi lang. E.g. "gtceu.gui.overclock.enabled".
     * @param index Index of the single translation. E.g. 3 would return
     *              "gtceu.gui.overclock.enabled.3".
     * @return Returns a single translation from a multi lang.
     */
    public static MutableComponent getFromMultiLang(String key, int index) {
        return Component.translatable(getSubKey(key, index));
    }

    /**
     * Gets a single translation from a multi lang. Supports additional arguments
     * for the translation component.
     *
     * @param key   Base key of the multi lang. E.g. "gtceu.gui.overclock.enabled".
     * @param index Index of the single translation. E.g. 3 would return
     *              "gtceu.gui.overclock.enabled.3".
     * @return Returns a single translation from a multi lang.
     */
    public static MutableComponent getFromMultiLang(String key, int index, Object... args) {
        return Component.translatable(getSubKey(key, index), args);
    }

    /**
     * Adds one key-value-pair to the given lang provider per line in the given
     * multiline (a multiline is a String
     * containing newline characters).<br>
     * Example:
     *
     * <pre>
     * <code>multilineLang(provider, "gtceu.gui.overclock.enabled", "Overclocking Enabled.\nClick to Disable");</code>
     * </pre>
     *
     * This results in the following translations:<br>
     *
     * <pre>
     * <code>"gtceu.gui.overclock.enabled.0": "Overclocking Enabled.",
     * "gtceu.gui.overclock.enabled.1": "Click to Disable",</code>
     * </pre>
     *
     * @param provider  The provider to add to.
     * @param key       Base key of the key-value-pair. The real key for each line
     *                  will be appended by ".0" for the
     *                  first line, ".1" for the second, etc. This ensures that the
     *                  keys are unique.
     * @param multiline The multiline string. It is a multiline because it contains
     *                  at least one newline character '\n'.
     */
    protected static void multilineLang(RegistrateLangProvider provider, String key, String multiline) {
        var lines = multiline.split("\n");
        multiLang(provider, key, lines);
    }

    private static final Field DATA_FIELD;

    static {
        try {
            DATA_FIELD = LanguageProvider.class.getDeclaredField("data");
            DATA_FIELD.setAccessible(true);
        } catch (NoSuchFieldException e) {
            throw new RuntimeException("Error replacing entry in datagen.", e);
        }
    }

    /**
     * Replace a value in a language provider's mappings
     *
     * @param provider the provider whose mappings should be modified
     * @param key      the key for the value
     * @param value    the value to use in place of the old one
     */
    public static void replace(@NotNull RegistrateLangProvider provider, @NotNull String key,
                               @NotNull String value) {
        try {
            // the regular lang mappings
            // noinspection unchecked
            Map<String, String> map = (Map<String, String>) DATA_FIELD.get(provider);
            map.put(key, value);
        } catch (IllegalAccessException e) {
            throw new RuntimeException("Error replacing entry in datagen.", e);
        }
    }

    private static void initIdleReasons(RegistrateLangProvider provider) {
        provider.add("gtceu.recipe_logic.no_recipe_found.desc", "No recipe can start with the current inputs.");
        provider.add("gtceu.recipe_logic.no_capabilities.desc", "The machine has no available inputs or outputs.");
        provider.add("gtceu.recipe_logic.insufficient_tier.desc", "The machine tier is below the recipe requirement.");
        provider.add("gtceu.recipe_logic.condition_fails.desc", "A recipe condition is not met.");
        provider.add("gtceu.recipe_logic.insufficient_in.desc", "The inputs are insufficient for this recipe.");
        provider.add("gtceu.recipe_logic.amount_not_enough.desc", "The available amount is below the requirement.");
        provider.add("gtceu.recipe_logic.unable_handle.desc", "The machine cannot handle this content.");
        provider.add("gtceu.recipe_logic.ordered_item.desc", "Items must be placed in the order required by the recipe.");
        provider.add("gtceu.recipe_logic.ordered_fluid.desc", "Fluids must be placed in the order required by the recipe.");
        provider.add("gtceu.recipe_logic.insufficient_out.desc", "The outputs cannot hold the products of this cycle.");
        provider.add("gtceu.recipe_logic.insufficient_fuel.desc", "The fuel is insufficient for this cycle.");
        provider.add("gtceu.multiblock.computation.not_enough_computation.desc", "The available computation is below the recipe requirement.");
        provider.add("gtceu.issue.no_energy.desc", "The stored energy is insufficient.");
        provider.add("gtceu.issue.maintenance.desc", "The structure has maintenance problems.");
        provider.add("gtceu.issue.muffler_obstructed.desc", "The front of the muffler hatch must be unobstructed.");
        provider.add("gtceu.issue.muffler_insufficient.desc", "The muffler hatch tier is below the requirement.");
        provider.add("gtceu.issue.rotor_obstructed.desc", "The front of the rotor holder must be unobstructed.");
        provider.add("gtceu.issue.rotor_missing", "No Rotor");
        provider.add("gtceu.issue.rotor_missing.desc", "No rotor is installed in the rotor holder.");
        provider.add("gtceu.issue.eu_short", "Energy Short");
        provider.add("gtceu.issue.eu_short.desc", "Requires %s.");
        provider.add("gtceu.issue.paused", "Paused");
        provider.add("gtceu.issue.paused.desc", "Working is paused.");
        provider.add("gtceu.issue.start_energy_short", "Startup Energy Short");
        provider.add("gtceu.issue.start_energy_short.desc", "Requires %s, stored %s.");
        provider.add("gtceu.issue.start_energy_capacity", "Energy Capacity Too Low");
        provider.add("gtceu.issue.start_energy_capacity.desc", "Startup requires %s, capacity %s.");
        provider.add("gtceu.issue.output_power_low", "Output Power Too Low");
        provider.add("gtceu.issue.output_power_low.desc", "Requires %s, maximum output %s.");
        provider.add("gtceu.issue.intake_obstructed", "Intake Obstructed");
        provider.add("gtceu.issue.intake_obstructed.desc", "The front of the intake casings must be unobstructed.");
        provider.add("gtceu.issue.no_lubricant", "No Lubricant");
        provider.add("gtceu.issue.no_lubricant.desc", "Lubricant is required to run.");
        provider.add("gtceu.issue.vent_blocked", "Vent Blocked");
        provider.add("gtceu.issue.vent_blocked.desc", "The steam vent is blocked.");
        provider.add("gtceu.issue.steam_short", "Steam Short");
        provider.add("gtceu.issue.steam_short.desc", "The stored steam is insufficient.");
        provider.add("gtceu.issue.no_sunlight", "No Sunlight");
        provider.add("gtceu.issue.no_sunlight.desc", "The top face needs a clear view of the sky during daytime without rain.");
        provider.add("gtceu.issue.not_applicable", "Recipe Not Applicable");
        provider.add("gtceu.issue.not_applicable.desc", "This recipe cannot run in this machine.");
        provider.add("gtceu.issue.no_energy_hatch", "No Energy Input");
        provider.add("gtceu.issue.no_energy_hatch.desc", "The machine has no energy input.");
        provider.add("gtceu.issue.miner_done", "Mining Complete");
        provider.add("gtceu.issue.miner_done.desc", "All ores in the working area have been mined.");
        provider.add("gtceu.issue.low_power", "Power Too Low");
        provider.add("gtceu.issue.low_power.desc", "Requires %s, maximum input %s.");
        provider.add("gtceu.issue.ui.waiting", "Waiting: %s");
        provider.add("gtceu.issue.ui.waiting.title", "Waiting");
        provider.add("gtceu.issue.ui.waiting.desc", "Waiting for the running conditions to recover.");
        provider.add("gtceu.issue.ui.state.waiting", "Waiting.");
    }
}
