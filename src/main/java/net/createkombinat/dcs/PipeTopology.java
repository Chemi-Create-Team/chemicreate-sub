package net.createkombinat.dcs;

import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.pump.PumpBlock;
import java.util.*;
import net.createkombinat.compat.display.MachineReadings;
import net.createkombinat.control.ProcessMeasurement;
import net.createkombinat.thermal.FluidPipeTopology;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Finds which plant nodes are joined by Create fluid pipes, so the P&ID can draw the lines between them. */
public final class PipeTopology {
    private PipeTopology() { }

    /** A pipe run between two nodes. {@code direction} is 1 from→to, -1 to→from, 0 unknown; {@code unverified} when the scan met an unloaded chunk. */
    public record Edge(String from,String to,String fluid,int length,int direction,boolean unverified,List<BlockPos> path) {
        /** {@code path} is the pipe run from {@code from} to {@code to}; it lives only until the next rescan and is neither saved nor synced. */
        public Edge(String from,String to,String fluid,int length,int direction,boolean unverified) { this(from,to,fluid,length,direction,unverified,List.of()); }
    }

    private static final int PIPE_CAP=512,BLOCK_CAP=1024;
    private record Start(String tag,BlockPos from,Direction dir) { }
    private record Step(BlockPos parent,Direction entry,int depth) { }
    private record Hit(int length,BlockPos last,Direction entry) { }
    /** An edge, and whether its path crosses a tee where two feeds flow in from both of the path's sides (the feeds join, they don't feed each other). */
    private record Found(Edge edge,boolean merges) { }

    /** The edges between the nodes of {@code network} that sit in {@code level}. Nothing is placed or changed. */
    public static List<Edge> scan(ServerLevel level,PlantNetworkSavedData.Network network) {
        var map=new HashMap<BlockPos,String>();
        var starts=new ArrayList<Start>();
        var footprints=new LinkedHashMap<String,Set<BlockPos>>();
        for (var node:network.nodes.values()) {
            if (node.tag==null || node.device==null || !node.device.dimension().equals(level.dimension()) || !level.hasChunkAt(node.device.pos())) continue;
            var pos=node.device.pos();
            boolean pipe=DeviceType.CONTROL_VALVE.name().equals(node.type) || DeviceType.PIPE_SENSOR.name().equals(node.type) || DeviceType.PUMP.name().equals(node.type) && FluidPropagator.getPipe(level,node.device.pos())!=null;
            var blocks=pipe ? Set.of(pos) : footprint(level,pos);
            footprints.put(node.tag,blocks);
            for (var block:blocks) map.putIfAbsent(block,node.tag);
            if (pipe) for (var dir:Direction.values()) if (FluidPipeTopology.opens(level,pos,dir)) starts.add(new Start(node.tag,pos,dir));
        }
        footprints.forEach((tag,blocks)->{
            if (blocks.size()==1 && FluidPropagator.getPipe(level,blocks.iterator().next())!=null) return;
            for (var block:blocks) for (var dir:Direction.values()) {
                var next=block.relative(dir);
                if (!tag.equals(map.get(next)) && level.hasChunkAt(next) && FluidPipeTopology.opens(level,next,dir.getOpposite())) starts.add(new Start(tag,block,dir));
            }
        });
        // Walks from both ends of one run find it twice (sharing pipes); separate runs between the same two machines (feed and return) are kept apart.
        var best=new ArrayList<Found>();
        for (var start:starts) for (var found:walk(level,map,start)) {
            var key=Set.of(found.edge().from(),found.edge().to());
            int same=-1;
            for (int i=0;i<best.size() && same<0;i++) {
                var old=best.get(i).edge();
                if (key.equals(Set.of(old.from(),old.to())) && (old.path().isEmpty() || found.edge().path().isEmpty() || !java.util.Collections.disjoint(old.path(),found.edge().path()))) same=i;
            }
            if (same<0) best.add(found);
            else if (found.edge().length()<best.get(same).edge().length()) best.set(same,found);
        }
        // Two feeds that meet at a tee are not piped to each other: an edge whose path has a tee where the fluid flows in from both of its sides is dropped.
        var edges=new ArrayList<Edge>();
        for (var found:best) if (!found.merges()) edges.add(found.edge());
        return List.copyOf(edges);
    }

