package net.createkombinat.chemistry;

import java.util.*;
import com.simibubi.create.content.processing.recipe.HeatCondition;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import net.createkombinat.registry.*;
import net.createkombinat.registry.CESharedChemicals;
import net.createkombinat.thermal.FluidForm;
import net.createkombinat.thermal.FluidIdentity;
import net.createkombinat.thermal.PhaseChange;
import net.createkombinat.thermal.FluidRequirement;
import net.minecraft.world.item.*;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.fluids.FluidStack;
import static net.createkombinat.chemistry.ProcessModule.*;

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
    /** Consumed through the tower's top item port, once per batch. */
    public List<ItemStack> solids() {
        return id.equals("chlorinate_rutile")
            ? List.of(new ItemStack(CEMetals.RUTILE_POWDER.get()), new ItemStack(CEItems.CARBON_POWDER.get(), 2))
            : List.of();
    }
    public boolean accepts(int index, FluidStack actual) {
        return index>=0 && index<inputs.size() && actual.is(inputs.get(index).getFluid()) && conditions.get(index).matches(actual);
    }
    private static final List<java.util.function.Supplier<List<ProcessRecipe>>> ADDON = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** Addons add recipes before the first {@link #all()} call; the supplier runs once when the list is built. */
    public static void register(java.util.function.Supplier<List<ProcessRecipe>> recipes) { ADDON.add(recipes); }
    public static List<ProcessRecipe> all() { return Recipes.ALL; }
    private record Charge(FluidStack stack, FluidRequirement condition) { }
    private static Charge f(net.createkombinat.thermal.FluidForm form,int amount) { return new Charge(form.stack(amount),form.requirement()); }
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
    private ProcessRecipe reaction(int keyGasMillibuckets,double joulesPerMole) { return new ProcessRecipe(id,module,ticks,inputs,outputs,catalyst,requiredHeat,conditions,net.createkombinat.chemistry.Moles.gas(keyGasMillibuckets)*joulesPerMole/1000); }
    public boolean heatAllowed(HeatLevel level) { return requiredHeat.testBlazeBurner(level); }
    private static final class Recipes {
        static final List<ProcessRecipe> ALL = java.util.stream.Stream.of(
            legacy(), SynthesisProcesses.load("synthetic_fuels"), SynthesisProcesses.load("downstream_materials"), SynthesisProcesses.load("industrial_potions"),
            ADDON.stream().flatMap(supplier -> supplier.get().stream()).toList())
            .flatMap(List::stream).toList();

        private static List<ProcessRecipe> legacy() {
            int vapourRatio = PhaseChange.ratio(FluidForm.HOT_TITANIUM_CHLORIDE_STREAM.stack(1));
            return List.of(
            r("chlorinate_rutile", REACTION_VESSEL, 120,
                List.of(f(CEChlorAlkali.CHLORINE.get(), 500)),
                List.of(f(FluidForm.HOT_TITANIUM_CHLORIDE_STREAM, 750 * vapourRatio))).heat(HeatCondition.SUPERHEATED),
            r("separate_titanium_chloride", GAS_LIQUID_SEPARATOR, 60,
                List.of(f(CEProcessFluids.COOLED_TITANIUM_CHLORIDE_STREAM.get(), 750)),
                List.of(f(CEProcessFluids.CRUDE_TITANIUM_TETRACHLORIDE.get(), 500), f(CEProcessFluids.CHLORINATION_OFFGAS.get(), 250))),
            r("distill_titanium_tetrachloride", FRACTION_SEPARATOR, 100,
                List.of(f(CEProcessFluids.CRUDE_TITANIUM_TETRACHLORIDE.get(), 500)),
                List.of(f(CEProcessFluids.TITANIUM_TETRACHLORIDE.get(), 250), f(CEProcessFluids.TITANIUM_CHLORIDE_RESIDUE.get(), 250))),
            wash("wash_chlorination_offgas", CEProcessFluids.CHLORINATION_OFFGAS.get(), CEWaterTreatment.NEUTRALIZED_WASTEWATER.get()),
            r("synthesize_methanol",REACTION_VESSEL,120,List.of(f(CEProcessFluids.CARBON_MONOXIDE.get(),250),f(FluidForm.COMPRESSED_HYDROGEN,500)),
                List.of(f(CEProcessFluids.METHANOL.get(),250))).catalyst(CEItems.HYDROTREATING_CATALYST.get()).heat(HeatCondition.HEATED).reaction(250,90600),
            r("oxidize_carbon_monoxide",REACTION_VESSEL,100,List.of(f(CEProcessFluids.CARBON_MONOXIDE.get(),1000),f(CEFluids.OXYGEN_GAS.get(),500)),List.of(f(CEProcessFluids.CARBON_DIOXIDE.get(),1000))).catalyst(CEItems.OXIDATION_CATALYST.get()).reaction(1000,283000),
            r("synthesize_ammonia",CATALYST_UNIT,10,List.of(f(FluidForm.PRESSURISED_NITROGEN,250),f(FluidForm.PRESSURISED_HYDROGEN,750)),List.of(f(FluidForm.HOT_AMMONIA,500))).catalyst(CEItems.IRON_CATALYST.get()).heat(HeatCondition.HEATED).reaction(50,92400),
            r("flash_hot_coolant",GAS_LIQUID_SEPARATOR,5,List.of(f(FluidForm.HOT_REACTOR_COOLANT,12000)),List.of(f(FluidForm.PRESSURISED_WATER,11000),f(FluidForm.HIGH_PRESSURE_STEAM,net.createkombinat.thermal.Steam.mb(1000)))),
            r("oxidize_ammonia",REACTION_VESSEL,100,List.of(f(CEFluids.AMMONIA_GAS.get(),100),f(CEFluids.OXYGEN_GAS.get(),125)),List.of(f(FluidForm.HOT_NITRIC_OXIDE_MIXTURE,250))).catalyst(CEItems.OXIDATION_CATALYST.get()).reaction(100,226000),
            r("separate_nitric_oxide",FRACTION_SEPARATOR,60,List.of(f(CEProcessFluids.COLD_NITRIC_OXIDE_MIXTURE.get(),250)),List.of(f(CEOstwaldFluids.NITRIC_OXIDE.get(),100),f(Fluids.WATER,150))),
            r("drum_nitric_oxide",GAS_LIQUID_SEPARATOR,60,List.of(f(CEProcessFluids.COLD_NITRIC_OXIDE_MIXTURE.get(),250)),List.of(f(Fluids.WATER,150),f(CEOstwaldFluids.NITRIC_OXIDE.get(),100))),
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
            r("distill_crude",FRACTION_SEPARATOR,100,List.of(f(FluidForm.PREHEATED_CRUDE_OIL,1000)),List.of(f(CEPetroFluids.NAPHTHA.get(),100),f(CEPetroFluids.GASOLINE.get(),250),f(CEPetroFluids.KEROSENE.get(),150),f(CEPetroFluids.DIESEL.get(),250),f(CEPetroFluids.HEAVY_OIL.get(),250))),
            r("crack_naphtha",REACTION_VESSEL,120,List.of(f(CEPetroFluids.NAPHTHA.get(),200),f(Fluids.WATER,100)),List.of(f(FluidForm.HOT_OLEFINS,200),f(Fluids.WATER,100))).catalyst(CEItems.CRACKING_CATALYST.get()).heat(HeatCondition.SUPERHEATED),
            r("separate_olefins",FRACTION_SEPARATOR,60,List.of(f(CEProcessFluids.COOLED_OLEFINS.get(),200)),List.of(f(CEPetroFluids.ETHYLENE.get(),150),f(CEPetroFluids.PROPYLENE.get(),50))),
            r("polymerize_ethylene",REACTION_VESSEL,100,List.of(f(CEPetroFluids.ETHYLENE.get(),250)),List.of(f(CEProcessFluids.MOLTEN_POLYETHYLENE.get(),250))).catalyst(CEItems.POLYMERIZATION_CATALYST.get()).heat(HeatCondition.HEATED),
            r("polymerize_propylene",REACTION_VESSEL,100,List.of(f(CEPetroFluids.PROPYLENE.get(),250)),List.of(f(CEProcessFluids.MOLTEN_POLYPROPYLENE.get(),250))).catalyst(CEItems.POLYMERIZATION_CATALYST.get()).heat(HeatCondition.HEATED),
            // Hydrodesulfurization over chromium oxide: the sulfur leaves as hydrogen sulfide, one hydrogen taken for each.
            r("hydrotreat_diesel",REACTION_VESSEL,120,List.of(f(CEPetroFluids.DIESEL.get(),1000),f(FluidForm.COMPRESSED_HYDROGEN,600)),List.of(f(FluidForm.HOT_HYDROTREATER_EFFLUENT,1000))).catalyst(CEItems.HYDROTREATING_CATALYST.get()).heat(HeatCondition.HEATED),
            r("separate_hydrotreater_effluent",FRACTION_SEPARATOR,60,List.of(f(CEProcessFluids.COOLED_HYDROTREATER_EFFLUENT.get(),1000)),List.of(f(CEProcessFluids.LOW_SULFUR_DIESEL.get(),1000),f(CEProcessFluids.HYDROGEN_SULFIDE.get(),500),f(CEFluids.HYDROGEN_GAS.get(),100))),
            // Mild hydrocracking over chromium oxide on zeolite: the heavy oil breaks into lighter, sulfur-free cuts and swells in volume.
            r("hydrocrack_heavy_oil",REACTION_VESSEL,160,List.of(f(CEPetroFluids.HEAVY_OIL.get(),1000),f(FluidForm.COMPRESSED_HYDROGEN,1000)),List.of(f(FluidForm.HOT_HYDROCRACKER_EFFLUENT,1000))).catalyst(CEItems.HYDROCRACKING_CATALYST.get()).heat(HeatCondition.SUPERHEATED),
            r("separate_hydrocracker_effluent",FRACTION_SEPARATOR,80,List.of(f(CEProcessFluids.COOLED_HYDROCRACKER_EFFLUENT.get(),1000)),List.of(f(CEProcessFluids.LOW_SULFUR_DIESEL.get(),600),f(CEPetroFluids.NAPHTHA.get(),450),f(CEProcessFluids.HYDROGEN_SULFIDE.get(),250),f(CEFluids.HYDROGEN_GAS.get(),200))),
            r("oxidize_sulfur_dioxide",REACTION_VESSEL,100,List.of(f(CESharedChemicals.SULFUR_DIOXIDE.get(),100),f(CEFluids.OXYGEN_GAS.get(),50)),List.of(f(CESharedChemicals.SULFUR_TRIOXIDE.get(),100))).catalyst(CEItems.OXIDATION_CATALYST.get()).reaction(100,98900)
            );
        }
    }
}
