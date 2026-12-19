package net.createkombinat.block.entity;

import net.createkombinat.block.MolecularSieveAdsorberBlock;
import net.createkombinat.block.MolecularSieveAdsorberPartBlock;
import net.createkombinat.registry.CEAirSeparation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** A skid cell with a gas port (top: wet gas in at the front, vent out upward; bottom: dry gas out at the front); it forwards to the controller. */
public class MolecularSieveAdsorberPartBlockEntity extends BlockEntity {
    public MolecularSieveAdsorberPartBlockEntity(BlockPos pos, BlockState state) { super(CEAirSeparation.PART_ENTITY.get(), pos, state); }

    public IFluidHandler port(Direction side) {
        if (level == null || isRemoved()) return null;
        var state = getBlockState();
        var machine = MolecularSieveAdsorberBlock.machineAt(level, MolecularSieveAdsorberPartBlock.centre(worldPosition, state));
        if (machine == null) return null;
        boolean front = side == state.getValue(MolecularSieveAdsorberPartBlock.FACING);
        if (state.getValue(MolecularSieveAdsorberPartBlock.Y) == 2) return front ? machine.feedPort() : side == Direction.UP ? machine.ventPort() : null;
        return front ? machine.dryPort() : null;
    }
}
