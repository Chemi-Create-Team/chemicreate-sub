package net.createkombinat.ponder;

import net.createkombinat.CreateKombinat;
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
        return CreateKombinat.MOD_ID;
    }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        var preparation = new java.util.ArrayList<ResourceLocation>();
        for (String name : java.util.List.of("cassiterite", "cassiterite_ore", "deepslate_cassiterite_ore", "crushed_raw_tin", "tin_ingot", "galena", "lead_ingot", "tailings_mud", "dilute_sulfuric_acid_bucket")) preparation.add(CreateKombinat.location(name));
        helper.forComponents(preparation.toArray(ResourceLocation[]::new)).addStoryBoard("plant/ore_recovery", MetalRecoveryPonderScenes::preparation);
        helper.forComponents(CreateKombinat.location("electrolysis_cell"), CreateKombinat.location("electrolysis_cell_controller"), CreateKombinat.location("electrolysis_electrode_head"),
            CreateKombinat.location("iron_sulfate_solution_bucket"), CreateKombinat.location("copper_sulfate_solution_bucket"), CreateKombinat.location("zinc_sulfate_solution_bucket"), CreateKombinat.location("tin_sulfate_solution_bucket"), CreateKombinat.location("lead_chloride_solution_bucket"))
            .addStoryBoard("plant/electrowinning", MetalRecoveryPonderScenes::electrowinning);
        for (var pump : net.createkombinat.registry.CETransport.MATERIAL_PUMPS) {
            String id = pump.getId().getPath();
            String material = id.substring(0, id.length() - "_pump".length());
            helper.forComponents(pump.getId()).addStoryBoard("plant/material_pump",
                (scene, util) -> MaterialPumpPonderScenes.pump(scene, util, material));
        }
        helper.forComponents(CreateKombinat.location("agricultural_sprayer"), CreateKombinat.location("diluted_pesticide_bucket"))
            .addStoryBoard("plant/agricultural_sprayer_bearing", AgriculturalSprayerPonderScenes::bearing)
            .addStoryBoard("plant/agricultural_sprayer_gantry", AgriculturalSprayerPonderScenes::gantry)
            .addStoryBoard("plant/agricultural_sprayer_stationary", AgriculturalSprayerPonderScenes::stationary);
        helper.forComponents(CreateKombinat.location("ammonium_nitrate"), CreateKombinat.location("ammonium_sulfate"),
                CreateKombinat.location("npk_fertilizer"), CreateKombinat.location("phosphate_fertilizer"), CreateKombinat.location("urea"))
            .addStoryBoard("plant/fertilizer_cycle", FertilizerPonderScenes::cycle);
        helper.forComponents(CreateKombinat.location("quicklime"), CreateKombinat.location("sodium_bicarbonate"),
                CreateKombinat.location("sodium_carbonate"), CreateKombinat.location("methanol_bucket"),
                CreateKombinat.location("ammonium_chloride_liquor_bucket"))
            .addStoryBoard("plant/fertilizer_cycle", FertilizerPonderScenes::industry);
        helper.forComponents(CreateKombinat.location("pipe_configurator"), com.simibubi.create.AllBlocks.FLUID_PIPE.getId())
            .addStoryBoard("plant/pipe_configurator", PipeConfiguratorPonderScenes::tool);
        helper.forComponents(CreateKombinat.location("vault_hatch"), com.simibubi.create.AllBlocks.ITEM_VAULT.getId())
            .addStoryBoard("plant/vault_hatch", VaultHatchPonderScenes::hatch);
        helper.forComponents(CreateKombinat.location("transmission_tower"), CreateKombinat.location("high_voltage_cable"))
            .addStoryBoard("plant/transmission_tower", TransmissionTowerPonderScenes::connection);
        for (var tutorial : PlantTutorialCatalog.all()) if (tutorial.family() != null) {
            helper.forComponents(tutorial.components().stream().map(name -> name.contains(":") ? ResourceLocation.parse(name) : CreateKombinat.location(name)).toArray(ResourceLocation[]::new))
                .addStoryBoard(tutorial.storyboard(), (scene, util) -> PlantPonderScenes.show(scene, util, tutorial));
        }
        helper.forComponents(CreateKombinat.location("fluorite"))
            .addStoryBoard("plant/fluorite_sources", ForgingPonderScenes::fluorite);
        helper.forComponents(CreateKombinat.location("gas_holder"))
            .addStoryBoard("plant/gas_bell",GasBellPonderScenes::bell);
        var liquidContainers = new java.util.ArrayList<ResourceLocation>();
        liquidContainers.add(CreateKombinat.location("corrosion_resistant_bucket"));
        liquidContainers.add(CreateKombinat.location("stainless_steel_bucket"));
        for (var liquid : net.createkombinat.registry.CEWorldFluids.entries()) if (liquid.bucket() != null)
            liquidContainers.add(CreateKombinat.location(liquid.name() + "_bucket"));
        helper.forComponents(liquidContainers.toArray(ResourceLocation[]::new))
            .addStoryBoard("plant/world_liquids", WorldLiquidsPonderScenes::liquids);
        for (var tutorial : PlantTutorialCatalog.all()) if (tutorial.family() == null) {
            helper.forComponents(tutorial.components().stream().map(name -> name.contains(":") ? ResourceLocation.parse(name) : CreateKombinat.location(name)).toArray(ResourceLocation[]::new))
                .addStoryBoard(tutorial.storyboard(), (scene, util) -> PlantPonderScenes.show(scene, util, tutorial));
        }
        var wetComponents = new java.util.ArrayList<ResourceLocation>();
        helper.forComponents(CreateKombinat.location("steam_gasifier")).addStoryBoard("plant/entrained_gasifier", GasifierPonderScenes::processing);
        net.createkombinat.registry.CEWetProcessing.PARTS.values().forEach(block -> wetComponents.add(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block.get())));
        wetComponents.add(CreateKombinat.location("stirred_tank"));wetComponents.add(CreateKombinat.location("covered_stirred_tank"));wetComponents.add(CreateKombinat.location("reactor_impeller"));wetComponents.add(CreateKombinat.location("clarifier_center_drive"));
        helper.forComponents(wetComponents)
            .addStoryBoard("plant/wet_processing", WetProcessPonderScenes::processing)
            .addStoryBoard("plant/electrowinning", MetalRecoveryPonderScenes::electrowinning)
            .addStoryBoard("plant/two_phase_separation", WetProcessPonderScenes::twoPhase);
        helper.forComponents(CreateKombinat.location("diorite_casing"))
            .addStoryBoard("plant/diorite_casing", DioriteCasingPonderScenes::building);

        helper.forComponents(CreateKombinat.location("large_absorption_tower"))
            .addStoryBoard("plant/large_absorption_tower", AbsorptionTowerPonderScenes::large);
        helper.forComponents(CreateKombinat.location("fractionating_column"), CreateKombinat.location("naphtha_bucket"),
                CreateKombinat.location("low_sulfur_diesel_bucket"))
            .addStoryBoard("plant/fractionating_column", FractionationPonderScenes::column);
        helper.forComponents(CreateKombinat.location("fractionating_column"))
            .addStoryBoard("plant/fractionating_column_binary", FractionationPonderScenes::binary)
            .addStoryBoard("plant/fractionating_column_binary", FractionationPonderScenes::mixture);
        helper.forComponents(CreateKombinat.location("fractionating_column"), CreateKombinat.location("synthetic_crude_oil_bucket"),
                CreateKombinat.location("synthetic_naphtha_bucket"), CreateKombinat.location("ft_offgas_bucket"),
                CreateKombinat.location("molten_paraffin_bucket"))
            .addStoryBoard("plant/fractionating_column", FractionationPonderScenes::synthetic);
        helper.forComponents(CreateKombinat.location("fractionating_column"))
            .addStoryBoard("plant/fractionating_column_air", FractionationPonderScenes::air);
        helper.forComponents(
                CreateKombinat.location("electrolysis_cell"),
                CreateKombinat.location("electrolysis_cell_controller"),
                CreateKombinat.location("electrolysis_electrode_head"),
                CreateKombinat.location("asbestos_wrapped_electrode"),
                CreateKombinat.location("nickel_electrode_plate"))
            .addStoryBoard("plant/electrolysis_cell", ElectrolysisCellPonderScenes::cells);
        helper.forComponents(CreateKombinat.location("forced_draft_cooler"), CreateKombinat.location("cooler_radiator"))
            .addStoryBoard("plant/forced_draft_cooler", ForcedDraftCoolerPonderScenes::cooler);
        helper.forComponents(
                CreateKombinat.location("reciprocating_cylinder"),
                CreateKombinat.location("reciprocating_compressor"))
            .addStoryBoard("chemistry/reciprocating_compressor", ReciprocatingPonderScenes::compressor);
        helper.forComponents(CreateKombinat.location("centrifugal_compressor"))
            .addStoryBoard("chemistry/centrifugal_compressor", TurbomachinePonderScenes::compressor);
        helper.forComponents(CreateKombinat.location("expansion_turbine"))
            .addStoryBoard("chemistry/expansion_turbine", TurbomachinePonderScenes::turbine);
        helper.forComponents(CreateKombinat.location("reaction_tower"), CreateKombinat.location("reactor_separator_core"), CreateKombinat.location("iron_catalyst"),
                CreateKombinat.location("oxidation_catalyst"), CreateKombinat.location("cracking_catalyst"), CreateKombinat.location("polymerization_catalyst"),
                CreateKombinat.location("hydrotreating_catalyst"), CreateKombinat.location("hydrocracking_catalyst"))
            .addStoryBoard("plant/reaction_tower", ReactionTowerPonderScenes::tower)
            .addStoryBoard("plant/reaction_tower_separator", ReactionTowerPonderScenes::separator);
        helper.forComponents(CreateKombinat.location("reaction_tower"), CreateKombinat.location("shift_catalyst_core"),
                CreateKombinat.location("iron_ft_catalyst_core"), CreateKombinat.location("cobalt_ft_catalyst_core"),
                CreateKombinat.location("zsm5_catalyst_core"), CreateKombinat.location("carbon_monoxide_bucket"),
                CreateKombinat.location("btx_bucket"))
            .addStoryBoard("plant/reaction_tower", ReactionTowerPonderScenes::synthesis);
        helper.forComponents(CreateKombinat.location("reaction_tower"), CreateKombinat.location("platinum_zeolite_core"),
                CreateKombinat.location("cumene_catalyst_core"), CreateKombinat.location("phenolic_board"),
                CreateKombinat.location("molded_polymer"), CreateKombinat.location("synthetic_rubber"))
            .addStoryBoard("plant/reaction_tower", ReactionTowerPonderScenes::materials);
        helper.forComponents(CreateKombinat.location("ammonia_separator"))
            .addStoryBoard("chemistry/ammonia_separator", AmmoniaSeparatorPonderScenes::separator);
        helper.forComponents(CreateKombinat.location("flare_tip"),CreateKombinat.location("stainless_steel_pipe"))
            .addStoryBoard("plant/flare_stack",FlarePonderScenes::flare);
        helper.forComponents(CreateKombinat.location("stainless_steel_straight_pipe"))
            .addStoryBoard("plant/material_pump", StainlessStraightPipePonderScenes::straight);
        helper.forComponents(CreateKombinat.location("smart_control_pipe"))
            .addStoryBoard("plant/smart_control_pipe", InstrumentPonderScenes::valve)
            .addStoryBoard("plant/smart_control_pipe", InstrumentPonderScenes::equalise);
        helper.forComponents(CreateKombinat.location("instrument_panel"))
            .addStoryBoard("plant/instrument_panel", InstrumentPonderScenes::panel);
        helper.forComponents(CreateKombinat.location("instrument_link"))
            .addStoryBoard("plant/instrument_link", InstrumentPonderScenes::instrumentLink);
        helper.forComponents(CreateKombinat.location("dcs_terminal"))
            .addStoryBoard("plant/dcs_terminal", InstrumentPonderScenes::dcsTerminal);
        helper.forComponents(CreateKombinat.location("instrument_board"))
            .addStoryBoard("plant/instrument_board", GraphicPanelPonderScenes::panel);
        helper.forComponents(CreateKombinat.location("stainless_boiler"))
            .addStoryBoard("plant/horizontal_tank", HorizontalTankPonderScenes::stainless);
        helper.forComponents(CreateKombinat.location("smart_boiler_controller"))
            .addStoryBoard("plant/horizontal_tank", HorizontalTankPonderScenes::controller);
        helper.forComponents(CreateKombinat.location("molecular_sieve_adsorber"))
            .addStoryBoard("chemistry/molecular_sieve_adsorber", MolecularSieveAdsorberPonderScenes::adsorber);
        helper.forComponents(CreateKombinat.location("plate_fin_heat_exchanger"))
            .addStoryBoard("chemistry/plate_fin_heat_exchanger", PlateFinHeatExchangerPonderScenes::exchanger);
        helper.forComponents(CreateKombinat.location("direct_contact_cooler"))
            .addStoryBoard("chemistry/direct_contact_cooler", DirectContactCoolerPonderScenes::cooler);
        helper.forComponents(ResourceLocation.fromNamespaceAndPath("create", "nozzle"))
            .addStoryBoard("plant/material_pump", (scene,util)->MaterialPumpPonderScenes.pump(scene,util,"stainless_steel",true));
        helper.forComponents(CreateKombinat.location("stirred_tank"))
            .addStoryBoard("plant/stirred_tank_vessel", StirredTankPonderScenes::vessel);
        helper.forComponents(CreateKombinat.location("stirred_tank"), CreateKombinat.location("sulfur_dioxide_bucket"))
            .addStoryBoard("plant/material_pump", StirredTankPonderScenes::sulfur);
        helper.forComponents(CreateKombinat.location("stirred_tank"))
            .addStoryBoard("plant/stirred_tank_vessel_2x2", StirredTankPonderScenes::compactVessel);
        helper.forComponents(CreateKombinat.location("stirred_tank"))
            .addStoryBoard("plant/stirred_tank_vessel", StirredTankPonderScenes::reactions);
        helper.forComponents(CreateKombinat.location("vessel_stirrer"), CreateKombinat.location("reactor_impeller"), CreateKombinat.location("stirred_tank"))
            .addStoryBoard("plant/vessel_internals", StirredTankPonderScenes::internals);
        helper.forComponents(CreateKombinat.location("quarry_drive"))
            .addStoryBoard("crane/quarry_frame", QuarryPonderScenes::quarryFrame);
        helper.forComponents(CreateKombinat.location("stirred_tank"),CreateKombinat.location("covered_stirred_tank"),CreateKombinat.location("vessel_stirrer"))
            .addStoryBoard("plant/vessel_basin",VesselBasinPonderScenes::basin);
        helper.forComponents(CreateKombinat.location("stirred_tank"))
            .addStoryBoard("plant/vessel_maintenance",VesselBasinPonderScenes::maintenance);




        helper.forComponents(CreateKombinat.location("stirred_tank"), com.simibubi.create.AllBlocks.FLUID_TANK.getId(), CreateKombinat.location("methanol_bucket"))
            .addStoryBoard("plant/chemical_mixtures", MixturePonderScenes::mixing);
    }
}
