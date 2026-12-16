package net.createplant.dcs;

import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.pump.PumpBlock;
import java.util.*;
import net.createplant.block.entity.SmartControlPipeBlockEntity;
import net.createplant.thermal.FluidPipeTopology;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Scans a whole plant into a directed graph for the process graphic panel. Unlike {@link PipeTopology} every machine reached is a node and nothing is pass-through:
 * the walk leaves each node by all of its ports. Smart control pipes are nodes inline; pipe runs between nodes (pumps included) collapse into one edge whose direction the pumps give.
 */
public final class PlantTopologyScanner {
    public static final int MAX_NODES=64,MAX_PIPES=4096,MAX_EDGE_PIPES=64;
    private PlantTopologyScanner() { }

    /** A device of the plant: its root block (controller or centre), type, P&ID tag (TK-101...) and the block item drawn as its icon. */
    public record Node(BlockPos root,DeviceType type,String tag,Item item) { }
    /** A connection from node {@code from} to node {@code to} (indices); {@code directed} when the flow direction is known, else the scan order. {@code flow} is an estimate in mB/t (0 = unknown). */
    public record Edge(int from,int to,String fluid,int flow,boolean flowing,boolean directed,List<BlockPos> pipes) {
        public Edge live(String fluid,int flow,boolean flowing) { return new Edge(from,to,fluid,flow,flowing,directed,pipes); }
    }
    public record Graph(List<Node> nodes,List<Edge> edges) { }
    private record Step(BlockPos parent,Direction entry) { }
    private record Hit(BlockPos last,Direction entry) { }

    /** The root block of the plant device at {@code pos} (an inline pipe node or a machine), or null. */
    public static BlockPos root(ServerLevel level,BlockPos pos) { return inline(level,pos) ? pos : PipeTopology.machine(level,pos); }

    private static boolean inline(BlockGetter level,BlockPos pos) { return FluidPropagator.getPipe(level,pos)!=null && level.getBlockEntity(pos) instanceof SmartControlPipeBlockEntity; }
    // Pumps are part of the line, not devices: a playtest plant has a booster pump every few pipes, and the P&ID shows the flow direction they give instead.

    /** Whether any of the pipes carries a complete, non-empty flow. */
    public static boolean flowing(BlockGetter level,List<BlockPos> pipes) {
        for (var pos:pipes) {
            var pipe=FluidPropagator.getPipe(level,pos);
            if (pipe!=null) for (var side:Direction.values()) {
                var flow=pipe.getFlow(side);
                if (flow!=null && flow.complete && !flow.fluid.isEmpty()) return true;
            }
        }
        return false;
    }

    /** The registry id of the first fluid flowing in any of the pipes, or "". */
    public static String fluid(ServerLevel level,List<BlockPos> pipes) {
        for (var pos:pipes) {
            var id=PipeTopology.fluid(level,pos);
            if (!id.isEmpty()) return id;
        }
        return "";
    }

    /** The graph of the plant reached from the device at {@code start}; empty when there is none. */
    public static Graph scan(ServerLevel level,BlockPos start) {
        var nodes=new ArrayList<Node>();
        var edges=new ArrayList<Edge>();
        var index=new HashMap<BlockPos,Integer>();
        var counts=new HashMap<String,Integer>();
        var queue=new ArrayDeque<BlockPos>();
        var first=root(level,start);
        if (first==null) return new Graph(nodes,edges);
        add(level,first,nodes,index,counts);
        queue.add(first);
        int[] pipes={0};
        while (!queue.isEmpty()) {
            var origin=queue.poll();
            boolean pipe=inline(level,origin);
            var cells=pipe ? Set.of(origin) : PipeTopology.footprint(level,origin);
            var hits=new LinkedHashMap<BlockPos,Hit>();
            var seen=new HashMap<BlockPos,Step>();
            var walk=new ArrayDeque<BlockPos>();
            for (var cell:cells) for (var dir:Direction.values()) {
                var next=cell.relative(dir);
                if (cells.contains(next) || !level.hasChunkAt(next) || !(pipe ? FluidPipeTopology.opens(level,cell,dir) && joins(level,next,dir) : FluidPipeTopology.opens(level,next,dir.getOpposite()))) continue;
                visit(level,origin,cell,dir,seen,walk,hits,pipes);
            }
            while (!walk.isEmpty()) {
                var cur=walk.poll();
                for (var dir:Direction.values()) {
                    var next=cur.relative(dir);
                    if (FluidPipeTopology.opens(level,cur,dir) && level.hasChunkAt(next) && joins(level,next,dir)) visit(level,origin,cur,dir,seen,walk,hits,pipes);
                }
            }
            for (var hit:hits.entrySet()) {
                int a=index.get(origin);
                var target=hit.getKey();
                Integer known=index.get(target);
                final Integer other=known;
                if (other!=null && edges.stream().anyMatch(e->e.from()==a && e.to()==other || e.from()==other && e.to()==a)) continue;
                var path=new ArrayList<BlockPos>();var entries=new ArrayList<Direction>();
                for (var p=hit.getValue().last();seen.containsKey(p);p=seen.get(p).parent()) { path.add(0,p);entries.add(0,seen.get(p).entry()); }
                if (merges(level,path,entries,hit.getValue().entry())) continue;
                if (known==null) {
                    if (nodes.size()>=MAX_NODES) continue;
                    known=add(level,target,nodes,index,counts);
                    queue.add(target);
                }
                int dir=direction(level,origin,target,path,entries,hit.getValue().entry());
                var carried=new ArrayList<>(path);
                if (pipe) carried.add(origin);
                if (inline(level,target)) carried.add(target);
                var fluid=fluid(level,carried);
                int flow=0;
                for (var p:List.of(origin,target)) if (level.getBlockEntity(p) instanceof SmartControlPipeBlockEntity valve) flow=Math.round(valve.flowRate()*SmartControlPipeBlockEntity.BASE_FLOW);
                var kept=carried.size()>MAX_EDGE_PIPES ? List.copyOf(carried.subList(0,MAX_EDGE_PIPES)) : List.copyOf(carried);
                edges.add(dir<0 ? new Edge(known,a,fluid,flow,flowing(level,kept),true,kept) : new Edge(a,known,fluid,flow,flowing(level,kept),dir>0,kept));
            }
        }
        return new Graph(nodes,edges);
    }

