package net.createkombinat.block;

import net.createkombinat.block.entity.StirredTankBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** Signed distance from the cell boundary to the outside of the shell, in pixels. */
public final class TowerSurface {
    private TowerSurface() {}

    public static int offset(BlockGetter level, BlockPos pos, BlockState state, Direction side) {
        if (!side.getAxis().isHorizontal()) return 0;
        if (state.getBlock() instanceof FractionatingColumnBlock) return 12;
        if (state.getBlock() instanceof AmmoniaSeparatorBlock) return 4;
        if (state.getBlock() instanceof LargeAbsorptionTowerRingBlock) {
            var centre = ColumnRingBlock.centre(level, pos, state);
            if (centre != null && pos.equals(centre.relative(side))) return -8;
        }
        if (state.getBlock() instanceof CoolerRadiatorBlock && state.getValue(CoolerRadiatorBlock.BODY)) {
            if (pos.equals(CoolerRadiatorBlock.layerCenter(pos, state).relative(side))) return -1;
        }
        if (state.getBlock() instanceof StirredTankBlock && level.getBlockEntity(pos) instanceof StirredTankBlockEntity part) {
            var root = part.getControllerBE();
            if (root != null && root.getWidth() == 3 && pos.equals(root.getBlockPos().offset(1, pos.getY() - root.getBlockPos().getY(), 1).relative(side)))
                return StirredTankBlock.SHELL_APOTHEM - 24;
        }
        return 0;
    }
}
