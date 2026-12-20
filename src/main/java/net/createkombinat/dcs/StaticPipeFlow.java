package net.createkombinat.dcs;

import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.pump.PumpBlock;
import java.util.*;
import net.createkombinat.block.CentrifugalTurbomachineBlock;
import net.createkombinat.block.CentrifugalTurbomachinePartBlock;
import net.createkombinat.block.CoolerRadiatorBlock;
import net.createkombinat.block.ExchangerStructure;
import net.createkombinat.block.PlateFinHeatExchangerBlock;
import net.createkombinat.block.ProcessPorts;
import net.createkombinat.block.entity.*;
import net.createkombinat.thermal.FluidPipeTopology;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Structural evidence for one scan. Positive means outward from the block or junction, negative inward. */
final class StaticPipeFlow {
    private final ServerLevel level;
    private final Map<BlockPos,int[]> junctions=new HashMap<>();
    private record Face(BlockPos pos,Direction side) { }

    StaticPipeFlow(ServerLevel level) { this.level=level; }

    int port(BlockPos pos,Direction side) {
        var state=level.getBlockState(pos);
        if (state.getBlock() instanceof PumpBlock) {
            var facing=state.getValue(BlockStateProperties.FACING);
            return side==facing ? 1 : side==facing.getOpposite() ? -1 : 0;
        }
        var be=level.getBlockEntity(pos);
        if (be instanceof CentrifugalTurbomachineBlockEntity machine) return machine.expanding() ? 1 : -1;
        if (be instanceof CentrifugalTurbomachinePortBlockEntity) {
            var machine=CentrifugalTurbomachineBlock.machineAt(level,CentrifugalTurbomachinePartBlock.centre(pos,state));
            return machine==null ? 0 : machine.expanding() ? -1 : 1;
        }
        if (be instanceof AmmoniaSeparatorBlockEntity) return side.getAxis().isVertical() ? 1 : -1;
        if (be instanceof PlateFinHeatExchangerBlockEntity) {
            boolean top=state.getValue(PlateFinHeatExchangerBlock.SECTION)==PlateFinHeatExchangerBlock.Section.TOP;
            return top==(side==state.getValue(PlateFinHeatExchangerBlock.FACING)) ? -1 : 1;
        }
        if (be instanceof RadiatorBlockEntity) return state.getValue(CoolerRadiatorBlock.OUTLET) ? 1 : -1;
        // A bottom side on a reaction tower accepts feeds AND gives products.
        if (be instanceof ReactionTowerBlockEntity tower && side.getAxis().isHorizontal() && tower.owner()!=null
            && tower.owner().getBlockPos().getY()==pos.getY()) return 0;
        if (be==null || FluidPropagator.getPipe(level,pos)!=null) return 0;
        var kind=ProcessPorts.fixed(be,side);
        return kind==ProcessPorts.Kind.INLET ? -1 : kind==ProcessPorts.Kind.OUTLET || kind==ProcessPorts.Kind.DRAIN ? 1 : 0;
    }

    boolean through(BlockPos entry,Direction in,BlockPos exit,Direction out,BlockPos root) {
        var owner=level.getBlockEntity(root);
        if (owner instanceof ReactorMachineBlockEntity machine && machine.exchanger()!=null) {
            var shell=ExchangerStructure.shellSide(machine);
            var axis=ExchangerStructure.along(machine).getAxis();
            return in==shell ? out==shell && entry.get(axis)!=exit.get(axis) : in==out.getOpposite();
        }
        if (owner instanceof PlateFinHeatExchangerBlockEntity) return in==out && entry.getY()!=exit.getY();
        int a=port(entry,in),b=port(exit,out);
        if (a!=0 && b!=0) return a!=b;
        return in==out.getOpposite();
    }

    int[] junction(BlockPos pos) {
        return junctions.computeIfAbsent(pos,p->{
            var roles=new int[6];
            boolean supply=false,demand=false;
            for (var d:Direction.values()) if (FluidPipeTopology.opens(level,p,d)) {
                int role=trace(p,d);
                roles[d.ordinal()]=role;
                supply|=role==-1;demand|=role==1;
            }
            // A supplied header distributes to passive branches. A suction header draws from them.
            for (int i=0;i<roles.length;i++) {
                if (roles[i]==0) roles[i]=supply ? 1 : demand ? -1 : 0;
                else if (roles[i]==UNKNOWN) roles[i]=0;
            }
            return roles;
        });
    }

    private static final int UNKNOWN=2;

    /** Follow an arm across passive tees to pumps or equipment. Never infer across a loop, a scan limit or contradictory evidence. */
    private int trace(BlockPos origin,Direction side) {
        var queue=new ArrayDeque<Face>();
        var seen=new HashSet<BlockPos>();
        queue.add(new Face(origin,side));
        int role=0;
        while (!queue.isEmpty()) {
            var face=queue.remove();
            var next=face.pos().relative(face.side());
            if (!level.hasChunkAt(next) || next.equals(origin) || seen.size()>=PipeTopology.PIPE_CAP) return UNKNOWN;
            var back=face.side().getOpposite();
            boolean pipe=FluidPropagator.getPipe(level,next)!=null;
            if (pipe ? !FluidPipeTopology.opens(level,next,back) : !PipeTopology.port(level,next,back)) continue;
            if (!pipe || level.getBlockState(next).getBlock() instanceof PumpBlock) {
                int sign=-port(next,back);
                if (sign!=0 && role==-sign) return UNKNOWN;
                if (sign!=0) role=sign;
            } else if (seen.add(next)) {
                for (var d:Direction.values()) if (d!=back && FluidPipeTopology.opens(level,next,d)) queue.add(new Face(next,d));
            }
        }
        return role;
    }
}
