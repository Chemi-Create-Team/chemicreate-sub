package net.createkombinat.block.entity;

import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import net.createkombinat.block.ReductionFurnaceBlock;
import net.createkombinat.registry.CEReduction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

public final class ReductionPortBlockEntity extends SmartBlockEntity {
    public ReductionPortBlockEntity(BlockPos pos, BlockState state) {
        super(CEReduction.PORT_ENTITY.get(), pos, state);
    }

    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) { }

    public IFluidHandler port(Direction side) {
        var facing = getBlockState().getValue(ReductionFurnaceBlock.FACING);
        if (side != facing.getClockWise() && side != facing.getCounterClockWise()) return null;
        int index = ((ReductionFurnaceBlock.Part) getBlockState().getBlock()).index();
        var front = worldPosition.relative(facing, index);
        return level.hasChunkAt(front) && level.getBlockEntity(front) instanceof ReductionFurnaceBlockEntity furnace
            && furnace.complete() && furnace.getBlockState().getValue(ReductionFurnaceBlock.FACING) == facing ? furnace.input(index) : null;
    }
}
