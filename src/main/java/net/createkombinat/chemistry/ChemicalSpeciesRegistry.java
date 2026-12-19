package net.createkombinat.chemistry;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.createkombinat.api.chemistry.ChemicalSpecies;
import net.createkombinat.api.fluid.ThermodynamicConstants;
import net.createkombinat.mixture.MixtureHelper;
import net.createkombinat.thermal.FluidMaterials;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.FluidThermal;
import net.createkombinat.transport.FluidHazards;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import org.slf4j.Logger;

/**
 * The species of every fluid: explicit ones from data/&lt;ns&gt;/chemical_species/&lt;path&gt;.json, otherwise derived from the fluid's own
 * thermal data (rough: critical point is 1.6·Tb and 5 MPa, Antoine is Clausius-Clapeyron through the boiling point, ΔHf 0).
 * Cp is the heat capacity per mole of the vessel model (HeatContent), so mole × Cp matches a vessel's heat capacity.
 */
public final class ChemicalSpeciesRegistry {
    private static final Logger LOGGER=LogUtils.getLogger();
    public static final Codec<ChemicalSpecies> CODEC=RecordCodecBuilder.create(i->i.group(
        ResourceLocation.CODEC.fieldOf("id").forGetter(ChemicalSpecies::id),
        ResourceLocation.CODEC.optionalFieldOf("linked_fluid").forGetter(s->Optional.ofNullable(s.linkedFluidId())),
        Codec.DOUBLE.fieldOf("molar_mass_kg_per_mol").forGetter(ChemicalSpecies::molarMassKgPerMol),
        Codec.DOUBLE.fieldOf("liquid_density_kg_per_m3").forGetter(ChemicalSpecies::liquidDensityKgPerM3),
        Codec.DOUBLE.fieldOf("heat_capacity_cp_j_per_mol_k").forGetter(ChemicalSpecies::heatCapacityCpJPerMolK),
        Codec.DOUBLE.fieldOf("standard_enthalpy_formation_j_per_mol").forGetter(ChemicalSpecies::standardEnthalpyFormationJPerMol),
        Codec.DOUBLE.fieldOf("antoine_a").forGetter(ChemicalSpecies::antoineA),
        Codec.DOUBLE.fieldOf("antoine_b").forGetter(ChemicalSpecies::antoineB),
        Codec.DOUBLE.fieldOf("antoine_c").forGetter(ChemicalSpecies::antoineC),
        Codec.DOUBLE.fieldOf("critical_temp_k").forGetter(ChemicalSpecies::criticalTempK),
        Codec.DOUBLE.fieldOf("critical_pressure_pa").forGetter(ChemicalSpecies::criticalPressurePa),
        Codec.BOOL.optionalFieldOf("corrosive",false).forGetter(ChemicalSpecies::corrosive),
        Codec.BOOL.optionalFieldOf("toxic",false).forGetter(ChemicalSpecies::toxic)
    ).apply(i,(id,fluid,mass,density,cp,hf,a,b,c,tc,pc,corrosive,toxic)->new ChemicalSpecies(id,fluid.orElse(null),mass,density,cp,hf,a,b,c,tc,pc,corrosive,toxic)));

    private static volatile Map<ResourceLocation,ChemicalSpecies> explicit=Map.of(),byFluid=Map.of();
    private static final Map<ResourceLocation,ChemicalSpecies> DERIVED=new ConcurrentHashMap<>();
    private ChemicalSpeciesRegistry() { }

    public static void attach(AddReloadListenerEvent event) { event.addListener(new Loader()); }

