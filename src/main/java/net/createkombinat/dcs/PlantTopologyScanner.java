package net.createkombinat.dcs;

import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.pump.PumpBlock;
import java.util.*;
import net.createkombinat.block.entity.SmartControlPipeBlockEntity;
import net.createkombinat.thermal.FluidPipeTopology;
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
    public record Node(BlockPos root,DeviceType type,String tag,Item item,int columnHeight) {
        public Node(BlockPos root,DeviceType type,String tag,Item item) { this(root,type,tag,item,0); }
    }
    /** A connection from node {@code from} to node {@code to} (indices); {@code directed} when the flow direction is known, else the scan order. {@code flow} is an estimate in mB/t (0 = unknown). */
    public record Edge(int from,int to,String fluid,int flow,boolean flowing,boolean directed,List<BlockPos> pipes,List<Fitting> fittings) {
        public Edge(int from,int to,String fluid,int flow,boolean flowing,boolean directed,List<BlockPos> pipes) { this(from,to,fluid,flow,flowing,directed,pipes,List.of()); }
        public Edge live(String fluid,int flow,boolean flowing) { return new Edge(from,to,fluid,flow,flowing,directed,pipes,fittings); }
    }
    /** A pump or valve in a pipe run: its block's item id and where it sits along the run, 0 at the sending end and 1 at the receiving end. */
    /** A pump or valve on a run, where it sits along it, its block, and for a ratio-following control valve the valve it follows (else null). */
    public record Fitting(String item,float at,BlockPos pos,BlockPos leader) { }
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

    /**
     * The graph an instrument board draws: one node per device read by a link of the network (several links on one device count once), and the network's pipe
     * connections between them, found by {@link PipeTopology} through every unlinked pipe, pump, valve and machine in between.
     */
    public static Graph of(ServerLevel level,PlantNetworkSavedData.Network network) {
        var nodes=new ArrayList<Node>();
        var edges=new ArrayList<Edge>();
        var index=new HashMap<String,Integer>();
        var byDevice=new HashMap<BlockPos,Integer>();
        for (var n:network.nodes.values()) {
            if (n.device==null || n.type==null || n.tag==null || !n.device.dimension().equals(level.dimension())) continue;
            var at=byDevice.get(n.device.pos());
            if (at==null) {
                at=nodes.size();byDevice.put(n.device.pos(),at);
                boolean loaded=level.isLoaded(n.device.pos());
                int height=loaded && level.getBlockEntity(n.device.pos()) instanceof net.createkombinat.block.entity.FractionatingColumnBlockEntity column ? column.getHeight() : 0;
                nodes.add(new Node(n.device.pos(),DeviceType.valueOf(n.type),n.tag,loaded ? icon(level,n.device.pos()) : net.minecraft.world.item.Items.AIR,height));
            }
            index.put(n.tag,at);
        }
        var seen=new HashSet<List<Object>>();
        for (var e:network.edges) {
            Integer a=index.get(e.from()),b=index.get(e.to());
            if (a==null || b==null || a.equals(b)) continue;
            int from=e.direction()<0 ? b : a,to=e.direction()<0 ? a : b;
            if (seen.add(List.of(Set.of(from,to),Set.copyOf(e.path())))) {
                // The path runs from the edge's own `from`; a pump pointing the other way swapped the ends.
                var pipes=new ArrayList<>(e.path());
                if (e.direction()<0) java.util.Collections.reverse(pipes);
                edges.add(new Edge(from,to,e.fluid(),0,false,e.direction()!=0,List.copyOf(pipes),fittings(level,pipes)));
            }
        }
        return new Graph(nodes,edges);
    }

    /** The pumps and valves along {@code pipes}, in order. */
    static List<Fitting> fittings(ServerLevel level,List<BlockPos> pipes) {
        var out=new ArrayList<Fitting>();
        for (int i=0;i<pipes.size();i++) {
            var block=level.getBlockState(pipes.get(i)).getBlock();
            if (block instanceof com.simibubi.create.content.fluids.pump.PumpBlock || block instanceof com.simibubi.create.content.fluids.pipes.valve.FluidValveBlock
                || block instanceof net.createkombinat.block.SmartControlPipeBlock || block instanceof net.createkombinat.block.PressureValveBlock)
                out.add(new Fitting(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(block.asItem()).toString(),(i+.5f)/pipes.size(),pipes.get(i).immutable(),
                    level.getBlockEntity(pipes.get(i)) instanceof SmartControlPipeBlockEntity valve && valve.panel()==null && valve.master()!=null
                        && level.getBlockState(valve.master()).getBlock() instanceof net.createkombinat.block.SmartControlPipeBlock ? valve.master() : null));
        }
        return List.copyOf(out);
    }

    /** The device's block item, else the item its block picks (a heat exchanger's controller has no item of its own). */
    private static Item icon(ServerLevel level,BlockPos pos) {
        var state=level.getBlockState(pos);
        var item=state.getBlock().asItem();
        return item!=net.minecraft.world.item.Items.AIR ? item : state.getCloneItemStack(new net.minecraft.world.phys.BlockHitResult(pos.getCenter(),Direction.UP,pos,false),level,pos,null).getItem();
    }
}
