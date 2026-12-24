package net.createkombinat.thermal;

import java.util.*;
import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.createkombinat.CreateKombinat;
import net.createkombinat.api.capability.ChemiCreateCapabilities;
import net.createkombinat.api.capability.IPressureFluidNode;
import net.createkombinat.api.event.NetworkOverpressureEvent;
import net.createkombinat.api.fluid.PhaseState;
import net.createkombinat.api.fluid.ThermodynamicConstants;
import net.createkombinat.block.entity.SmartControlPipeBlockEntity;
import net.createkombinat.chemistry.ChemicalSpeciesRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Gas flow between vessels through smart control valves. Each valve is an edge between the one vessel on each side of it, found through the
 * pipes that join it (another valve ends the search; a side with no vessel or several makes no edge). The solver is explicit: every
 * {@link #PERIOD} ticks all edges are computed from the same state, then applied. Gas is treated as ideal and moved at its own temperature;
 * the heat it carries beyond that goes to the receiving vessel, so moles and energy balance. Liquids are not moved here.
 */
@EventBusSubscriber(modid=CreateKombinat.MOD_ID)
public final class PressureNetwork {
    public static final int PERIOD=10;
    private static final double DT=PERIOD/20d,REFERENCE_DROP_PA=1e5;
    /** Pipes searched per valve side, and periods before the pipes are searched again without a pipe change. */
    private static final int MAX_PIPES=256,REDISCOVER=100;
    private static final Map<Level,Map<SmartControlPipeBlockEntity,Ends>> VALVES=new WeakHashMap<>();
    private PressureNetwork() { }

    private record Terminal(BlockPos pos,Direction face) { }
    private record Vessel(BlockPos key,IPressureFluidNode node) { }
    private static final class Ends {
        long stamp=-1,builtAt;
        List<Terminal> a=List.of(),b=List.of();
    }

    /** Called by a valve each server tick so the network knows it. */
    public static void track(SmartControlPipeBlockEntity valve) {
        if(valve.getLevel() instanceof ServerLevel level)VALVES.computeIfAbsent(level,key->new WeakHashMap<>()).computeIfAbsent(valve,key->new Ends());
    }

    /** Posts {@link NetworkOverpressureEvent} for a vessel above its design pressure; true when a listener cancelled it, meaning the pressure is being relieved. */
    public static boolean relieved(Level level,BlockPos pos,IPressureFluidNode node) {
        boolean relieved = NeoForge.EVENT_BUS.post(new NetworkOverpressureEvent(level,pos,node)).isCanceled();
        if (relieved && level instanceof ServerLevel server) net.createkombinat.registry.PlantWarnings.discharge(server,pos,true);
        return relieved;
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post event) {
        if(!(event.getLevel() instanceof ServerLevel level) || level.getGameTime()%PERIOD!=0)return;
        var valves=VALVES.get(level);
        if(valves==null || valves.isEmpty())return;
        valves.keySet().removeIf(SmartControlPipeBlockEntity::isRemoved);
        long stamp=FluidRoutes.stamp(level),now=level.getGameTime();
        var graph=new Graph();
        for(var entry:valves.entrySet()) {
            var valve=entry.getKey();var ends=entry.getValue();
            if(!level.hasChunkAt(valve.getBlockPos()))continue;
            if(ends.stamp!=stamp || now-ends.builtAt>=REDISCOVER*PERIOD)discover(level,valve.getBlockPos(),ends,stamp,now);
            double opening=valve.getActualOpening();
            if(opening<=0 || ends.a.isEmpty() || ends.b.isEmpty())continue;
            var a=vessel(level,ends.a);var b=vessel(level,ends.b);
            if(a==null || b==null || a.key.equals(b.key))continue;
            graph.edge(level,a,b,SmartControlPipeBlockEntity.KV/3600*opening);
        }
        graph.solveAndApply();
    }

    private static void discover(ServerLevel level,BlockPos valve,Ends ends,long stamp,long now) {
        ends.stamp=stamp;ends.builtAt=now;
        var sides=new ArrayList<Direction>(2);
        for(var side:Direction.values())if(FluidPipeTopology.opens(level,valve,side))sides.add(side);
        ends.a=ends.b=List.of();
        if(sides.size()!=2)return;
        ends.a=reach(level,valve,sides.get(0));ends.b=reach(level,valve,sides.get(1));
    }

    /** The faces of non-pipe blocks that the pipes leaving the valve on one side end at. */
    private static List<Terminal> reach(ServerLevel level,BlockPos valve,Direction first) {
        var seen=new HashSet<BlockPos>();seen.add(valve);
        var ends=new ArrayList<Terminal>();var queue=new ArrayDeque<BlockPos>();
        // A reducer has sided tanks rather than a Create pipe behaviour. Its outlet is the first open face.
        if (level.getBlockEntity(valve) instanceof net.createkombinat.block.entity.PressureValveBlockEntity)
            enter(level,valve,first,seen,queue,ends);
        else follow(level,valve,first,seen,queue,ends);
        while(!queue.isEmpty() && seen.size()<MAX_PIPES) {
            var at=queue.remove();
            for(var side:Direction.values())follow(level,at,side,seen,queue,ends);
        }
        return ends;
    }

    private static void follow(ServerLevel level,BlockPos at,Direction side,Set<BlockPos> seen,Queue<BlockPos> queue,List<Terminal> ends) {
        if(!FluidPipeTopology.opens(level,at,side))return;
        enter(level,at,side,seen,queue,ends);
    }

    private static void enter(ServerLevel level,BlockPos at,Direction side,Set<BlockPos> seen,Queue<BlockPos> queue,List<Terminal> ends) {
        var next=at.relative(side);
        if (seen.contains(next)) return;
        if(!level.hasChunkAt(next))return;
        if(!FluidPipeTopology.opens(level,next,side.getOpposite()))ends.add(new Terminal(next,side.getOpposite()));
        else if(!(level.getBlockEntity(next) instanceof SmartControlPipeBlockEntity) && seen.add(next))queue.add(next);
    }

    /** Cache positions, not capabilities or readings. Do not bridge branches leading to different vessels. */
    public static final class Outlet {
        private Direction direction;
        private long stamp, refreshed;
        private List<Terminal> terminals = List.of();

        public @Nullable IPressureFluidNode sample(ServerLevel level, BlockPos valve, Direction facing) {
            long now = level.getGameTime();
            if (direction != facing || stamp != FluidRoutes.stamp(level) || now - refreshed >= 40) {
                direction = facing;
                stamp = FluidRoutes.stamp(level);
                refreshed = now;
                terminals = reach(level, valve, facing);
            }
            var found = vessel(level, terminals);
            return found == null ? null : found.node;
        }
    }

    /** The one vessel the terminals lead to, or null for none or several. */
    private static @Nullable Vessel vessel(ServerLevel level,List<Terminal> terminals) {
        Vessel found=null;
        for(var end:terminals) {
            if(!level.hasChunkAt(end.pos))continue;
            var node=level.getCapability(ChemiCreateCapabilities.PRESSURE_FLUID_NODE,end.pos,end.face);
            if(node==null)continue;
            var key=node instanceof VesselNode vessel && vessel.pos()!=null ? vessel.pos() : end.pos;
            if(found!=null && !found.key.equals(key))return null;
            found=new Vessel(key,node);
        }
        return found;
    }

    /** Moles that cross an edge from the first node to the second in one period, negative the other way. SoA inputs; the pressure of a node is n·R·T/V. */
    static double[] flows(double[] p,double[] t,double[] v,double[] n,int[] edgeA,int[] edgeB,double[] conductance) {
        int edges=edgeA.length;
        var degree=new int[p.length];
        for(int e=0;e<edges;e++) {degree[edgeA[e]]++;degree[edgeB[e]]++;}
        var moved=new double[edges];
        for(int e=0;e<edges;e++) {
            double drop=p[edgeA[e]]-p[edgeB[e]];
            if(drop==0 || conductance[e]<=0)continue;
            int up=drop>0 ? edgeA[e] : edgeB[e],down=drop>0 ? edgeB[e] : edgeA[e];
            drop=Math.abs(drop);
            double volumeFlow=conductance[e]*Math.sqrt(drop/REFERENCE_DROP_PA);
            double byValve=volumeFlow*DT*n[up]/v[up];
            double perPa=ThermodynamicConstants.GAS_CONSTANT*(t[up]/v[up]+t[down]/v[down]);
            double half=drop/perPa/2/Math.max(degree[up],degree[down]);
            double mol=Math.min(Math.min(byValve,half),n[up]);
            moved[e]=up==edgeA[e] ? mol : -mol;
        }
        return moved;
    }

    private static final class Graph {
        private final Map<BlockPos,Integer> index=new HashMap<>();
        private final List<IPressureFluidNode> nodes=new ArrayList<>();
        private final DoubleArrayList p=new DoubleArrayList(),t=new DoubleArrayList(),v=new DoubleArrayList(),n=new DoubleArrayList(),maxP=new DoubleArrayList();
        private final IntArrayList edgeA=new IntArrayList(),edgeB=new IntArrayList();
        private final DoubleArrayList conductance=new DoubleArrayList();
        private final Set<BlockPos> rejected=new HashSet<>();

        /** The node's index, or -1 when it holds a liquid, is two-phase or has no volume. */
        private int node(Level level,Vessel vessel) {
            var known=index.get(vessel.key);
            if(known!=null)return known;
            if(rejected.contains(vessel.key))return -1;
            var node=vessel.node;
            var mixture=node.getMixture();
            double volume=node.getInternalVolumeM3();
            if(mixture.phaseState()!=PhaseState.GAS || volume<=0) {rejected.add(vessel.key);return -1;}
            double kelvin=node.getTemperatureKelvin(),moles=mixture.totalMoles();
            if(!(node instanceof VesselNode) && node.getPressurePa()>node.getMaxDesignPressurePa())relieved(level,vessel.key,node);
            int at=nodes.size();
            nodes.add(node);t.add(kelvin);v.add(volume);n.add(moles);maxP.add(node.getMaxDesignPressurePa());
            p.add(moles*ThermodynamicConstants.GAS_CONSTANT*kelvin/volume);
            index.put(vessel.key,at);
            return at;
        }

        void edge(Level level,Vessel a,Vessel b,double kvPerSecond) {
            int first=node(level,a),second=node(level,b);
            if(first<0 || second<0)return;
            edgeA.add(first);edgeB.add(second);conductance.add(kvPerSecond);
        }

        void solveAndApply() {
            if(edgeA.isEmpty())return;
            var moved=flows(p.toDoubleArray(),t.toDoubleArray(),v.toDoubleArray(),n.toDoubleArray(),edgeA.toIntArray(),edgeB.toIntArray(),conductance.toDoubleArray());
            for(int e=0;e<moved.length;e++) {
                if(moved[e]>0)transfer(nodes.get(edgeA.getInt(e)),nodes.get(edgeB.getInt(e)),moved[e]);
                else if(moved[e]<0)transfer(nodes.get(edgeB.getInt(e)),nodes.get(edgeA.getInt(e)),-moved[e]);
            }
        }
    }

    /** Takes the moles out of the upstream vessel in its own mix, gives what fits to the downstream one, puts back the rest, and passes the heat the gas carries. */
    private static void transfer(IPressureFluidNode up,IPressureFluidNode down,double moles) {
        var mixture=up.getMixture();double total=mixture.totalMoles();
        if(total<=0)return;
        var out=new HashMap<ResourceLocation,Double>();
        mixture.molesBySpecies().forEach((id,amount)->out.put(id,-moles*amount/total));
        double kelvin=up.getTemperatureKelvin();
        var give=new HashMap<ResourceLocation,Double>();
        up.applyMassAndEnthalpyFlow(out,0,false).forEach((id,amount)->give.put(id,-amount));
        var added=down.applyMassAndEnthalpyFlow(give,0,false);
        var back=new HashMap<ResourceLocation,Double>();
        double capacity=0;
        for(var entry:give.entrySet()) {
            double got=added.getOrDefault(entry.getKey(),0d),rest=entry.getValue()-got;
            if(rest>0)back.put(entry.getKey(),rest);
            var species=ChemicalSpeciesRegistry.species(entry.getKey());
            if(species!=null)capacity+=got*species.heatCapacityCpJPerMolK();
        }
        if(!back.isEmpty())up.applyMassAndEnthalpyFlow(back,0,false);
        double heat=capacity*(kelvin-down.getTemperatureKelvin());
        if(heat!=0)down.applyMassAndEnthalpyFlow(Map.of(),heat,false);
    }
}
