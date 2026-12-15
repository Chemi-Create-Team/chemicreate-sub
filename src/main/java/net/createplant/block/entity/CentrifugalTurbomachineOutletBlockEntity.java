package net.createplant.block.entity;

import java.util.List;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.createplant.block.CentrifugalTurbomachineBlock;
import net.createplant.block.CentrifugalTurbomachinePartBlock;
import net.createplant.registry.CETurbomachine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** A discharge cell: the top face gives the machine's compressed gas to a pipe, or takes the gas the expansion turbine expands. A cell of the west column is a suction nozzle instead: its top face feeds a second gas into the eye's suction. */
public class CentrifugalTurbomachineOutletBlockEntity extends BlockEntity implements IHaveGoggleInformation {
    public CentrifugalTurbomachineOutletBlockEntity(BlockPos pos, BlockState state) { super(CETurbomachine.OUTLET_ENTITY.get(), pos, state); }

    private CentrifugalTurbomachineBlockEntity machine() {
        return level == null || isRemoved() ? null : CentrifugalTurbomachineBlock.machineAt(level, CentrifugalTurbomachinePartBlock.centre(worldPosition, getBlockState()));
    }

    public IFluidHandler port(Direction side) {
        var machine = side == Direction.UP ? machine() : null;
        if (machine == null) return null;
        var state = getBlockState();
        return CentrifugalTurbomachinePartBlock.isSuctionBranch(state) ? machine.intake(state.getValue(CentrifugalTurbomachinePartBlock.Z) == 0 ? 0 : 1) : machine.discharge();
    }

    @Override public boolean addToGoggleTooltip(List<Component> text, boolean sneaking) {
        var machine = machine();
        if (machine == null) return false;
        text.add(Component.translatable("turbomachine.create_refinery_n_reactors." + (CentrifugalTurbomachinePartBlock.isSuctionBranch(getBlockState()) ? "suction_port" : machine.expanding() ? "feed_port" : "outlet")));
        return machine.addToGoggleTooltip(text, sneaking);
    }
}