    private static int add(ServerLevel level,BlockPos root,List<Node> nodes,Map<BlockPos,Integer> index,Map<String,Integer> counts) {
        var be=level.getBlockEntity(root);
        var type=be==null ? DeviceType.EQUIPMENT : DeviceType.classify(be);
        int number=counts.merge(type.letters,101,(old,one)->old+1);
        index.put(root,nodes.size());
        nodes.add(new Node(root,type,type.letters+"-"+number,level.getBlockState(root).getBlock().asItem()));
        return nodes.size()-1;
    }

    /** Whether the block entered by travelling {@code dir} is a machine, or a pipe open on the side it is entered from. */
    private static boolean joins(BlockGetter level,BlockPos next,Direction dir) { return FluidPropagator.getPipe(level,next)==null || FluidPipeTopology.opens(level,next,dir.getOpposite()); }

    /** Steps from {@code from} in {@code dir} onto the next block: a node ends the run as a hit, a plain pipe extends it. */
    private static void visit(ServerLevel level,BlockPos origin,BlockPos from,Direction dir,Map<BlockPos,Step> seen,Deque<BlockPos> walk,Map<BlockPos,Hit> hits,int[] pipes) {
        var next=from.relative(dir);
        if (FluidPropagator.getPipe(level,next)==null || inline(level,next)) {
            var root=root(level,next);
            if (root!=null && !root.equals(origin)) hits.putIfAbsent(root,new Hit(from,dir));
        } else if (!seen.containsKey(next) && pipes[0]<MAX_PIPES) {
            pipes[0]++;
            seen.put(next,new Step(from,dir));
            walk.add(next);
        }
    }

    /** Whether the path crosses a tee where two feeds flow in from both of its sides: those feeds join, they don't feed each other. */
    private static boolean merges(ServerLevel level,List<BlockPos> path,List<Direction> entries,Direction last) {
        for (int i=0;i<path.size();i++) {
            int open=0;
            for (var d:Direction.values()) if (FluidPipeTopology.opens(level,path.get(i),d)) open++;
            if (open>=3 && PipeTopology.inbound(level,path.get(i),entries.get(i).getOpposite()) && PipeTopology.inbound(level,path.get(i),i+1<path.size() ? entries.get(i+1) : last)) return true;
        }
        return false;
    }

    /** 1 origin→target, -1 target→origin, 0 unknown: a pump's facing decides first, then the flow Create shows at the ends of the run. */
    private static int direction(ServerLevel level,BlockPos origin,BlockPos target,List<BlockPos> path,List<Direction> entries,Direction last) {
        var out=path.isEmpty() ? last : entries.get(0);
        var pump=level.getBlockState(origin);
        if (pump.getBlock() instanceof PumpBlock) {
            var facing=pump.getValue(BlockStateProperties.FACING);
            if (facing==out) return 1;
            if (facing==out.getOpposite()) return -1;
        }
        pump=level.getBlockState(target);
        if (pump.getBlock() instanceof PumpBlock) {
            var facing=pump.getValue(BlockStateProperties.FACING);
            if (facing==last) return 1;
            if (facing==last.getOpposite()) return -1;
        }
        for (int i=0;i<path.size();i++) {
            var state=level.getBlockState(path.get(i));
            if (state.getBlock() instanceof PumpBlock) {
                var facing=state.getValue(BlockStateProperties.FACING);
                if (facing==entries.get(i)) return 1;
                if (facing==entries.get(i).getOpposite()) return -1;
            }
        }
        if (!path.isEmpty()) {
            var near=FluidPropagator.getPipe(level,path.get(0)).getFlow(entries.get(0).getOpposite());
            if (near!=null && !near.fluid.isEmpty()) return near.inbound ? 1 : -1;
            var far=FluidPropagator.getPipe(level,path.get(path.size()-1)).getFlow(last);
            if (far!=null && !far.fluid.isEmpty()) return far.inbound ? -1 : 1;
        }
        return 0;
    }
}
