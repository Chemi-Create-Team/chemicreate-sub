package net.createkombinat.dcs;

import com.simibubi.create.content.fluids.FluidPropagator;
import java.util.*;
import net.createkombinat.compat.display.MachineReadings;
import net.createkombinat.control.ProcessMeasurement;
import net.createkombinat.thermal.FluidPipeTopology;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.capabilities.Capabilities;

/** Finds which plant nodes are joined by Create fluid pipes, so the P&ID can draw the lines between them. */
public final class PipeTopology {
    private PipeTopology() { }

    /** A pipe run between two nodes. {@code direction} is 1 from→to, -1 to→from, 0 unknown; {@code unverified} when the scan met an unloaded chunk. */
    public record Edge(String from,String to,String fluid,int length,int direction,boolean unverified,List<BlockPos> path) {
        /** {@code path} is the pipe run from {@code from} to {@code to}; it lives only until the next rescan and is neither saved nor synced. */
        public Edge(String from,String to,String fluid,int length,int direction,boolean unverified) { this(from,to,fluid,length,direction,unverified,List.of()); }
    }

    static final int PIPE_CAP=512;
    private static final int BLOCK_CAP=1024;
    private record Start(String tag,BlockPos from,Direction dir) { }
    private record Step(BlockPos parent,Direction entry,int depth,int direction) { }
    private record Hit(int length,BlockPos last,int direction) { }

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
                if (!tag.equals(map.get(next)) && level.hasChunkAt(next) && FluidPipeTopology.opens(level,next,dir.getOpposite()) && port(level,block,dir)) starts.add(new Start(tag,block,dir));
            }
        });
        // Walks from both ends of one run find it twice (sharing pipes); separate runs between the same two machines (feed and return) are kept apart.
        var flow=new StaticPipeFlow(level);
        var best=new ArrayList<Edge>();
        var footprintsByRoot=new HashMap<BlockPos,Set<BlockPos>>();
        for (var start:starts) for (var found:walk(level,map,start,flow,footprintsByRoot)) {
            var key=Set.of(found.from(),found.to());
            int same=-1;
            for (int i=0;i<best.size() && same<0;i++) {
                var old=best.get(i);
                if (key.equals(Set.of(old.from(),old.to())) && (old.path().isEmpty() || found.path().isEmpty() || !Collections.disjoint(old.path(),found.path()))) same=i;
            }
            if (same<0) best.add(found);
            else if (found.length()<best.get(same).length()) best.set(same,found);
        }
        return List.copyOf(best);
    }

    static boolean port(ServerLevel level,BlockPos pos,Direction face) {
        return level.hasChunkAt(pos) && level.getCapability(Capabilities.FluidHandler.BLOCK,pos,face)!=null;
    }

    /** The root of the machine {@code pos} belongs to (owner BE or Create multiblock controller), else null. */
    static BlockPos machine(ServerLevel level,BlockPos pos) {
        var be=level.getBlockEntity(pos);
        if (be==null) return null;
        if (be instanceof net.createkombinat.block.entity.CentrifugalTurbomachinePortBlockEntity)
            return net.createkombinat.block.CentrifugalTurbomachinePartBlock.centre(pos,be.getBlockState());
        if (be instanceof net.createkombinat.block.entity.PlateFinHeatExchangerBlockEntity stack) {
            var top=stack.controller();
            return top==null ? null : top.getBlockPos();
        }
        var owner=MachineReadings.owner(be);
        if (owner!=null) return owner.getBlockPos();
        return be instanceof com.simibubi.create.foundation.blockEntity.IMultiBlockEntityContainer multi && multi.getControllerBE() instanceof net.minecraft.world.level.block.entity.BlockEntity c ? c.getBlockPos() : null;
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
        if (device instanceof net.createkombinat.block.entity.PlateFinHeatExchangerBlockEntity stack) {
            var top=stack.controller();
            if (top==null) return set;
            var facing=net.createkombinat.block.PlateFinHeatExchangerBlock.FACING;
            for (var p=top.getBlockPos();set.size()<BLOCK_CAP;p=p.below()) {
                var state=level.getBlockState(p);
                if (!state.is(top.getBlockState().getBlock()) || state.getValue(facing)!=top.getBlockState().getValue(facing)) break;
                set.add(p);
            }
            return set;
        }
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

    private static List<Edge> walk(ServerLevel level,Map<BlockPos,String> map,Start start,StaticPipeFlow flow,Map<BlockPos,Set<BlockPos>> footprints) {
        var seen=new HashMap<BlockPos,Step>();
        var queue=new ArrayDeque<BlockPos>();
        var hits=new LinkedHashMap<String,Hit>();
        boolean unloaded=false;
        queue.add(start.from());
        while (!queue.isEmpty()) {
            var cur=queue.remove();
            var step=seen.get(cur);
            int depth=step==null ? 0 : step.depth();
            int direction=step==null ? flow.port(cur,start.dir()) : step.direction();
            var sides=EnumSet.noneOf(Direction.class);
            if (step==null) sides.add(start.dir());
            else for (var side:Direction.values()) if (FluidPipeTopology.opens(level,cur,side)) sides.add(side);
            int[] roles=step!=null && sides.size()>=3 ? flow.junction(cur) : null;
            for (var dir:sides) {
                var next=cur.relative(dir);
                if (seen.containsKey(next) || next.equals(start.from())) continue;
                if (!level.hasChunkAt(next)) { unloaded=true;continue; }
                int sign=direction;
                if (roles!=null) {
                    int entering=-roles[step.entry().getOpposite().ordinal()],leaving=roles[dir.ordinal()];
                    if (entering*leaving<0) continue;
                    int turn=entering!=0 ? entering : leaving;
                    if (sign*turn<0) continue;
                    if (sign==0) sign=turn;
                }
                boolean pipe=FluidPropagator.getPipe(level,next)!=null;
                var back=dir.getOpposite();
                if (pipe ? !FluidPipeTopology.opens(level,next,back) : !port(level,next,back)) continue;
                int toward=-flow.port(next,back);
                if (sign*toward<0) continue;
                if (sign==0) sign=toward;
                var tag=map.get(next);
                if (tag!=null) {
                    if (!tag.equals(start.tag())) hits.putIfAbsent(tag,new Hit(depth,cur,sign));
                    continue;
                }
                if (seen.size()>=PIPE_CAP) continue;
                seen.put(next,new Step(cur,dir,depth+1,sign));
                if (pipe) { queue.add(next);continue; }

                // An unlinked device only joins compatible ports of the same circuit.
                var root=machine(level,next);
                if (root==null) continue;
                var cells=footprints.computeIfAbsent(root,m->footprint(level,m));
                for (var cell:cells) for (var side:Direction.values()) {
                    var p=cell.relative(side);
                    if (cells.contains(p) || p.equals(cur) || seen.containsKey(p) || !level.hasChunkAt(p)
                        || !FluidPipeTopology.opens(level,p,side.getOpposite()) || !port(level,cell,side)
                        || !flow.through(next,back,cell,side,root)) continue;
                    int out=flow.port(cell,side),into=-flow.port(p,side.getOpposite());
                    if (out*into<0 || sign*out<0 || sign*into<0) continue;
                    int way=sign!=0 ? sign : out!=0 ? out : into;
                    var other=map.get(p);
                    if (other!=null) {
                        if (!other.equals(start.tag())) hits.putIfAbsent(other,new Hit(depth+2,next,way));
                    } else if (seen.size()<PIPE_CAP) { seen.put(p,new Step(next,side,depth+2,way));queue.add(p); }
                }
            }
        }
        var edges=new ArrayList<Edge>();
        for (var hit:hits.entrySet()) {
            var path=new ArrayList<BlockPos>();
            for (var p=hit.getValue().last();seen.containsKey(p);p=seen.get(p).parent()) path.add(p);
            Collections.reverse(path);
            edges.add(new Edge(start.tag(),hit.getKey(),PlantTopologyScanner.fluid(level,path),hit.getValue().length(),hit.getValue().direction(),unloaded,List.copyOf(path)));
        }
        return edges;
    }
}
