package net.createplant.dcs;

import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.pump.PumpBlock;
import java.util.*;
import net.createplant.compat.display.MachineReadings;
import net.createplant.control.ProcessMeasurement;
import net.createplant.thermal.FluidPipeTopology;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Finds which plant nodes are joined by Create fluid pipes, so the P&ID can draw the lines between them. */
public final class PipeTopology {
    private PipeTopology() { }

    /** A pipe run between two nodes. {@code direction} is 1 from→to, -1 to→from, 0 unknown; {@code unverified} when the scan met an unloaded chunk. */
    public record Edge(String from,String to,String fluid,int length,int direction,boolean unverified) { }

    private static final int PIPE_CAP=512,BLOCK_CAP=1024;
    private record Start(String tag,BlockPos from,Direction dir) { }
    private record Step(BlockPos parent,Direction entry,int depth) { }
    private record Hit(int length,BlockPos last,Direction entry) { }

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
        var best=new LinkedHashMap<Set<String>,Edge>();
        for (var start:starts) for (var edge:walk(level,map,start)) {
            var key=Set.of(edge.from(),edge.to());
            var old=best.get(key);
            if (old==null || edge.length()<old.length()) best.put(key,edge);
        }
        return List.copyOf(best.values());
    }

    private static Set<BlockPos> footprint(ServerLevel level,BlockPos pos) {
        var set=new LinkedHashSet<BlockPos>();
        var device=level.getBlockEntity(pos);
        set.add(pos);
        if (device==null) return set;
        var box=ProcessMeasurement.bounds(device);
        for (var block:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX-1e-3,box.maxY-1e-3,box.maxZ-1e-3))) if (set.size()<BLOCK_CAP) set.add(block.immutable());
        var queue=new ArrayDeque<>(set);
        while (!queue.isEmpty() && set.size()<BLOCK_CAP) {
            var cur=queue.poll();
            for (var dir:Direction.values()) {
                var next=cur.relative(dir);
                if (set.contains(next) || !level.hasChunkAt(next)) continue;
                var be=level.getBlockEntity(next);
                if (be!=null && MachineReadings.owner(be)==device && set.size()<BLOCK_CAP) { set.add(next);queue.add(next); }
            }
        }
        return set;
    }

    private static List<Edge> walk(ServerLevel level,Map<BlockPos,String> map,Start start) {
        var seen=new LinkedHashMap<BlockPos,Step>();
        var queue=new ArrayDeque<BlockPos>();
        var hits=new LinkedHashMap<String,Hit>();
        boolean[] unloaded={false};
        // ponytail: a pipe loop is walked once per start point, so a very large pipe mesh costs 512 steps per start; fine for plant-sized networks.
        java.util.function.Consumer<Object[]> visit=args->{
            var next=(BlockPos)args[0];var dir=(Direction)args[1];var parent=(BlockPos)args[2];int len=(Integer)args[3];
            var tag=map.get(next);
            if (tag!=null) {
                if (!tag.equals(start.tag()) && !hits.containsKey(tag) && (FluidPropagator.getPipe(level,next)==null || FluidPipeTopology.opens(level,next,dir.getOpposite()))) hits.put(tag,new Hit(len,parent,dir));
            } else if (!level.hasChunkAt(next)) unloaded[0]=true;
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
        var edges=new ArrayList<Edge>();
        for (var hit:hits.entrySet()) {
            var path=new ArrayList<BlockPos>();var entries=new ArrayList<Direction>();
            for (var p=hit.getValue().last();seen.containsKey(p);p=seen.get(p).parent()) { path.add(0,p);entries.add(0,seen.get(p).entry()); }
            String fluid="";int direction=0;
            for (int i=0;i<path.size();i++) {
                var pipe=FluidPropagator.getPipe(level,path.get(i));
                if (fluid.isEmpty() && pipe!=null) for (var side:Direction.values()) {
                    var flow=pipe.getFlow(side);
                    if (flow!=null && !flow.fluid.isEmpty()) { fluid=BuiltInRegistries.FLUID.getKey(flow.fluid.getFluid()).toString();break; }
                }
                var state=level.getBlockState(path.get(i));
                if (direction==0 && state.getBlock() instanceof PumpBlock) {
                    var facing=state.getValue(BlockStateProperties.FACING);
                    direction=facing==entries.get(i) ? 1 : facing==entries.get(i).getOpposite() ? -1 : 0;
                }
            }
            edges.add(new Edge(start.tag(),hit.getKey(),fluid,hit.getValue().length(),direction,unloaded[0]));
        }
        return edges;
    }
}
