package net.createplant.ponder;

import net.createplant.CreatePlant;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.minecraft.resources.ResourceLocation;

public class ElectrolysisPonderPlugin implements PonderPlugin {
    @Override
    public void registerSharedText(net.createmod.ponder.api.registration.SharedTextRegistrationHelper helper) {
        PonderText.register(helper);
    }

    @Override
    public String getModId() {
        return CreatePlant.MOD_ID;
    }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        var preparation = new java.util.ArrayList<ResourceLocation>();
        for (String name : java.util.List.of("cassiterite", "cassiterite_ore", "deepslate_cassiterite_ore", "crushed_raw_tin", "tin_ingot", "galena", "lead_ingot", "tailings_mud", "dilute_sulfuric_acid_bucket")) preparation.add(CreatePlant.location(name));
        helper.forComponents(preparation.toArray(ResourceLocation[]::new)).addStoryBoard("plant/ore_recovery", MetalRecoveryPonderScenes::preparation);
        helper.forComponents(CreatePlant.location("electrolysis_cell"), CreatePlant.location("electrolysis_cell_controller"), CreatePlant.location("electrolysis_electrode_head"),
            CreatePlant.location("iron_sulfate_solution_bucket"), CreatePlant.location("copper_sulfate_solution_bucket"), CreatePlant.location("zinc_sulfate_solution_bucket"), CreatePlant.location("tin_sulfate_solution_bucket"), CreatePlant.location("lead_chloride_solution_bucket"))
            .addStoryBoard("plant/electrowinning", MetalRecoveryPonderScenes::electrowinning);
        for (var pump : net.createplant.registry.CETransport.MATERIAL_PUMPS) {
            String id = pump.getId().getPath();
            String material = id.substring(0, id.length() - "_pump".length());
            helper.forComponents(pump.getId()).addStoryBoard("plant/material_pump",
                (scene, util) -> MaterialPumpPonderScenes.pump(scene, util, material));
        }
        helper.forComponents(CreatePlant.location("agricultural_sprayer"), CreatePlant.location("diluted_pesticide_bucket"))
            .addStoryBoard("plant/agricultural_sprayer_bearing", AgriculturalSprayerPonderScenes::bearing)
            .addStoryBoard("plant/agricultural_sprayer_gantry", AgriculturalSprayerPonderScenes::gantry)
            .addStoryBoard("plant/agricultural_sprayer_stationary", AgriculturalSprayerPonderScenes::stationary);
        helper.forComponents(CreatePlant.location("ammonium_nitrate"), CreatePlant.location("ammonium_sulfate"),
                CreatePlant.location("npk_fertilizer"), CreatePlant.location("phosphate_fertilizer"), CreatePlant.location("urea"))
            .addStoryBoard("plant/fertilizer_cycle", FertilizerPonderScenes::cycle);
        helper.forComponents(CreatePlant.location("quicklime"), CreatePlant.location("sodium_bicarbonate"),
                CreatePlant.location("sodium_carbonate"), CreatePlant.location("methanol_bucket"),
                CreatePlant.location("ammonium_chloride_liquor_bucket"))
            .addStoryBoard("plant/fertilizer_cycle", FertilizerPonderScenes::industry);
        helper.forComponents(CreatePlant.location("pipe_configurator"), com.simibubi.create.AllBlocks.FLUID_PIPE.getId())
            .addStoryBoard("plant/pipe_configurator", PipeConfiguratorPonderScenes::tool);
        helper.forComponents(CreatePlant.location("vault_hatch"), com.simibubi.create.AllBlocks.ITEM_VAULT.getId())
            .addStoryBoard("plant/vault_hatch", VaultHatchPonderScenes::hatch);
        helper.forComponents(CreatePlant.location("transmission_tower"), CreatePlant.location("high_voltage_cable"))
            .addStoryBoard("plant/transmission_tower", TransmissionTowerPonderScenes::connection);
        for (var tutorial : PlantTutorialCatalog.all()) if (tutorial.family() != null) {
            helper.forComponents(tutorial.components().stream().map(name -> name.contains(":") ? ResourceLocation.parse(name) : CreatePlant.location(name)).toArray(ResourceLocation[]::new))
                .addStoryBoard(tutorial.storyboard(), (scene, util) -> PlantPonderScenes.show(scene, util, tutorial));
        }
        helper.forComponents(CreatePlant.location("fluorite"))
            .addStoryBoard("plant/fluorite_sources", ForgingPonderScenes::fluorite);
        helper.forComponents(CreatePlant.location("gas_holder"))
            .addStoryBoard("plant/gas_bell",GasBellPonderScenes::bell);
        var liquidContainers = new java.util.ArrayList<ResourceLocation>();
        liquidContainers.add(CreatePlant.location("corrosion_resistant_bucket"));
        liquidContainers.add(CreatePlant.location("stainless_steel_bucket"));
        for (var liquid : net.createplant.registry.CEWorldFluids.entries()) if (liquid.bucket() != null)
            liquidContainers.add(CreatePlant.location(liquid.name() + "_bucket"));
        helper.forComponents(liquidContainers.toArray(ResourceLocation[]::new))
            .addStoryBoard("plant/world_liquids", WorldLiquidsPonderScenes::liquids);
        for (var tutorial : PlantTutorialCatalog.all()) if (tutorial.family() == null) {
            helper.forComponents(tutorial.components().stream().map(name -> name.contains(":") ? ResourceLocation.parse(name) : CreatePlant.location(name)).toArray(ResourceLocation[]::new))
                .addStoryBoard(tutorial.storyboard(), (scene, util) -> PlantPonderScenes.show(scene, util, tutorial));
        }
        var wetComponents = new java.util.ArrayList<ResourceLocation>();
        helper.forComponents(CreatePlant.location("steam_gasifier")).addStoryBoard("plant/entrained_gasifier", GasifierPonderScenes::processing);
        net.createplant.registry.CEWetProcessing.PARTS.values().forEach(block -> wetComponents.add(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block.get())));
        wetComponents.add(CreatePlant.location("stirred_tank"));wetComponents.add(CreatePlant.location("covered_stirred_tank"));wetComponents.add(CreatePlant.location("reactor_impeller"));wetComponents.add(CreatePlant.location("clarifier_center_drive"));
        helper.forComponents(wetComponents)
            .addStoryBoard("plant/wet_processing", WetProcessPonderScenes::processing)
            .addStoryBoard("plant/electrowinning", MetalRecoveryPonderScenes::electrowinning)
            .addStoryBoard("plant/two_phase_separation", WetProcessPonderScenes::twoPhase);
        helper.forComponents(CreatePlant.location("diorite_casing"))
            .addStoryBoard("plant/diorite_casing", DioriteCasingPonderScenes::building);

        helper.forComponents(CreatePlant.location("large_absorption_tower"))
            .addStoryBoard("plant/large_absorption_tower", AbsorptionTowerPonderScenes::large);
        helper.forComponents(CreatePlant.location("fractionating_column"), CreatePlant.location("naphtha_bucket"),
                CreatePlant.location("low_sulfur_diesel_bucket"))
            .addStoryBoard("plant/fractionating_column", FractionationPonderScenes::column);
        helper.forComponents(CreatePlant.location("fractionating_column"))
            .addStoryBoard("plant/fractionating_column_binary", FractionationPonderScenes::binary)
            .addStoryBoard("plant/fractionating_column_binary", FractionationPonderScenes::mixture);
        helper.forComponents(CreatePlant.location("fractionating_column"), CreatePlant.location("synthetic_crude_oil_bucket"),
                CreatePlant.location("synthetic_naphtha_bucket"), CreatePlant.location("ft_offgas_bucket"),
                CreatePlant.location("molten_paraffin_bucket"))
            .addStoryBoard("plant/fractionating_column", FractionationPonderScenes::synthetic);
        helper.forComponents(CreatePlant.location("fractionating_column"))
            .addStoryBoard("plant/fractionating_column_air", FractionationPonderScenes::air);
        helper.forComponents(
                CreatePlant.location("electrolysis_cell"),
                CreatePlant.location("electrolysis_cell_controller"),
                CreatePlant.location("electrolysis_electrode_head"),
                CreatePlant.location("asbestos_wrapped_electrode"),
                CreatePlant.location("nickel_electrode_plate"))
            .addStoryBoard("plant/electrolysis_cell", ElectrolysisCellPonderScenes::cells);
        helper.forComponents(CreatePlant.location("forced_draft_cooler"), CreatePlant.location("cooler_radiator"))
            .addStoryBoard("plant/forced_draft_cooler", ForcedDraftCoolerPonderScenes::cooler);
        helper.forComponents(
                CreatePlant.location("reciprocating_cylinder"),
                CreatePlant.location("reciprocating_compressor"))
            .addStoryBoard("chemistry/reciprocating_compressor", ReciprocatingPonderScenes::compressor);
        helper.forComponents(CreatePlant.location("centrifugal_compressor"))
            .addStoryBoard("chemistry/centrifugal_compressor", TurbomachinePonderScenes::compressor);
        helper.forComponents(CreatePlant.location("expansion_turbine"))
            .addStoryBoard("chemistry/expansion_turbine", TurbomachinePonderScenes::turbine);
        helper.forComponents(CreatePlant.location("reaction_tower"), CreatePlant.location("reactor_separator_core"), CreatePlant.location("iron_catalyst"),
                CreatePlant.location("oxidation_catalyst"), CreatePlant.location("cracking_catalyst"), CreatePlant.location("polymerization_catalyst"),
                CreatePlant.location("hydrotreating_catalyst"), CreatePlant.location("hydrocracking_catalyst"))
            .addStoryBoard("plant/reaction_tower", ReactionTowerPonderScenes::tower)
            .addStoryBoard("plant/reaction_tower_separator", ReactionTowerPonderScenes::separator);
        helper.forComponents(CreatePlant.location("reaction_tower"), CreatePlant.location("reactor_separator_core"), CreatePlant.location("yellowcake"))
            .addStoryBoard("plant/reaction_tower", ReactionTowerPonderScenes::trays);
        helper.forComponents(CreatePlant.location("reaction_tower"), CreatePlant.location("shift_catalyst_core"),
                CreatePlant.location("iron_ft_catalyst_core"), CreatePlant.location("cobalt_ft_catalyst_core"),
                CreatePlant.location("zsm5_catalyst_core"), CreatePlant.location("carbon_monoxide_bucket"),
                CreatePlant.location("btx_bucket"))
            .addStoryBoard("plant/reaction_tower", ReactionTowerPonderScenes::synthesis);
        helper.forComponents(CreatePlant.location("reaction_tower"), CreatePlant.location("platinum_zeolite_core"),
                CreatePlant.location("cumene_catalyst_core"), CreatePlant.location("phenolic_board"),
                CreatePlant.location("molded_polymer"), CreatePlant.location("synthetic_rubber"))
            .addStoryBoard("plant/reaction_tower", ReactionTowerPonderScenes::materials);
        helper.forComponents(CreatePlant.location("ammonia_separator"))
            .addStoryBoard("chemistry/ammonia_separator", AmmoniaSeparatorPonderScenes::separator);
        helper.forComponents(CreatePlant.location("flare_tip"),CreatePlant.location("stainless_steel_pipe"))
            .addStoryBoard("plant/flare_stack",FlarePonderScenes::flare);
        helper.forComponents(CreatePlant.location("stainless_steel_straight_pipe"))
            .addStoryBoard("plant/material_pump", StainlessStraightPipePonderScenes::straight);
        helper.forComponents(CreatePlant.location("smart_control_pipe"))
            .addStoryBoard("plant/smart_control_pipe", InstrumentPonderScenes::valve)
            .addStoryBoard("plant/smart_control_pipe", InstrumentPonderScenes::equalise);
        helper.forComponents(CreatePlant.location("instrument_panel"))
            .addStoryBoard("plant/instrument_panel", InstrumentPonderScenes::panel);
        helper.forComponents(CreatePlant.location("instrument_link"))
            .addStoryBoard("plant/instrument_link", InstrumentPonderScenes::instrumentLink);
        helper.forComponents(CreatePlant.location("dcs_terminal"))
            .addStoryBoard("plant/dcs_terminal", InstrumentPonderScenes::dcsTerminal);
        helper.forComponents(CreatePlant.location("instrument_board"))
            .addStoryBoard("plant/instrument_board", GraphicPanelPonderScenes::panel);
        helper.forComponents(CreatePlant.location("stainless_boiler"))
            .addStoryBoard("plant/horizontal_tank", HorizontalTankPonderScenes::stainless);
        helper.forComponents(CreatePlant.location("smart_boiler_controller"))
            .addStoryBoard("plant/horizontal_tank", HorizontalTankPonderScenes::controller);
        helper.forComponents(CreatePlant.location("molecular_sieve_adsorber"))
            .addStoryBoard("chemistry/molecular_sieve_adsorber", MolecularSieveAdsorberPonderScenes::adsorber);
        helper.forComponents(CreatePlant.location("plate_fin_heat_exchanger"))
            .addStoryBoard("chemistry/plate_fin_heat_exchanger", PlateFinHeatExchangerPonderScenes::exchanger);
        helper.forComponents(CreatePlant.location("direct_contact_cooler"))
            .addStoryBoard("chemistry/direct_contact_cooler", DirectContactCoolerPonderScenes::cooler);
        helper.forComponents(ResourceLocation.fromNamespaceAndPath("create", "nozzle"))
            .addStoryBoard("plant/material_pump", (scene,util)->MaterialPumpPonderScenes.pump(scene,util,"stainless_steel",true));
        helper.forComponents(CreatePlant.location("stirred_tank"))
            .addStoryBoard("plant/stirred_tank_vessel", StirredTankPonderScenes::vessel);
        helper.forComponents(CreatePlant.location("stirred_tank"), CreatePlant.location("sulfur_dioxide_bucket"))
            .addStoryBoard("plant/material_pump", StirredTankPonderScenes::sulfur);
        helper.forComponents(CreatePlant.location("stirred_tank"))
            .addStoryBoard("plant/stirred_tank_vessel_2x2", StirredTankPonderScenes::compactVessel);
        helper.forComponents(CreatePlant.location("stirred_tank"))
            .addStoryBoard("plant/stirred_tank_vessel", StirredTankPonderScenes::reactions);
        helper.forComponents(CreatePlant.location("vessel_stirrer"), CreatePlant.location("reactor_impeller"), CreatePlant.location("stirred_tank"))
            .addStoryBoard("plant/vessel_internals", StirredTankPonderScenes::internals);
        helper.forComponents(CreatePlant.location("quarry_drive"))
            .addStoryBoard("crane/quarry_frame", QuarryPonderScenes::quarryFrame);
        helper.forComponents(CreatePlant.location("stirred_tank"),CreatePlant.location("covered_stirred_tank"),CreatePlant.location("vessel_stirrer"))
            .addStoryBoard("plant/vessel_basin",VesselBasinPonderScenes::basin);
        helper.forComponents(CreatePlant.location("stirred_tank"))
            .addStoryBoard("plant/vessel_maintenance",VesselBasinPonderScenes::maintenance);




        helper.forComponents(CreatePlant.location("stirred_tank"), com.simibubi.create.AllBlocks.FLUID_TANK.getId(), CreatePlant.location("ethylene_glycol_bucket"))
            .addStoryBoard("plant/chemical_mixtures", MixturePonderScenes::mixing);
    }
}
