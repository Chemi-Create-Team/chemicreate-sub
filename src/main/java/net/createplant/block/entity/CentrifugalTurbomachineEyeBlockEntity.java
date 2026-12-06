package net.createplant.block.entity;

import java.util.List;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.createplant.block.CentrifugalTurbomachinePartBlock;
import net.createplant.registry.CETurbomachine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** An eye of the turbomachine: its outer face takes a Create shaft or a gas pipe. The turning eye is the drive and carries the machine's stress load, negative while the machine expands gas and returns shaft work. */
public class CentrifugalTurbomachineEyeBlockEntity extends KineticBlockEntity {
    private float load;

    public CentrifugalTurbomachineEyeBlockEntity(BlockPos pos, BlockState state) { super(CETurbomachine.EYE_ENTITY.get(), pos, state); }

    public CentrifugalTurbomachineBlockEntity machine() {
        BlockPos centre = CentrifugalTurbomachinePartBlock.centre(worldPosition, getBlockState());
        return level == null || isRemoved() ? null : net.createplant.block.CentrifugalTurbomachineBlock.machineAt(level, centre);
    }

    public IFluidHandler port(Direction side) {
        var machine = side == CentrifugalTurbomachinePartBlock.outward(getBlockState()) ? machine() : null;
        return machine == null ? null : machine.intake(getBlockState().getValue(CentrifugalTurbomachinePartBlock.Z) == 0 ? 0 : 1);
    }

    public void setLoad(float next) {
        if (next == load) return;
        load = next;
        if (hasNetwork()) getOrCreateNetwork().updateStressFor(this, calculateStressApplied());
    }

    /** The shaft power in stress units that the rest of this eye's network draws, so the machine's own load never feeds back. */
    public double demand() {
        if (!hasNetwork()) return 0;
        var network = getOrCreateNetwork();
        double total = 0;
        for (var member : network.members.keySet()) if (member != this) total += network.getActualStressOf(member);
        return Math.max(0, total);
    }

    @Override public float calculateStressApplied() { return lastStressApplied = load; }

    @Override public boolean addToGoggleTooltip(List<Component> text, boolean sneaking) {
        var machine = machine();
        boolean machineLines = machine != null && machine.addToGoggleTooltip(text, sneaking);
        return super.addToGoggleTooltip(text, sneaking) || machineLines;
    }
}
