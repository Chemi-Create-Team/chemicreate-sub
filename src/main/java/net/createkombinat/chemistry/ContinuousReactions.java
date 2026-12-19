package net.createkombinat.chemistry;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.createkombinat.api.chemistry.ContinuousReaction;
import net.createkombinat.api.event.PhaseTransitionEvent;
import net.createkombinat.api.fluid.FluidMixture;
import net.createkombinat.api.fluid.PhaseState;
import net.createkombinat.block.entity.StirredTankBlockEntity;
import net.createkombinat.thermal.HeatContent;
import net.createkombinat.thermal.VesselNode;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.slf4j.Logger;

/**
 * Datapack reactions (data/&lt;ns&gt;/continuous_reaction/&lt;path&gt;.json) that run in every tracked vessel once per {@link #PERIOD} ticks.
 * Concentrations are mol per m³ of the vessel (gas) or of the liquid; the extent is rate · V · dt, stepped explicitly in sub-steps that
 * consume at most {@link #MAX_STEP_FRACTION} of the limiting reactant, so no amount goes negative. Reversible reactions run at r·(1 − Q/K)
 * (K in the concentration units of Q) and halve the extent if it would pass the equilibrium. Catalysed reactions need a catalyst that plain
 * vessels never have, so they do not run here.
 */
public final class ContinuousReactions {
    private static final Logger LOGGER=LogUtils.getLogger();
    public static final int PERIOD=20;
    /** A phase change of at least this many moles of one species posts a {@link PhaseTransitionEvent}. */
    public static final double TRANSITION_MOLES=100;
    private static final double MAX_STEP_FRACTION=.2,MASS_TOLERANCE=.02;
    private static final int MAX_SUBSTEPS=20,EQUILIBRIUM_HALVINGS=12;
    private static volatile Map<ResourceLocation,ContinuousReaction> reactions=Map.of();
    private static volatile Map<ResourceLocation,List<ContinuousReaction>> bySpecies=Map.of();
    private static final Map<Level,Set<BlockEntity>> TRACKED=new WeakHashMap<>();
    private static final Map<BlockEntity,FluidMixture> LAST=new WeakHashMap<>();
    private ContinuousReactions() { }

    private static Codec<ContinuousReaction> codec(ResourceLocation id) {
        Codec<Map<ResourceLocation,Double>> amounts=Codec.unboundedMap(ResourceLocation.CODEC,Codec.DOUBLE);
        return RecordCodecBuilder.create(i->i.group(
            amounts.fieldOf("reactants").forGetter(ContinuousReaction::reactants),
            amounts.fieldOf("products").forGetter(ContinuousReaction::products),
            amounts.optionalFieldOf("rate_orders").forGetter(r->Optional.of(r.rateOrders())),
            Codec.DOUBLE.fieldOf("pre_exponential_factor").forGetter(ContinuousReaction::preExponentialFactorA),
            Codec.DOUBLE.fieldOf("activation_energy_j_per_mol").forGetter(ContinuousReaction::activationEnergyJPerMol),
            Codec.DOUBLE.fieldOf("reaction_enthalpy_j_per_mol").forGetter(ContinuousReaction::reactionEnthalpyJPerMol),
            ResourceLocation.CODEC.optionalFieldOf("catalyst_tag").forGetter(r->Optional.ofNullable(r.catalystTag())),
            Codec.BOOL.optionalFieldOf("reversible",false).forGetter(ContinuousReaction::reversible),
            Codec.DOUBLE.optionalFieldOf("equilibrium_pre_exponential",1d).forGetter(ContinuousReaction::equilibriumPreExponential),
            Codec.DOUBLE.optionalFieldOf("min_operating_temp_k",0d).forGetter(ContinuousReaction::minOperatingTempK)
        ).apply(i,(reactants,products,orders,a,ea,dh,catalyst,reversible,k0,min)->
            new ContinuousReaction(id,reactants,products,orders.orElse(reactants),a,ea,dh,catalyst.orElse(null),reversible,k0,min)));
    }