    private static final class Loader extends SimpleJsonResourceReloadListener {
        Loader() { super(new Gson(),"chemical_species"); }
        @Override protected void apply(Map<ResourceLocation,JsonElement> files,ResourceManager manager,ProfilerFiller profiler) {
            var species=new LinkedHashMap<ResourceLocation,ChemicalSpecies>();var linked=new HashMap<ResourceLocation,ChemicalSpecies>();
            files.forEach((file,json)->CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,json).resultOrPartial(error->LOGGER.error("Bad chemical species {}: {}",file,error)).ifPresent(parsed->{
                if(!(parsed.molarMassKgPerMol()>0) || !(parsed.liquidDensityKgPerM3()>0) || !(parsed.heatCapacityCpJPerMolK()>0))LOGGER.error("Chemical species {} needs a positive molar mass, density and Cp",file);
                else {species.put(parsed.id(),parsed);if(parsed.linkedFluidId()!=null)linked.put(parsed.linkedFluidId(),parsed);}
            }));
            explicit=Map.copyOf(species);byFluid=Map.copyOf(linked);DERIVED.clear();
        }
    }

    /** The species of a fluid (flowing and source fluids share one); null for empty. */
    public static ChemicalSpecies species(Fluid fluid) {
        if(fluid==Fluids.EMPTY)return null;
        return species(BuiltInRegistries.FLUID.getKey(fluid instanceof FlowingFluid flowing ? flowing.getSource() : fluid));
    }

    /** The species with this id (or linked to the fluid with this id): an explicit one, or the derived species of the fluid with that registry id; null when neither exists. */
    public static ChemicalSpecies species(ResourceLocation id) {
        var found=explicit.get(id);
        if(found==null)found=byFluid.get(id);
        if(found!=null)return found;
        var cached=DERIVED.get(id);
        if(cached!=null)return cached;
        var fluid=BuiltInRegistries.FLUID.getOptional(id).orElse(Fluids.EMPTY);
        if(fluid==Fluids.EMPTY)return null;
        var derived=derive(id,fluid);
        DERIVED.put(id,derived);
        return derived;
    }

    /** The fluid that carries a species; null when it has none. */
    public static Fluid fluidFor(ResourceLocation speciesId) {
        var species=species(speciesId);
        if(species==null)return null;
        var fluid=BuiltInRegistries.FLUID.getOptional(species.linkedFluidId()==null ? speciesId : species.linkedFluidId()).orElse(Fluids.EMPTY);
        return fluid==Fluids.EMPTY ? null : fluid;
    }

    /** The moles of each species in a stack, as gas (atmospheric-equivalent mB) or liquid; a mixture gives one entry per component. */
    public static Map<ResourceLocation,Double> moles(FluidStack stack,boolean gas) {
        var result=new LinkedHashMap<ResourceLocation,Double>();
        if(stack.isEmpty())return result;
        try {
            MixtureHelper.extractContents(stack).amounts().forEach((id,amount)->{
                var species=species(id);
                if(species!=null)result.merge(species.id(),Moles.of(species,gas,amount),Double::sum);
            });
        } catch(IllegalArgumentException malformed) { result.clear(); }
        return result;
    }

    private static ChemicalSpecies derive(ResourceLocation id,Fluid fluid) {
        var stack=new FluidStack(fluid,1000);
        double molar=FluidMaterials.molarMass(fluid),density=FluidThermal.properties(stack).kilogramsPerLitre()*1000;
        boolean gas=FluidState.gas(stack);
        double moles=gas ? Moles.gas(1000) : 1000*ThermodynamicConstants.CUBIC_METRES_PER_MILLIBUCKET*density/molar;
        double boiling=FluidMaterials.boilingOrder(stack),b=FluidState.latentMolar(stack)/(ThermodynamicConstants.GAS_CONSTANT*Math.log(10));
        var info=FluidChemicalRegistry.of(stack);
        boolean corrosive=FluidHazards.of(stack).corrosive() || info!=null && info.hazards().contains(FluidChemicalRegistry.ChemicalHazard.CORROSIVE);
        boolean toxic=info!=null && info.hazards().contains(FluidChemicalRegistry.ChemicalHazard.TOXIC);
        return new ChemicalSpecies(id,id,molar,density,FluidThermal.heatCapacity(stack)/moles,0,
            Math.log10(ThermodynamicConstants.STANDARD_PRESSURE_PA)+b/boiling,b,0,1.6*boiling,5e6,corrosive,toxic);
    }
}
