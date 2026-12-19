package net.createkombinat.block;

import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import java.util.function.Supplier;
import net.createkombinat.registry.CETransport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A cryogenic tank of a fixed section, 1 x 1, 2 x 2 or 3 x 3, centred on a single row of blocks along its axis: each block of the row
 * draws the whole section around itself. A wider tank fills the eight cells around each of its blocks with {@link CryogenicTankShellBlock}s,
 * which give it a body to stand against and take its pipes.
 */
public class SizedCryogenicTankBlock extends CryogenicTankBlock {
    public final int span;

    public SizedCryogenicTankBlock(Properties properties, int span, Supplier<? extends BlockEntityType<? extends FluidTankBlockEntity>> type) {
        super(properties, type);
        this.span = span;
    }

    /** The positive directions of the two axes across a tank lying along {@code axis}; a shell cell's u and v count along them. */
    public static Direction[] across(Direction.Axis axis) {
        return switch (axis) {
            case X -> new Direction[]{Direction.UP, Direction.SOUTH};
            case Y -> new Direction[]{Direction.EAST, Direction.SOUTH};
            case Z -> new Direction[]{Direction.EAST, Direction.UP};
        };
    }

    /** The cell {@code du}, {@code dv} (each -1, 0 or 1) away from {@code core} across the tank. */
    public static BlockPos cell(BlockPos core, Direction.Axis axis, int du, int dv) {
        Direction[] d = across(axis);
        return core.relative(d[0], du).relative(d[1], dv);
    }

    /** Whether every cell the tank's shell needs around {@code core} is free. */
    public boolean roomAround(Level level, BlockPos core, Direction.Axis axis) {
        if (span < 2) return true;
        for (int du = -1; du <= 1; du++)
            for (int dv = -1; dv <= 1; dv++)
                if ((du != 0 || dv != 0) && !level.getBlockState(cell(core, axis, du, dv)).canBeReplaced()) return false;
        return true;
    }

    @Override public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (span < 2 || level.isClientSide || old.is(this)) return;
        Direction.Axis axis = state.getValue(RUN_AXIS);
        for (int du = -1; du <= 1; du++)
            for (int dv = -1; dv <= 1; dv++) {
                if (du == 0 && dv == 0) continue;
                BlockPos at = cell(pos, axis, du, dv);
                if (level.getBlockState(at).canBeReplaced())
                    level.setBlock(at, CETransport.CRYOGENIC_TANK_SHELL.get().defaultBlockState().setValue(CryogenicTankShellBlock.AXIS, axis)
                        .setValue(CryogenicTankShellBlock.U, du + 1).setValue(CryogenicTankShellBlock.V, dv + 1)
                        .setValue(CryogenicTankShellBlock.SIZE, span), 3);
            }
    }

    @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (span > 1 && !level.isClientSide && !next.is(this)) {
            Direction.Axis axis = state.getValue(RUN_AXIS);
            for (int du = -1; du <= 1; du++)
                for (int dv = -1; dv <= 1; dv++) {
                    BlockPos at = cell(pos, axis, du, dv);
                    BlockState shell = level.getBlockState(at);
                    if ((du != 0 || dv != 0) && shell.getBlock() instanceof CryogenicTankShellBlock && CryogenicTankShellBlock.core(at, shell).equals(pos))
                        level.removeBlock(at, false);
                }
        }
        super.onRemove(state, level, pos, next, moving);
    }
}
