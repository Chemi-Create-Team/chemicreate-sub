package net.createkombinat.block.entity;

import net.createkombinat.block.SizedCryogenicTankBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Unit tanks form square sections. Prefabricated sections already account for their entire volume. */
public class SizedCryogenicTankBlockEntity extends CryogenicTankBlockEntity {
    public SizedCryogenicTankBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    private int span() { return getBlockState().getBlock() instanceof SizedCryogenicTankBlock block ? block.span : 1; }

    @Override public int getMaxWidth() { return span() == 1 ? 3 : 1; }

    @Override public int getMaxLength(Direction.Axis axis, int width) {
        if (axis != getMainConnectionAxis()) return getMaxWidth();
        return switch (span() == 1 ? width : span()) {
            case 3 -> 15;
            case 2 -> 12;
            default -> 5;
        };
    }

    @Override public int getTotalTankSize() { return super.getTotalTankSize() * span() * span(); }

    @Override public void applyFluidTankSize(int blocks) { super.applyFluidTankSize(blocks * span() * span()); }
}
