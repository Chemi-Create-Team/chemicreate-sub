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

/** A gas port of the turbomachine. The eye takes the compressor's suction gas on its front face, or gives the turbine's exhaust; the top face of the discharge cell gives the compressor's gas or takes the turbine's inlet gas; the compressor's second suction nozzle feeds a second gas into the eye's suction. */
public class CentrifugalTurbomachinePortBlockEntity extends BlockEntity implements IHaveGoggleInformation {
    public CentrifugalTurbomachinePortBlockEntity(BlockPos pos, BlockState state) { super(CETurbomachine.PORT_ENTITY.get(), pos, state); }

    private CentrifugalTurbomachineBlockEntity machine() {
        return level == null || isRemoved() ? null : CentrifugalTurbomachineBlock.machineAt(level, CentrifugalTurbomachinePartBlock.centre(worldPosition, getBlockState()));
    }

    public IFluidHandler port(Direction side) {
        var state = getBlockState();
        if (side != (CentrifugalTurbomachinePartBlock.isEye(state) ? state.getValue(CentrifugalTurbomachinePartBlock.FACING) : Direction.UP)) return null;
        var machine = machine();
        if (machine == null) return null;
        return CentrifugalTurbomachinePartBlock.isDischarge(state) ? machine.discharge() : machine.intake();
    }

    @Override public boolean addToGoggleTooltip(List<Component> text, boolean sneaking) {
        var machine = machine();
        if (machine == null) return false;
        var state = getBlockState();
        text.add(Component.translatable("turbomachine.create_refinery_n_reactors." + (CentrifugalTurbomachinePartBlock.isEye(state) ? machine.expanding() ? "exhaust" : "suction_eye"
            : CentrifugalTurbomachinePartBlock.isSuctionBranch(state) ? "suction_port" : machine.expanding() ? "feed_port" : "outlet")));
        return machine.addToGoggleTooltip(text, sneaking);
    }
}