    public static void attach(AddReloadListenerEvent event) { event.addListener(new Loader()); }

    private static final class Loader extends SimpleJsonResourceReloadListener {
        Loader() { super(new Gson(),"continuous_reaction"); }
        @Override protected void apply(Map<ResourceLocation,JsonElement> files,ResourceManager manager,ProfilerFiller profiler) {
            var loaded=new LinkedHashMap<ResourceLocation,ContinuousReaction>();var index=new HashMap<ResourceLocation,List<ContinuousReaction>>();
            files.forEach((file,json)->codec(file).parse(JsonOps.INSTANCE,json).resultOrPartial(error->LOGGER.error("Bad continuous reaction {}: {}",file,error)).ifPresent(parsed->{
                var problem=problem(parsed);
                if(problem!=null) {LOGGER.error("Continuous reaction {} {}",file,problem);return;}
                loaded.put(file,parsed);
                for(var species:parsed.reactants().keySet())index.computeIfAbsent(species,key->new ArrayList<>()).add(parsed);
                if(parsed.reversible())for(var species:parsed.products().keySet())index.computeIfAbsent(species,key->new ArrayList<>()).add(parsed);
            }));
            reactions=Map.copyOf(loaded);bySpecies=Map.copyOf(index);
        }
    }

    /** Why a reaction cannot run, or null: unknown species, non-positive coefficients or rate data, or a molar mass balance that is off by more than 2 %. */
    private static String problem(ContinuousReaction reaction) {
        if(reaction.reactants().isEmpty() || reaction.products().isEmpty())return "needs reactants and products";
        if(!(reaction.preExponentialFactorA()>0) || !(reaction.activationEnergyJPerMol()>=0) || reaction.reversible() && !(reaction.equilibriumPreExponential()>0))return "needs a positive pre-exponential factor and non-negative activation energy";
        double left=mass(reaction.reactants()),right=mass(reaction.products());
        if(Double.isNaN(left) || Double.isNaN(right))return "names an unknown species";
        if(Math.abs(left-right)>MASS_TOLERANCE*Math.max(left,right))return "does not balance its molar masses: "+left+" vs "+right;
        return null;
    }

    private static double mass(Map<ResourceLocation,Double> side) {
        double total=0;
        for(var entry:side.entrySet()) {
            var species=ChemicalSpeciesRegistry.species(entry.getKey());
            if(species==null || !(entry.getValue()>0))return Double.NaN;
            total+=entry.getValue()*species.molarMassKgPerMol();
        }
        return total;
    }

    public static Collection<ContinuousReaction> all() { return reactions.values(); }

    /** Registers a vessel to be stepped; called from its tick, so only a vessel that ticks is stepped. Cheap: it acts once per period. */
    public static void track(BlockEntity vessel) {
        var level=vessel.getLevel();
        if(level==null || level.isClientSide() || Math.floorMod(level.getGameTime()+vessel.getBlockPos().asLong(),PERIOD)!=0)return;
        TRACKED.computeIfAbsent(level,key->Collections.newSetFromMap(new WeakHashMap<>())).add(vessel);
    }

    public static void onLevelTick(LevelTickEvent.Post event) {
        if(!(event.getLevel() instanceof ServerLevel level) || level.getGameTime()%PERIOD!=0 || reactions.isEmpty())return;
        var vessels=TRACKED.get(level);
        if(vessels==null)return;
        for(var it=vessels.iterator();it.hasNext();) {
            var vessel=it.next();
            if(vessel.isRemoved()) {it.remove();LAST.remove(vessel);continue;}
            boolean controller=vessel instanceof FluidTankBlockEntity tank ? tank.isController() : vessel instanceof StirredTankBlockEntity lidded && lidded.isController();
            var node=controller ? VesselNode.of(vessel) : null;
            if(node==null)continue;
            step(node,PERIOD/20d);
            var now=node.getMixture();
            var before=now.molesBySpecies().isEmpty() ? LAST.remove(vessel) : LAST.put(vessel,now);
            if(before!=null)detectTransition(level,vessel.getBlockPos(),before,now);
        }
    }

