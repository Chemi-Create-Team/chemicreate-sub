package net.createplant.block.entity;

import java.util.List;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.createplant.block.CentrifugalTurbomachinePartBlock;
import net.createplant.registry.CETurbomachine;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

/** The shaft end of the turbomachine, behind the bearing housing: its outer face takes a Create shaft. It is the drive and carries the machine's stress load, negative while the machine expands gas and returns shaft work. */
public class CentrifugalTurbomachineShaftBlockEntity extends KineticBlockEntity {
    private float load;

    public CentrifugalTurbomachineShaftBlockEntity(BlockPos pos, BlockState state) { super(CETurbomachine.SHAFT_ENTITY.get(), pos, state); }

    public CentrifugalTurbomachineBlockEntity machine() {
        BlockPos centre = CentrifugalTurbomachinePartBlock.centre(worldPosition, getBlockState());
        return level == null || isRemoved() ? null : net.createplant.block.CentrifugalTurbomachineBlock.machineAt(level, centre);
    }

    public void setLoad(float next) {
        if (next == load) return;
        load = next;
        if (hasNetwork()) getOrCreateNetwork().updateStressFor(this, calculateStressApplied());
    }

    /** The shaft power in stress units that the rest of this shaft's network draws, so the machine's own load never feeds back. */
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
