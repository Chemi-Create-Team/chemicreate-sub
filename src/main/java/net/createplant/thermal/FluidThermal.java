package net.createplant.thermal;

import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.fluids.FluidStack;

public final class FluidThermal {
    public record Properties(double initialKelvin,double kilogramsPerLitre,double joulesPerKilogramKelvin) {
        public Properties {
            if(!Double.isFinite(initialKelvin) || initialKelvin<=0)throw new IllegalArgumentException("Invalid nominal temperature");
            if (!Double.isFinite(kilogramsPerLitre) || kilogramsPerLitre<=0 || kilogramsPerLitre>100
                || !Double.isFinite(joulesPerKilogramKelvin) || joulesPerKilogramKelvin<=0 || joulesPerKilogramKelvin>100000)
                throw new IllegalArgumentException("Invalid thermal material properties");
        }
    }
    private static final Map<Fluid,Properties> PROPERTIES=new IdentityHashMap<>();
    private static final Map<String,double[]> MATERIALS=Map.ofEntries(
        Map.entry("ethanol",new double[]{.789,2440}),Map.entry("biodiesel",new double[]{.88,2000}),Map.entry("plant_oil",new double[]{.92,1970}),
        Map.entry("warm_water",new double[]{1,4180}),Map.entry("crude_oil",new double[]{.85,2000}),
        Map.entry("heavy_oil",new double[]{.95,1900}),
        Map.entry("lubricating_oil",new double[]{.88,2000}),Map.entry("diesel",new double[]{.83,2100}),
        Map.entry("liquid_ammonia",new double[]{.68182,4700}),Map.entry("ethylene_glycol",new double[]{1.113,2400}),Map.entry("antifreeze",new double[]{1.07,3300}),Map.entry("slime_coolant",new double[]{1.05,3500}),
        Map.entry("methanol",new double[]{.8,2500}),Map.entry("ammonium_chloride_liquor",new double[]{1.05,4000}),Map.entry("low_sulfur_diesel",new double[]{.83,2100}),
        Map.entry("hot_hydrotreater_effluent",new double[]{.83,2100}),
        Map.entry("hot_hydrocracker_effluent",new double[]{.8,2150}),Map.entry("cooled_hydrocracker_effluent",new double[]{.8,2150}),Map.entry("cooled_hydrotreater_effluent",new double[]{.83,2100}),
        Map.entry("gasoline",new double[]{.74,2200}),Map.entry("naphtha",new double[]{.75,2200}),
        Map.entry("hydrogen_gas",new double[]{.000084,14300}),Map.entry("oxygen_gas",new double[]{.00143,918}),
        Map.entry("nitrogen_gas",new double[]{.00125,1040}),Map.entry("liquid_nitrogen",new double[]{.8075,2040}),Map.entry("liquid_air",new double[]{.875,1970}),Map.entry("wastewater",new double[]{1,4180}),Map.entry("heavy_water",new double[]{1.1056,4210}),Map.entry("deuterium_depleted_water",new double[]{1,4180}),Map.entry("helium_recovery_feed",new double[]{.000437,2000}),Map.entry("ammonia_gas",new double[]{.00073,2060}),
        Map.entry("converter_gas",new double[]{.0011644,1040}),
        Map.entry("carbon_monoxide",new double[]{.0011644,1040}),Map.entry("carbon_dioxide",new double[]{.00182935,844}),
        Map.entry("deuterium_gas",new double[]{.000168,7200}),Map.entry("tritium_gas",new double[]{.000251,4800}),
        Map.entry("helium_gas",new double[]{.000166,5190}),Map.entry("liquid_helium",new double[]{.125,5200}),
        Map.entry("sulfuric_acid",new double[]{1.84,1380}),Map.entry("aluminium_sulfate_solution",new double[]{1.3,3300}),Map.entry("brine",new double[]{1.2,3300}),Map.entry("sodium_hypochlorite_solution",new double[]{1.1,3600}),Map.entry("chlorine",new double[]{.0032,480}),Map.entry("liquid_chlorine",new double[]{1.5616,960}),Map.entry("caustic_soda_solution",new double[]{1.33,3300}),Map.entry("sodium_aluminate_solution",new double[]{1.35,3200}),Map.entry("hydrogen_chloride",new double[]{.00164,800}),Map.entry("hydrochloric_acid",new double[]{1.18,2500}),Map.entry("ethylene_dichloride",new double[]{1.25,1300}),Map.entry("vinyl_chloride",new double[]{.0028,860}),Map.entry("liquid_vinyl_chloride",new double[]{.91,1150}),Map.entry("liquid_sulfur_dioxide",new double[]{1.4588025337,1360}),Map.entry("liquid_propylene",new double[]{.6140899580,2200}),Map.entry("titanyl_sulfate_solution",new double[]{1.4,3000}),Map.entry("zirconium_sulfate_solution",new double[]{1.35,3100}),Map.entry("nitric_acid",new double[]{1.51,1710}));
    /** Ideal-gas cp, J/kg·K at about 298 K and 1 atm, of the named gases that have no MATERIALS row (NIST WebBook molar cp over molar mass); mixtures by Kay's rule on their constituents. */
    private static final Map<String,Double> GAS_CP=Map.ofEntries(
        Map.entry("nitrogen_dioxide",809d),Map.entry("nitric_oxide",994d),
        Map.entry("steam",2080d),Map.entry("high_pressure_steam",2080d),Map.entry("superheated_steam",2080d),
        Map.entry("compressed_air",1005d),Map.entry("air_gas",1005d),Map.entry("hot_nitric_oxide_mixture",1005d),Map.entry("cold_nitric_oxide_mixture",1005d),
        Map.entry("pressurised_hydrogen",14300d),Map.entry("compressed_hydrogen",14300d),
        Map.entry("argon_gas",520d),Map.entry("other_gases",520d),
        Map.entry("ethyl_chloride",972d),Map.entry("ethylene",1530d),Map.entry("propylene",1528d),Map.entry("butadiene",1471d),
        Map.entry("synthesis_gas",3395d),Map.entry("compressed_synthesis_feed",3395d),Map.entry("water_gas",1931d),Map.entry("purified_syngas",1931d),
        Map.entry("pressurised_carbon_monoxide",1040d),Map.entry("hydrogen_sulfide",1003d),Map.entry("ethylene_oxide",1090d),
        Map.entry("sulfur_dioxide",623d),Map.entry("sulfur_trioxide",633d),Map.entry("hydrogen_fluoride",1457d),Map.entry("fluorine",824d),
        Map.entry("uranium_hexafluoride",474d),Map.entry("enriched_uranium_hexafluoride",474d),Map.entry("compact_enriched_uranium_hexafluoride",474d),Map.entry("depleted_uranium_hexafluoride",474d));
    /** Ideal-gas cp of the vapour of each liquid that can boil, J/kg·K at about 298-400 K and 1 atm; a liquid not listed uses the molar rule. */
    private static final Map<String,Double> VAPOUR_CP=Map.ofEntries(
        Map.entry("water",2080d),Map.entry("warm_water",2080d),Map.entry("wastewater",2080d),Map.entry("deuterium_depleted_water",2080d),Map.entry("heavy_water",1710d),
        Map.entry("ethanol",1424d),Map.entry("methanol",1375d),Map.entry("benzene",1055d),Map.entry("toluene",1124d),Map.entry("xylene",1180d),Map.entry("hexane",1660d),
        Map.entry("liquid_ammonia",2060d),Map.entry("liquid_nitrogen",1040d),Map.entry("liquid_air",1005d),Map.entry("liquid_oxygen",918d),Map.entry("liquid_helium",5190d),
        Map.entry("liquid_chlorine",478d),Map.entry("liquid_vinyl_chloride",860d),Map.entry("liquid_sulfur_dioxide",623d),Map.entry("liquid_propylene",1528d),
        Map.entry("ethylene_dichloride",795d),Map.entry("ethylene_glycol",1385d),Map.entry("nitric_acid",850d));
    private FluidThermal() { }
    private static String name(Fluid fluid) { return BuiltInRegistries.FLUID.getKey(fluid).getPath().replaceFirst("^flowing_",""); }
    /** cp of a gas by name, else the molar rule cp = 4R/M (a polyatomic ideal gas). */
    private static double gasCp(Fluid fluid) { return GAS_CP.getOrDefault(name(fluid),4*FluidMaterials.R/FluidMaterials.molarMass(fluid)); }
    /** cp of a liquid's vapour, else the molar rule cp = 4R/M. */
    private static double vapourCp(Fluid fluid) { return VAPOUR_CP.getOrDefault(name(fluid),4*FluidMaterials.R/FluidMaterials.molarMass(fluid)); }
    public static synchronized Properties properties(FluidStack stack) {
        if (net.createplant.chemistry.WasteGas.contaminated(stack)) {var gas=net.createplant.chemistry.WasteGas.of(stack);return new Properties(293.15,gas.density(),gas.heatCapacity());}
        if(!FluidState.gas(stack)) {
            var liquid=FluidForm.liquidOf(stack.getFluid());
            return liquid==null ? nominalProperties(stack.getFluid()) : nominalProperties(liquid);
        }
        var type=stack.getFluid();
        if(net.createplant.mixture.MixtureHelper.isMixture(stack))return mixture(stack);
        if(FluidMaterials.gas(type))return nominalProperties(type);
        // A substance that is a liquid at its own state, boiled here: the same mass spread over its gas volume, as the phase change counts it.
        return BOILED.computeIfAbsent(type,fluid->{
            var liquid=nominalProperties(fluid);
            return new Properties(liquid.initialKelvin(),FluidMaterials.gasDensity(fluid),vapourCp(fluid));
        });
    }
    /** A gas mixture holds the summed heat capacity of its parts: their total mass over its volume, at their mass-weighted cp. */
    private static Properties mixture(FluidStack stack) {
        double mass=0,capacity=0;
        for(var part:net.createplant.mixture.MixtureHelper.partsOrNone(stack)){var p=properties(part);double m=part.getAmount()/1000d*p.kilogramsPerLitre();mass+=m;capacity+=m*p.joulesPerKilogramKelvin();}
        return mass>0 ? new Properties(nominalProperties(stack.getFluid()).initialKelvin(),mass/(stack.getAmount()/1000d),capacity/mass) : nominalProperties(stack.getFluid());
    }
    private static final Map<Fluid,Properties> BOILED=new IdentityHashMap<>();
    private static final Map<Fluid,Properties> DATA=new IdentityHashMap<>();
    /** Drops values derived from data-map entries; the data-map lookup itself runs before PROPERTIES, so register() entries are untouched. */
    static synchronized void clearDataCaches() { DATA.clear(); BOILED.clear(); }
    static synchronized Properties nominalProperties(Fluid type) {
        var data=FluidProperties.of(type);
        if (data!=null && data.thermal().isPresent()) {
            var t=data.thermal().get();
            return DATA.computeIfAbsent(type,fluid->new Properties(t.nominalKelvin().orElseGet(()->Math.clamp(fluid.getFluidType().getTemperature(),1,10000.0)),t.density(),t.heatCapacity()));
        }
        return PROPERTIES.computeIfAbsent(type,fluid->{
            var id=BuiltInRegistries.FLUID.getKey(fluid);String name=id.getPath();
            double initial=Math.clamp(fluid.getFluidType().getTemperature(),1,10000);
            if (id.getNamespace().equals(net.createplant.CreatePlant.MOD_ID) && initial==293) initial=293.15;
            if (id.getNamespace().equals("minecraft") && (name.equals("water") || name.equals("flowing_water"))) return new Properties(293.15,1,4180);
            double[] material=(id.getNamespace().equals(net.createplant.CreatePlant.MOD_ID) || id.getNamespace().equals("createdieselgenerators")) ? MATERIALS.get(name.startsWith("flowing_") ? name.substring(8) : name) : null;
            boolean steam=name.endsWith("steam");
            if (material!=null) return new Properties(initial,FluidMaterials.gas(fluid) && !steam ? FluidMaterials.gasDensity(fluid) : material[0],material[1]);
            if (FluidMaterials.gas(fluid)) return new Properties(initial,steam ? FluidMaterials.referenceDensity(fluid,initial) : FluidMaterials.gasDensity(fluid),gasCp(fluid));
            return new Properties(initial,Math.clamp(Math.abs(fluid.getFluidType().getDensity())/1000d,.000001,100),1000);
        });
    }
    private static final Map<FluidForm,Properties> FORM_PROPERTIES=new java.util.EnumMap<>(FluidForm.class);
    /** The material of a named liquid state, such as liquid nitrogen, which has its own row in the tables. */
    static synchronized Properties nominalProperties(FluidForm form) {
        return FORM_PROPERTIES.computeIfAbsent(form,state->{
            double initial=net.createplant.transport.FluidHazards.named(state.id()).kelvin();
            if(initial==293)initial=293.15;
            double[] material=MATERIALS.get(state.id());
            return material!=null ? new Properties(initial,material[0],material[1]) : new Properties(initial,1,1000);
        });
    }
    public static synchronized void register(Fluid fluid,Properties properties) {
        if (PROPERTIES.containsKey(fluid)) throw new IllegalStateException("Register thermal properties before first use");
        PROPERTIES.put(fluid,java.util.Objects.requireNonNull(properties));
    }
    public static boolean tracked(FluidStack stack) { return stack.has(net.createplant.registry.CEThermal.KELVIN.get()) || stack.has(net.createplant.registry.CEThermal.PASCAL.get()); }
    public static boolean valid(FluidStack stack) { return true; }
    public static double kelvin(FluidStack stack) { return net.createplant.transport.FluidHazards.of(stack).kelvin(); }
    public static double heatCapacity(FluidStack stack) {
        if (stack.isEmpty()) return 0;
        var p=properties(stack);return stack.getAmount()/1000d*p.kilogramsPerLitre()*p.joulesPerKilogramKelvin();
    }
    public static double energy(FluidStack stack){return heatCapacity(stack)*kelvin(stack); }
    public static FluidStack at(FluidStack source,double ignoredKelvin) { return source; }
    public static void processComponents(FluidStack source,FluidStack product) {
        var temperature=net.createplant.registry.CEThermal.KELVIN.get();
        var pressure=net.createplant.registry.CEThermal.PASCAL.get();
        Float intendedTemperature=product.get(temperature), intendedPressure=product.get(pressure);
        product.applyComponents(source.getComponentsPatch());
        product.remove(net.createplant.registry.CEThermal.HEAT_GRADE.get());
        product.remove(temperature);product.remove(pressure);
        if(intendedTemperature!=null)FluidState.setKelvin(product,intendedTemperature);
        if(intendedPressure!=null)FluidState.setPascal(product,intendedPressure);
        product.remove(net.createplant.registry.CEThermal.EXPANDED_STEAM.get());
        product.remove(net.createplant.registry.CEThermal.CONDENSATE.get());
        product.remove(net.createplant.registry.CEThermal.CONCENTRATION.get());
        product.remove(net.createplant.registry.CEThermal.VAPOUR.get());
    }
    public static boolean compatible(FluidStack a,FluidStack b) { return FluidStack.isSameFluidSameComponents(a,b); }
    /** Whether two parcels meeting in a pipe junction are one stream: mixtures of one fluid, or non-mixtures of one fluid that differ only in phase, kelvin, pascal or vapour share. */
    public static boolean sameStream(FluidStack a,FluidStack b) {
        boolean mixtures=net.createplant.mixture.MixtureHelper.isMixture(a);
        if(mixtures!=net.createplant.mixture.MixtureHelper.isMixture(b))return false;
        if(mixtures)return a.getFluid().isSame(b.getFluid());
        var first=a.copy();var second=b.copy();
        first.remove(net.createplant.registry.CEThermal.VAPOUR.get());second.remove(net.createplant.registry.CEThermal.VAPOUR.get());
        // a boiling stream meets itself as gas from one expander and as liquid from another: one fluid in the pipe, not two that block each other
        return mixable(first,second);
    }
    public static boolean mixable(FluidStack a,FluidStack b) {
        if(compatible(a,b))return true;
        if(a.isEmpty() || b.isEmpty() || a.getFluid()!=b.getFluid())return false;
        var first=a.copy();var second=b.copy();
        first.remove(net.createplant.registry.CEThermal.HEAT_GRADE.get());second.remove(net.createplant.registry.CEThermal.HEAT_GRADE.get());
        first.remove(net.createplant.registry.CEThermal.SUSPENDED_IMPURITY.get());second.remove(net.createplant.registry.CEThermal.SUSPENDED_IMPURITY.get());
        first.remove(net.createplant.registry.CEThermal.CONDENSATE.get());second.remove(net.createplant.registry.CEThermal.CONDENSATE.get());
        first.remove(net.createplant.registry.CEThermal.CONCENTRATION.get());second.remove(net.createplant.registry.CEThermal.CONCENTRATION.get());
        first.remove(net.createplant.registry.CEThermal.AIR_IMPURITIES.get());second.remove(net.createplant.registry.CEThermal.AIR_IMPURITIES.get());
        first.remove(net.createplant.registry.CEThermal.KELVIN.get());second.remove(net.createplant.registry.CEThermal.KELVIN.get());
        first.remove(net.createplant.registry.CEThermal.PASCAL.get());second.remove(net.createplant.registry.CEThermal.PASCAL.get());
        return compatible(first,second);
    }
    public static FluidStack mix(FluidStack stored,FluidStack incoming,int accepted) {
        if (stored.isEmpty() || incoming.isEmpty() || accepted<=0 || accepted>incoming.getAmount() || !mixable(stored,incoming)) throw new IllegalArgumentException("Incompatible fluid mixture");
        var result=stored.copyWithAmount(Math.addExact(stored.getAmount(),accepted));
        FluidState.setKelvin(result,FluidState.average(FluidState.kelvin(stored),stored.getAmount(),FluidState.kelvin(incoming),accepted));
        FluidState.setPascal(result,FluidState.average(FluidState.pascal(stored),stored.getAmount(),FluidState.pascal(incoming),accepted));
        Concentration.set(result,Concentration.mixed(stored,stored.getAmount(),incoming,accepted));
        AirImpurities.mixInto(result,stored,incoming,accepted);
        var condensate=net.createplant.registry.CEThermal.CONDENSATE.get();
        if (!stored.has(condensate) || !incoming.has(condensate)) result.remove(condensate);
        var impurity=net.createplant.registry.CEThermal.SUSPENDED_IMPURITY.get();
        int suspended=(int)(((long)stored.getOrDefault(impurity,0)*stored.getAmount()+(long)incoming.getOrDefault(impurity,0)*accepted+result.getAmount()/2)/result.getAmount());
        if(suspended>0)result.set(impurity,suspended);else result.remove(impurity);
        var server=net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if(server!=null && server.isSameThread())net.createplant.safety.RadiationHooks.get().mix(result,stored,incoming,accepted,server.overworld().getGameTime());
        return result;
    }
    /** Adds {@code amount} of a compatible stack to {@code stored}, preserving the stored fluid type and components. */
    public static FluidStack add(FluidStack stored,FluidStack incoming,int amount) {
        if (stored.isEmpty()) return incoming.copyWithAmount(amount);
        return !compatible(stored,incoming) || stored.has(net.createplant.registry.CEThermal.SUSPENDED_IMPURITY.get())
            || tracked(stored) || tracked(incoming) || net.createplant.safety.RadiationHooks.get().tracked(stored)
            ? mix(stored,incoming,amount) : stored.copyWithAmount(stored.getAmount()+amount);
    }
    public static Component readout(FluidStack stack) {
        var result=FluidState.describe(stack);
        int impurity=stack.getOrDefault(net.createplant.registry.CEThermal.SUSPENDED_IMPURITY.get(),0);
        if(impurity>0)result=result.copy().append(" · ").append(Component.translatable("wet_process.create_refinery_n_reactors.impurity",impurity/10d));
        if(Concentration.permille(stack)>Concentration.NORMAL)result=result.copy().append(" · ").append(Component.translatable("fluid_state.create_refinery_n_reactors.concentration",String.format("%.1f",Concentration.factor(stack))));
        var air=AirImpurities.of(stack);
        if(!air.equals(AirImpurities.Content.NONE))result=result.copy().append(" · ").append(Component.translatable("fluid_state.create_refinery_n_reactors.air_impurities",air.waterPpm(),air.co2Ppm()));
        return result;
    }
}