    /** Posts a {@link PhaseTransitionEvent} for every species of at least {@link #TRANSITION_MOLES} (the smaller of its amounts before and after) when the phase of the contents changed. */
    public static void detectTransition(Level level,BlockPos pos,FluidMixture before,FluidMixture after) {
        if(before.phaseState()==after.phaseState())return;
        before.molesBySpecies().forEach((species,moles)->{
            double moved=Math.min(moles,after.molesBySpecies().getOrDefault(species,0d));
            if(moved>=TRANSITION_MOLES)NeoForge.EVENT_BUS.post(new PhaseTransitionEvent(level,pos,species,before.phaseState(),after.phaseState(),moved));
        });
    }

    /** Runs the reactions of the vessel's contents for {@code seconds}, in sub-steps. */
    public static void step(VesselNode node,double seconds) {
        // ponytail: past MAX_SUBSTEPS the rest of the period is dropped, so a very fast reaction runs slower than its rate law; an implicit solver would lift that.
        double left=seconds;
        for(int i=0;i<MAX_SUBSTEPS && left>1e-9;i++) {
            double used=substep(node,left);
            if(!(used>0))return;
            left-=used;
        }
    }

    private record Plan(ContinuousReaction reaction,double rate,double limit) { }

    /** One explicit step of at most {@code seconds}; returns the time it covered, or 0 when nothing reacts. */
    private static double substep(VesselNode node,double seconds) {
        var mixture=node.getMixture();
        var present=mixture.molesBySpecies();
        var phase=mixture.phaseState();
        if(present.isEmpty() || phase!=PhaseState.GAS && phase!=PhaseState.LIQUID || bySpecies.isEmpty())return 0;
        var candidates=new LinkedHashSet<ContinuousReaction>();
        for(var species:present.keySet())candidates.addAll(bySpecies.getOrDefault(species,List.of()));
        if(candidates.isEmpty())return 0;
        boolean gas=phase==PhaseState.GAS;
        double volume=gas ? node.getInternalVolumeM3() : liquidVolume(present),kelvin=mixture.temperatureK();
        if(!(volume>0))return 0;
        var concentration=new HashMap<ResourceLocation,Double>();
        present.forEach((species,moles)->concentration.put(species,moles/volume));
        var plans=new ArrayList<Plan>();
        double dt=seconds;
        for(var reaction:candidates) {
            double forward=reaction.catalystTag()==null ? reaction.rate(kelvin,concentration) : 0;
            if(!(forward>0))continue;
            double net=reaction.reversible() ? forward*Math.clamp(1-quotient(reaction,present,volume,0)/reaction.equilibriumConstant(kelvin),-1,1) : forward;
            double limit=limit(net>0 ? reaction.reactants() : reaction.products(),present),rate=net*volume;
            if(!(limit>0) || rate==0 || Double.isNaN(rate))continue;
            plans.add(new Plan(reaction,rate,limit));
            dt=Math.min(dt,MAX_STEP_FRACTION*limit/Math.abs(rate));
        }
        var moles=new HashMap<>(present);
        var delta=new LinkedHashMap<ResourceLocation,Double>();
        double heat=0,growth=0;
        for(var plan:plans) {
            var reaction=plan.reaction();
            double extent=plan.rate()*dt;
            double sign=Math.signum(extent),limit=limit(extent>0 ? reaction.reactants() : reaction.products(),moles);
            extent=sign*Math.min(Math.abs(extent),limit);
            if(reaction.reversible()) {
                double side=Math.signum(1-quotient(reaction,moles,volume,0)/reaction.equilibriumConstant(kelvin));
                for(int i=0;i<EQUILIBRIUM_HALVINGS && Math.signum(1-quotient(reaction,moles,volume,extent)/reaction.equilibriumConstant(kelvin))!=side;i++)extent*=.5;
            }
            if(gas)extent=sign*Math.floor(Math.abs(extent)/quantum(reaction)+1e-9)*quantum(reaction);
            if(extent==0)continue;
            for(var side:reaction.reactants().entrySet()) {moles.merge(side.getKey(),-side.getValue()*extent,Double::sum);delta.merge(side.getKey(),-side.getValue()*extent,Double::sum);}
            for(var side:reaction.products().entrySet()) {moles.merge(side.getKey(),side.getValue()*extent,Double::sum);delta.merge(side.getKey(),side.getValue()*extent,Double::sum);}
            heat-=extent*reaction.reactionEnthalpyJPerMol()*HeatContent.HEAT_UNITS_PER_JOULE;
            growth+=extent*(sum(reaction.products())-sum(reaction.reactants()));
        }
        if(delta.isEmpty())return 0;
        if(gas && growth>0) {
            var room=delta.entrySet().stream().filter(entry->entry.getValue()>0).findFirst().orElseThrow();
            var fit=node.applyMassAndEnthalpyFlow(Map.of(room.getKey(),growth),0,true);
            if(fit.getOrDefault(room.getKey(),0d)<growth*(1-1e-6))return 0;
        }
        double before=node.getTemperatureKelvin();
        node.applyMassAndEnthalpyFlow(delta,0,false);
        // a vessel emptied by the reaction takes its products in at ambient: put the temperature back, then add the reaction heat
        double joules=heat+node.getHeatCapacity()*(before-node.getTemperatureKelvin());
        if(joules!=0)node.transferHeat(joules,false);
        return dt;
    }