    /** The root of the machine {@code pos} belongs to (owner BE or Create multiblock controller), else null. */
    static BlockPos machine(ServerLevel level,BlockPos pos) {
        var be=level.getBlockEntity(pos);
        if (be==null) return null;
        var owner=MachineReadings.owner(be);
        if (owner!=null) return owner.getBlockPos();
        return be instanceof com.simibubi.create.foundation.blockEntity.IMultiBlockEntityContainer multi && multi.getControllerBE() instanceof net.minecraft.world.level.block.entity.BlockEntity c ? c.getBlockPos() : null;
    }

    /** Whether fluid flows into the pipe at {@code pos} through its {@code side}. */
    static boolean inbound(ServerLevel level,BlockPos pos,Direction side) {
        var pipe=FluidPropagator.getPipe(level,pos);
        var flow=pipe==null ? null : pipe.getFlow(side);
        return flow!=null && flow.inbound && !flow.fluid.isEmpty();
    }

    /** The registry id of the fluid flowing in the pipe at {@code pos}, or "" when it is empty or not a pipe. */
    static String fluid(ServerLevel level,BlockPos pos) {
        var pipe=FluidPropagator.getPipe(level,pos);
        if (pipe!=null) for (var side:Direction.values()) {
            var flow=pipe.getFlow(side);
            if (flow!=null && !flow.fluid.isEmpty()) return BuiltInRegistries.FLUID.getKey(flow.fluid.getFluid()).toString();
        }
        return "";
    }

