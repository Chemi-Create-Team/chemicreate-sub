package net.createkombinat.block.entity;

import net.createkombinat.block.SizedCryogenicTankBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** A fixed-section cryogenic tank: one block across, a run of up to 5 (1 x 1), 12 (2 x 2) or 15 (3 x 3) blocks, holding the section's volume per block. */
public class SizedCryogenicTankBlockEntity extends CryogenicTankBlockEntity {
    public SizedCryogenicTankBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    private int span() { return getBlockState().getBlock() instanceof SizedCryogenicTankBlock block ? block.span : 1; }

    @Override public int getMaxWidth() { return 1; }

    @Override public int getMaxLength(Direction.Axis axis, int width) { return axis == getMainConnectionAxis() ? new int[] {0, 5, 12, 15}[span()] : 1; }

    @Override public int getTotalTankSize() { return super.getTotalTankSize() * span() * span(); }

    @Override public void applyFluidTankSize(int blocks) { super.applyFluidTankSize(blocks * span() * span()); }
}