    private static double sum(Map<ResourceLocation,Double> side) { return side.values().stream().mapToDouble(Double::doubleValue).sum(); }

    /** The largest extent the amounts allow: min of n/ν over the species of the side; 0 when one is missing. */
    private static double limit(Map<ResourceLocation,Double> side,Map<ResourceLocation,Double> moles) {
        double limit=Double.POSITIVE_INFINITY;
        for(var entry:side.entrySet())limit=Math.min(limit,Math.max(0,moles.getOrDefault(entry.getKey(),0d))/entry.getValue());
        return limit;
    }

    /** Q = Π C_products^ν / Π C_reactants^ν after the given extent (infinite when a reactant is used up). */
    private static double quotient(ContinuousReaction reaction,Map<ResourceLocation,Double> moles,double volume,double extent) {
        double q=1;
        for(var entry:reaction.products().entrySet())q*=Math.pow(Math.max(0,moles.getOrDefault(entry.getKey(),0d)+entry.getValue()*extent)/volume,entry.getValue());
        for(var entry:reaction.reactants().entrySet())q/=Math.pow(Math.max(0,moles.getOrDefault(entry.getKey(),0d)-entry.getValue()*extent)/volume,entry.getValue());
        return q;
    }

    /** The extent that moves every species of a gas reaction by a whole number of mB, so stepping never makes or loses mass. */
    private static double quantum(ContinuousReaction reaction) {
        for(int m=1;m<=8;m++) {
            final int factor=m;
            if(java.util.stream.Stream.concat(reaction.reactants().values().stream(),reaction.products().values().stream()).allMatch(nu->Math.abs(nu*factor-Math.rint(nu*factor))<1e-9))
                return Moles.PER_GAS_MILLIBUCKET*m;
        }
        return Moles.PER_GAS_MILLIBUCKET;
    }

    private static double liquidVolume(Map<ResourceLocation,Double> moles) {
        double volume=0;
        for(var entry:moles.entrySet())volume+=entry.getValue()/ChemicalSpeciesRegistry.species(entry.getKey()).molesPerCubicMetreLiquid();
        return volume;
    }
}
