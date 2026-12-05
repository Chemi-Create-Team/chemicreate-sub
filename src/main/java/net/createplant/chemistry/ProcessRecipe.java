package net.createplant.chemistry;

import java.util.*;
import com.simibubi.create.content.processing.recipe.HeatCondition;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import net.createplant.registry.*;
import net.createplant.registry.CEIsotopeGases;
import net.createplant.registry.CESharedChemicals;
import net.createplant.thermal.FluidForm;
import net.createplant.thermal.FluidIdentity;
import net.createplant.thermal.FluidRequirement;
import net.minecraft.world.item.*;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.fluids.FluidStack;
import static net.createplant.chemistry.ProcessModule.*;

/** Fixed batches with typed fluid inputs and Create heat-source requirements. */
public record ProcessRecipe(String id, ProcessModule module, int ticks,
    List<FluidStack> inputs, List<FluidStack> outputs, Item catalyst, HeatCondition requiredHeat,
    List<FluidRequirement> conditions, double reactionHeat) {
    /** {@code reactionHeat} is the joules one batch gives to what is in the machine (negative takes heat), from the enthalpy of reaction per mole of the key gas, counted at {@link Moles#PER_GAS_MILLIBUCKET} mol per mB. Zero where it is not given. A reaction vessel puts it into its contents; a reaction tower scales the rise of its beds by it. */
    public ProcessRecipe(String id,ProcessModule module,int ticks,List<FluidStack> inputs,List<FluidStack> outputs,Item catalyst,HeatCondition heat,List<FluidRequirement> conditions) {
        this(id,module,ticks,inputs,outputs,catalyst,heat,conditions,0);
    }
    public ProcessRecipe(String id,ProcessModule module,int ticks,List<FluidStack> inputs,List<FluidStack> outputs,Item catalyst,HeatCondition heat) {
        this(id,module,ticks,inputs,outputs,catalyst,heat,inputs.stream().map(f->FluidIdentity.requirement(f.getFluid())).toList());
    }
    public boolean accepts(int index, FluidStack actual) {
        return index>=0 && index<inputs.size() && actual.is(inputs.get(index).getFluid()) && conditions.get(index).matches(actual);
    }
    private static final List<java.util.function.Supplier<List<ProcessRecipe>>> ADDON = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** Addons add recipes before the first {@link #all()} call; the supplier runs once when the list is built. */
    public static void register(java.util.function.Supplier<List<ProcessRecipe>> recipes) { ADDON.add(recipes); }
    public static List<ProcessRecipe> all() { return Recipes.ALL; }
    private record Charge(FluidStack stack, FluidRequirement condition) { }
    private static Charge f(net.createplant.thermal.FluidForm form,int amount) { return new Charge(form.stack(amount),form.requirement()); }
    private static Charge f(Fluid fluid,int amount) { return new Charge(new FluidStack(fluid,amount),FluidIdentity.requirement(fluid)); }
    private static ProcessRecipe r(String id, ProcessModule kind, int ticks, List<Charge> in, List<Charge> out) {
        return new ProcessRecipe(id,kind,ticks,in.stream().map(Charge::stack).toList(),out.stream().map(Charge::stack).toList(),
            Items.AIR,HeatCondition.NONE,in.stream().map(Charge::condition).toList());
    }
    private static ProcessRecipe wash(String id, Fluid gas, Fluid liquor) {
        return r(id, ABSORPTION_TRAYS, 100, List.of(f(gas,250),f(CEChlorAlkali.CAUSTIC_SODA.get(),250)),List.of(f(liquor,500)));
    }
    private ProcessRecipe catalyst(Item item) { return new ProcessRecipe(id,module,ticks,inputs,outputs,item,requiredHeat,conditions,reactionHeat); }
    private ProcessRecipe heat(HeatCondition heat) { return new ProcessRecipe(id,module,ticks,inputs,outputs,catalyst,heat,conditions,reactionHeat); }
    /** The heat of a batch in heat units (kJ) from the key gas it uses (mB) and the enthalpy of reaction per mole of it (J/mol), on the gas mole basis. */
    private ProcessRecipe reaction(int keyGasMillibuckets,double joulesPerMole) { return new ProcessRecipe(id,module,ticks,inputs,outputs,catalyst,requiredHeat,conditions,net.createplant.chemistry.Moles.gas(keyGasMillibuckets)*joulesPerMole/1000); }
    public boolean heatAllowed(HeatLevel level) { return requiredHeat.testBlazeBurner(level); }
    private static final class Recipes {
        static final List<ProcessRecipe> ALL = java.util.stream.Stream.of(
            legacy(), SynthesisProcesses.load("synthetic_fuels"), SynthesisProcesses.load("downstream_materials"),
            ADDON.stream().flatMap(supplier -> supplier.get().stream()).toList())
            .flatMap(List::stream).toList();

        private static List<ProcessRecipe> legacy() {
            return List.of(
            r("recover_carbon_monoxide",FRACTION_SEPARATOR,60,List.of(f(CEFluids.CONVERTER_GAS.get(),1000)),List.of(f(CEProcessFluids.CARBON_MONOXIDE.get(),1000))),
            r("separate_water_gas",FRACTION_SEPARATOR,80,List.of(f(CEProcessFluids.WATER_GAS.get(),1000)),
                List.of(f(CEProcessFluids.CARBON_MONOXIDE.get(),500),f(CEFluids.HYDROGEN_GAS.get(),500))),
            r("synthesize_methanol",REACTION_VESSEL,120,List.of(f(CEProcessFluids.CARBON_MONOXIDE.get(),500),f(FluidForm.COMPRESSED_HYDROGEN,500)),
                List.of(f(CEProcessFluids.METHANOL.get(),250))).catalyst(CEItems.HYDROTREATING_CATALYST.get()).heat(HeatCondition.HEATED).reaction(500,90600),
            r("oxidize_carbon_monoxide",REACTION_VESSEL,100,List.of(f(CEProcessFluids.CARBON_MONOXIDE.get(),1000),f(CEFluids.OXYGEN_GAS.get(),500)),List.of(f(CEProcessFluids.CARBON_DIOXIDE.get(),1000))).catalyst(CEItems.OXIDATION_CATALYST.get()).reaction(1000,283000),
            r("concentrate_heavy_water",GAS_CENTRIFUGE,200,List.of(f(Fluids.WATER,1000)),List.of(f(CEIsotopeGases.HEAVY_WATER.get(),10),f(CEIsotopeGases.DEPLETED_WATER.get(),990))),
            r("recover_helium",GAS_CENTRIFUGE,200,List.of(f(CEIsotopeGases.HELIUM_FEED.get(),1000)),List.of(f(CEIsotopeGases.HELIUM_GAS.get(),750),f(CEFluids.NITROGEN_GAS.get(),250))),
            r("synthesize_ammonia",CATALYST_UNIT,100,List.of(f(FluidForm.COMPRESSED_SYNTHESIS_FEED,10000)),List.of(f(FluidForm.HOT_SYNTHESIS_MIXTURE,9000))).catalyst(CEItems.IRON_CATALYST.get()).heat(HeatCondition.HEATED).reaction(2500,92400),
            r("flash_hot_coolant",GAS_LIQUID_SEPARATOR,5,List.of(f(FluidForm.HOT_REACTOR_COOLANT,12000)),List.of(f(FluidForm.PRESSURISED_WATER,11000),f(FluidForm.HIGH_PRESSURE_STEAM,net.createplant.thermal.Steam.mb(1000)))),
            r("separate_ammonia",GAS_LIQUID_SEPARATOR,60,List.of(f(CEProcessFluids.COLD_SYNTHESIS_MIXTURE.get(),9000)),List.of(f(FluidForm.LIQUID_AMMONIA,1),f(FluidForm.COMPRESSED_SYNTHESIS_FEED,8000))),
            r("oxidize_ammonia",REACTION_VESSEL,100,List.of(f(CEFluids.AMMONIA_GAS.get(),100),f(CEFluids.OXYGEN_GAS.get(),125)),List.of(f(FluidForm.HOT_NITRIC_OXIDE_MIXTURE,250))).catalyst(CEItems.OXIDATION_CATALYST.get()).reaction(100,226000),
            r("separate_nitric_oxide",FRACTION_SEPARATOR,60,List.of(f(CEProcessFluids.COLD_NITRIC_OXIDE_MIXTURE.get(),250)),List.of(f(CEOstwaldFluids.NITRIC_OXIDE.get(),100),f(Fluids.WATER,150))),
            r("oxidize_nitric_oxide",REACTION_VESSEL,100,List.of(f(CEOstwaldFluids.NITRIC_OXIDE.get(),100),f(CEFluids.OXYGEN_GAS.get(),50)),List.of(f(CEOstwaldFluids.NITROGEN_DIOXIDE.get(),100))).reaction(100,57000),
            // Ostwald absorption, 3 NO2 + H2O -> 2 HNO3 + NO: the nitric oxide is oxidised and sent round again.
            r("absorb_nitric_acid",ABSORPTION_TRAYS,100,List.of(f(CEOstwaldFluids.NITROGEN_DIOXIDE.get(),300),f(Fluids.WATER,100)),List.of(f(CEFluids.NITRIC_ACID.get(),200),f(CEOstwaldFluids.NITRIC_OXIDE.get(),100))),
            r("absorb_sulfuric_acid",ABSORPTION_TRAYS,100,List.of(f(CESharedChemicals.SULFUR_TRIOXIDE.get(),250),f(Fluids.WATER,250)),List.of(f(CESharedChemicals.SULFURIC_ACID.get(),250))),
            r("absorb_sulfurous_acid",ABSORPTION_TRAYS,100,List.of(f(CESharedChemicals.SULFUR_DIOXIDE.get(),250),f(Fluids.WATER,250)),List.of(f(CESharedChemicals.SULFUROUS_ACID.get(),250))),
            r("absorb_hydrochloric_acid",ABSORPTION_TRAYS,100,List.of(f(CEChlorAlkali.HYDROGEN_CHLORIDE.get(),500),f(Fluids.WATER,500)),List.of(f(CEChlorAlkali.HYDROCHLORIC_ACID.get(),1000))),
            wash("wash_sulfur_dioxide", CESharedChemicals.SULFUR_DIOXIDE.get(), CEWaterTreatment.SULFUR_SCRUBBER_LIQUOR.get()),
            wash("wash_hydrogen_sulfide", CEProcessFluids.HYDROGEN_SULFIDE.get(), CEWaterTreatment.SULFUR_SCRUBBER_LIQUOR.get()),
            wash("wash_hydrogen_chloride", CEChlorAlkali.HYDROGEN_CHLORIDE.get(), CEWaterTreatment.NEUTRALIZED_WASTEWATER.get()),
            wash("wash_chlorine", CEChlorAlkali.CHLORINE.get(), CEWaterTreatment.NEUTRALIZED_WASTEWATER.get()),
            wash("wash_hydrogen_fluoride", CESharedChemicals.HYDROGEN_FLUORIDE.get(), CEWaterTreatment.NEUTRALIZED_WASTEWATER.get()),
            r("wash_raw_process_gas", ABSORPTION_TRAYS, 100, List.of(f(CESafety.RAW_PROCESS_GAS.get(),250),f(Fluids.WATER,250)),
                List.of(f(CEWaterTreatment.NEUTRALIZED_WASTEWATER.get(),250))),
            r("wash_resin_process_vapor", ABSORPTION_TRAYS, 100, List.of(f(CEWaterTreatment.RESIN_PROCESS_VAPOR.get(),250),f(Fluids.WATER,750)),
                List.of(f(CEWaterTreatment.NEUTRALIZED_WASTEWATER.get(),1000))),
            r("distill_crude",FRACTION_SEPARATOR,100,List.of(f(FluidForm.PREHEATED_CRUDE_OIL,1000)),List.of(f(CEPetroFluids.GASOLINE.get(),350),f(CEPetroFluids.DIESEL.get(),350),f(CEPetroFluids.HEAVY_OIL.get(),100),f(CEPetroFluids.NAPHTHA.get(),100),f(CEPetroFluids.LUBRICATING_OIL.get(),100))),
            r("crack_naphtha",REACTION_VESSEL,120,List.of(f(CEPetroFluids.NAPHTHA.get(),200),f(Fluids.WATER,100)),List.of(f(FluidForm.HOT_OLEFINS,200),f(Fluids.WATER,100))).catalyst(CEItems.CRACKING_CATALYST.get()).heat(HeatCondition.SUPERHEATED),
            r("separate_olefins",FRACTION_SEPARATOR,60,List.of(f(CEProcessFluids.COOLED_OLEFINS.get(),200)),List.of(f(CEPetroFluids.ETHYLENE.get(),150),f(CEPetroFluids.PROPYLENE.get(),50))),
            r("distill_slime_coolant",FRACTION_SEPARATOR,80,List.of(f(CEProcessFluids.SLIME_COOLANT_FEED.get(),1000)),List.of(f(Fluids.WATER,250),f(CEProcessFluids.SLIME_COOLANT.get(),750))),
            r("polymerize_ethylene",REACTION_VESSEL,100,List.of(f(CEPetroFluids.ETHYLENE.get(),250)),List.of(f(CEProcessFluids.MOLTEN_POLYETHYLENE.get(),250))).catalyst(CEItems.POLYMERIZATION_CATALYST.get()).heat(HeatCondition.HEATED),
            r("polymerize_propylene",REACTION_VESSEL,100,List.of(f(CEPetroFluids.PROPYLENE.get(),250)),List.of(f(CEProcessFluids.MOLTEN_POLYPROPYLENE.get(),250))).catalyst(CEItems.POLYMERIZATION_CATALYST.get()).heat(HeatCondition.HEATED),
            // Hydrodesulfurization over cobalt-molybdenum: the sulfur leaves as hydrogen sulfide, one hydrogen taken for each.
            r("hydrotreat_diesel",REACTION_VESSEL,120,List.of(f(CEPetroFluids.DIESEL.get(),1000),f(FluidForm.COMPRESSED_HYDROGEN,600)),List.of(f(FluidForm.HOT_HYDROTREATER_EFFLUENT,1000))).catalyst(CEItems.HYDROTREATING_CATALYST.get()).heat(HeatCondition.HEATED),
            r("separate_hydrotreater_effluent",FRACTION_SEPARATOR,60,List.of(f(CEProcessFluids.COOLED_HYDROTREATER_EFFLUENT.get(),1000)),List.of(f(CEProcessFluids.LOW_SULFUR_DIESEL.get(),1000),f(CEProcessFluids.HYDROGEN_SULFIDE.get(),500),f(CEFluids.HYDROGEN_GAS.get(),100))),
            // Mild hydrocracking over nickel-molybdenum on zeolite: the heavy oil breaks into lighter, sulfur-free cuts and swells in volume.
            r("hydrocrack_heavy_oil",REACTION_VESSEL,160,List.of(f(CEPetroFluids.HEAVY_OIL.get(),1000),f(FluidForm.COMPRESSED_HYDROGEN,1000)),List.of(f(FluidForm.HOT_HYDROCRACKER_EFFLUENT,1000))).catalyst(CEItems.HYDROCRACKING_CATALYST.get()).heat(HeatCondition.SUPERHEATED),
            r("separate_hydrocracker_effluent",FRACTION_SEPARATOR,80,List.of(f(CEProcessFluids.COOLED_HYDROCRACKER_EFFLUENT.get(),1000)),List.of(f(CEProcessFluids.LOW_SULFUR_DIESEL.get(),600),f(CEPetroFluids.NAPHTHA.get(),450),f(CEProcessFluids.HYDROGEN_SULFIDE.get(),250),f(CEFluids.HYDROGEN_GAS.get(),200))),
            // Ethylene oxide: partial oxidation of ethylene; the oxidation catalyst stands in for silver.
            r("oxidize_ethylene",REACTION_VESSEL,100,List.of(f(CEPetroFluids.ETHYLENE.get(),200),f(CEFluids.OXYGEN_GAS.get(),100)),List.of(f(CEProcessFluids.ETHYLENE_OXIDE.get(),200))).catalyst(CEItems.OXIDATION_CATALYST.get()).heat(HeatCondition.HEATED).reaction(200,105000),
            r("oxidize_sulfur_dioxide",REACTION_VESSEL,100,List.of(f(CESharedChemicals.SULFUR_DIOXIDE.get(),100),f(CEFluids.OXYGEN_GAS.get(),50)),List.of(f(CESharedChemicals.SULFUR_TRIOXIDE.get(),100))).catalyst(CEItems.OXIDATION_CATALYST.get()).reaction(100,98900)
            );
        }
    }
}