    static Set<BlockPos> footprint(ServerLevel level,BlockPos pos) {
        var set=new LinkedHashSet<BlockPos>();
        var device=level.getBlockEntity(pos);
        set.add(pos);
        if (device==null) return set;
        var box=ProcessMeasurement.bounds(device);
        for (var block:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX-1e-3,box.maxY-1e-3,box.maxZ-1e-3))) if (set.size()<BLOCK_CAP) set.add(block.immutable());
        // A tower's ring hands on its storey's ports; a link on a ring stands for the whole tower, so the flood follows the tower's storeys and rings.
        var whole=column(device);
        var queue=new ArrayDeque<>(set);
        while (!queue.isEmpty() && set.size()<BLOCK_CAP) {
            var cur=queue.poll();
            for (var dir:Direction.values()) {
                var next=cur.relative(dir);
                if (set.contains(next) || !level.hasChunkAt(next)) continue;
                var be=level.getBlockEntity(next);
                // A centrifugal machine's volute cells carry no block entity of their own except at the ports, so they are matched by their centre.
                var state=level.getBlockState(next);
                boolean volute=state.getBlock() instanceof net.createkombinat.block.CentrifugalTurbomachinePartBlock && net.createkombinat.block.CentrifugalTurbomachinePartBlock.centre(next,state).equals(pos);
                if ((be!=null && (MachineReadings.owner(be)==device || whole!=null && column(be)==whole) || volute) && set.size()<BLOCK_CAP) { set.add(next);queue.add(next); }
            }
        }
        return set;
    }

    /** The tower a ring or storey belongs to, else null. */
    private static net.minecraft.world.level.block.entity.BlockEntity column(net.minecraft.world.level.block.entity.BlockEntity be) {
        if (be instanceof net.createkombinat.block.entity.ColumnRingBlockEntity ring) be=ring.storey();
        return be instanceof net.createkombinat.block.entity.StackedReactorBlockEntity ? MachineReadings.owner(be) : null;
    }

    private static List<Found> walk(ServerLevel level,Map<BlockPos,String> map,Start start) {
        var seen=new LinkedHashMap<BlockPos,Step>();
        var queue=new ArrayDeque<BlockPos>();
        var hits=new LinkedHashMap<String,Hit>();
        boolean[] unloaded={false};
        var footprints=new HashMap<BlockPos,Set<BlockPos>>();
        // ponytail: a pipe loop is walked once per start point, so a very large pipe mesh costs 512 steps per start; fine for plant-sized networks.
        java.util.function.Consumer<Object[]> visit=args->{
            var next=(BlockPos)args[0];var dir=(Direction)args[1];var parent=(BlockPos)args[2];int len=(Integer)args[3];
            var tag=map.get(next);
            if (tag!=null) {
                if (!tag.equals(start.tag()) && !hits.containsKey(tag) && (FluidPropagator.getPipe(level,next)==null || FluidPipeTopology.opens(level,next,dir.getOpposite()))) hits.put(tag,new Hit(len,parent,dir));
            } else if (!level.hasChunkAt(next)) unloaded[0]=true;
            else if (!seen.containsKey(next) && seen.size()<PIPE_CAP && FluidPipeTopology.opens(level,parent,dir) && FluidPropagator.getPipe(level,next)==null && machine(level,next)!=null) {
                // An unmonitored machine in the line is a through node: the walk leaves by the pipes on its far face (the way it entered),
                // or, when there is none, by the pipes carrying the entry's fluid. A coolant or shell-side line carries another fluid, so it is not joined in.
                var fp=footprints.computeIfAbsent(machine(level,next),m->footprint(level,m));
                seen.put(next,new Step(parent,dir,len+1));
                for (var b:fp) seen.putIfAbsent(b,new Step(next,dir,len+1));
                var entry=fluid(level,parent);
                var far=new ArrayList<Object[]>();var same=new ArrayList<Object[]>();
                for (var b:fp) for (var d:Direction.values()) {
                    var p=b.relative(d);
                    if (fp.contains(p) || p.equals(parent) || seen.containsKey(p) || !level.hasChunkAt(p) || !FluidPipeTopology.opens(level,p,d.getOpposite())) continue;
                    var out=fluid(level,p);
                    // A mixture carries its feeds (N2 in, the N2+H2 mixture out), so it matches any fluid.
                    boolean match=!entry.isEmpty() && !out.isEmpty() && (entry.equals(out) || entry.contains("mixture") || out.contains("mixture"));
                    if (d==dir && (entry.isEmpty() || out.isEmpty() || match)) far.add(new Object[]{p,d});
                    else if (match) same.add(new Object[]{p,d});
                }
                for (var exit:far.isEmpty() ? same : far) {
                    var p=(BlockPos)exit[0];var other=map.get(p);
                    // The machine's outlet pipe may itself be a node (a valve or a pipe sensor right at the port).
                    if (other!=null) { if (!other.equals(start.tag())) hits.putIfAbsent(other,new Hit(len+2,next,(Direction)exit[1])); }
                    else if (seen.size()<PIPE_CAP) { seen.put(p,new Step(next,(Direction)exit[1],len+2));queue.add(p); }
                }
            }
            else if (seen.size()<PIPE_CAP && !seen.containsKey(next) && FluidPipeTopology.joins(level,parent,dir)) { seen.put(next,new Step(parent,dir,len+1));queue.add(next); }
        };
        var first=start.from().relative(start.dir());
        if (map.containsKey(first)) visit.accept(new Object[]{first,start.dir(),start.from(),0});
        else if (level.hasChunkAt(first) && FluidPipeTopology.opens(level,first,start.dir().getOpposite())) { seen.put(first,new Step(start.from(),start.dir(),1));queue.add(first); }
        while (!queue.isEmpty()) {
            var cur=queue.poll();
            int depth=seen.get(cur).depth();
            for (var dir:Direction.values()) if (FluidPipeTopology.opens(level,cur,dir)) visit.accept(new Object[]{cur.relative(dir),dir,cur,depth});
        }
        var edges=new ArrayList<Found>();
        for (var hit:hits.entrySet()) {
            var path=new ArrayList<BlockPos>();var entries=new ArrayList<Direction>();
            for (var p=hit.getValue().last();seen.containsKey(p);p=seen.get(p).parent()) { path.add(0,p);entries.add(0,seen.get(p).entry()); }
            String fluid="";int direction=0;
            boolean merges=false;
            for (int i=0;i<path.size();i++) {
                if (fluid.isEmpty()) fluid=fluid(level,path.get(i));
                int open=0;
                for (var d:Direction.values()) if (FluidPipeTopology.opens(level,path.get(i),d)) open++;
                if (open>=3 && inbound(level,path.get(i),entries.get(i).getOpposite()) && inbound(level,path.get(i),i+1<path.size() ? entries.get(i+1) : hit.getValue().entry())) merges=true;
                var state=level.getBlockState(path.get(i));
                if (state.getBlock() instanceof PumpBlock) {
                    var facing=state.getValue(BlockStateProperties.FACING);
                    int pushes=facing==entries.get(i) ? 1 : facing==entries.get(i).getOpposite() ? -1 : 0;
                    // Pumps pushing toward each other along the path meet at a tee between them (two feeds), even with nothing flowing.
                    if (pushes!=0 && direction==-pushes) merges=true;
                    if (direction==0) direction=pushes;
                }
            }
            edges.add(new Found(new Edge(start.tag(),hit.getKey(),fluid,hit.getValue().length(),direction,unloaded[0],List.copyOf(path)),merges));
        }
        return edges;
    }
}
