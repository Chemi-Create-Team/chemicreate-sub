package net.createplant.registry;

import java.util.function.UnaryOperator;
import net.createplant.CreatePlant;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.registries.*;

/** Process fluids shared by the refinery and chemical equipment. */
public final class CEProcessFluids {
    private static final DeferredRegister<FluidType> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, CreatePlant.MOD_ID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, CreatePlant.MOD_ID);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> SYNTHESIS_GAS = stream("synthesis_gas");
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> WATER_GAS = stream("water_gas");
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> COLD_SYNTHESIS_MIXTURE = stream("cold_synthesis_mixture");
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> WASTEWATER = stream("wastewater");
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> COLD_NITRIC_OXIDE_MIXTURE = stream("cold_nitric_oxide_mixture");
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> COOLED_OLEFINS = stream("cooled_olefins");
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> MOLTEN_POLYETHYLENE = stream("molten_polyethylene");
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> MOLTEN_POLYPROPYLENE = stream("molten_polypropylene");
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> COOLED_HYDROTREATER_EFFLUENT = stream("cooled_hydrotreater_effluent");
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> LOW_SULFUR_DIESEL = stream("low_sulfur_diesel");
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> HYDROGEN_SULFIDE = stream("hydrogen_sulfide");
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> ETHYLENE_OXIDE = stream("ethylene_oxide");
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> ETHYLENE_GLYCOL = stream("ethylene_glycol");
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> ANTIFREEZE = stream("antifreeze");
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> CARBON_MONOXIDE = stream("carbon_monoxide");
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> CARBON_DIOXIDE = stream("carbon_dioxide");
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> COOLED_HYDROCRACKER_EFFLUENT = stream("cooled_hydrocracker_effluent");
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> SLIME_COOLANT_FEED = stream("slime_coolant_feed", 0xFF729649);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> SLIME_COOLANT = stream("slime_coolant", 0xFF409D86);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> METHANOL = stream("methanol", 0xCCD9EAE9);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> AMMONIUM_CHLORIDE_LIQUOR = stream("ammonium_chloride_liquor", 0xD2D8D1B3);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> PURIFIED_SYNGAS = stream("purified_syngas", 0xD0AFC9CC);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> SYNTHETIC_CRUDE_OIL = stream("synthetic_crude_oil", 0xFF524333);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> FT_OFFGAS = stream("ft_offgas", 0xDDBECAA4);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> SYNTHETIC_NAPHTHA = stream("synthetic_naphtha", 0xFFF0D694);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> MOLTEN_PARAFFIN = stream("molten_paraffin", 0xFFE6D9B1);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> BTX = stream("btx", 0xFFE0A66C);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> BENZENE = stream("benzene", 0xFFE8D5A5);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> TOLUENE = stream("toluene", 0xFFC2AB8F);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> XYLENE = stream("xylene", 0xFFCAA28B);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> ETHYLBENZENE = stream("ethylbenzene", 0xFFC49B61);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> STYRENE = stream("styrene", 0xFFD2BB82);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> BUTADIENE = stream("butadiene", 0xD8AEC5AE);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> CUMENE = stream("cumene", 0xFFBC985A);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> CUMENE_PROCESS_LIQUOR = stream("cumene_process_liquor", 0xFFBD986A);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> PHENOL = stream("phenol", 0xFFD9A2A4);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> ACETONE = stream("acetone", 0xFFE1DCB6);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> FORMALDEHYDE_SOLUTION = stream("formaldehyde_solution", 0xFFD2D7AF);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> CHLOROBENZENE = stream("chlorobenzene", 0xFFC1CF9C);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> CHLOROTOLUENE = stream("chlorotoluene", 0xFFAABB8D);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> HEXANE = stream("hexane", 0xFFDDDFBE);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> RECOVERED_SOLVENT = stream("recovered_solvent", 0xFFC0C1A3);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> LIQUID_FERTILIZER = stream("liquid_fertilizer", 0xFF8EA660);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> CROP_PROTECTANT = stream("crop_protectant", 0xFF927B9E);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> DILUTED_PESTICIDE = stream("diluted_pesticide", 0xFFB7A6BF);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> SYNTHETIC_GASOLINE = stream("synthetic_gasoline", 0xFFF2D58A);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> LEADED_GASOLINE = stream("leaded_gasoline", 0xFFF0A59A);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> ETHYL_CHLORIDE = stream("ethyl_chloride", 0xAAE6EEF0);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> TETRAETHYL_LEAD = stream("tetraethyl_lead", 0xFFE8DE8A, 1650);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> MOLTEN_SALT = stream("molten_salt", 0xFFF4E6C8, 1550);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> MOLTEN_SODIUM = stream("molten_sodium", 0xFFC9CED6, 930);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> LEAD_EXHAUST = stream("lead_exhaust", 0xCC7A7D80);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> SYNTHETIC_LATEX = stream("synthetic_latex", 0xFFEDEBE0);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> HEALING_EXTRACT = stream("healing_extract", 0xFFD8405A);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> SWIFTNESS_EXTRACT = stream("swiftness_extract", 0xFF7CAFC6);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> FIRE_RESISTANCE_EXTRACT = stream("fire_resistance_extract", 0xFFE49A3A);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> NIGHT_VISION_EXTRACT = stream("night_vision_extract", 0xFF1F1FA1);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> REGENERATION_EXTRACT = stream("regeneration_extract", 0xFFCD5CAB);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> STRENGTH_EXTRACT = stream("strength_extract", 0xFF932423);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> WATER_BREATHING_EXTRACT = stream("water_breathing_extract", 0xFF2E5299);
    private CEProcessFluids() { }
    public static void register(IEventBus bus) { TYPES.register(bus); FLUIDS.register(bus); }
    private static DeferredHolder<Fluid, BaseFlowingFluid.Source> stream(String name) {
        int color = name.contains("crude") ? 0xFF382E24 : name.contains("naphtha") ? 0xFFCAC3A0
            : name.contains("molten_") ? 0xFFDBD8BC : name.contains("diesel") || name.contains("hydrotreater") ? 0xFFD9C77E
            : name.contains("heavy_oil") ? 0xFF3A3026 : name.contains("hydrocracker") ? 0xFFB9A05A
            : name.equals("wastewater") ? 0xFF6F7357 : name.equals("liquid_nitrogen") ? 0xBBD4E4EA
            : name.equals("antifreeze") ? 0xEE5FD38A : name.contains("glycol") ? 0xEEE6EEF0 : 0xBBD3DFDB;
        return stream(name, color);
    }
    private static DeferredHolder<Fluid, BaseFlowingFluid.Source> stream(String name, int color) {
        return stream(name, color, name.equals("liquid_nitrogen") ? 808 : 1000);
    }
    private static DeferredHolder<Fluid, BaseFlowingFluid.Source> stream(String name, int color, int density) {
        return new PlantFluid(TYPES, FLUIDS, name, color, () -> FluidType.Properties.create()
            .descriptionId("fluid." + CreatePlant.MOD_ID + "." + name).supportsBoating(false)
            .temperature((int) Math.round(net.createplant.transport.FluidHazards.named(name).kelvin()))
            .density(net.createplant.transport.FluidHazards.named(name).gas() ? -1 : density), UnaryOperator.identity()).source;
    }
}
