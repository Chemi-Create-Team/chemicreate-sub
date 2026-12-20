package net.createkombinat.block;

import com.simibubi.create.content.fluids.pipes.IAxisPipe;
import com.simibubi.create.content.fluids.pump.PumpBlock;
import net.createkombinat.CreateKombinat;
import net.createkombinat.transport.PipeConnections;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;

public final class ProtrudingShapePlacement {
    private ProtrudingShapePlacement() { }

    public static boolean overlaps(BlockPlaceContext context, BlockState state) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var placed = Shapes.join(state.getShape(level, pos), Shapes.block(), BooleanOp.AND);
        if (placed.isEmpty()) return false;
        for (BlockPos neighbor : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
            if (neighbor.equals(pos) || !level.hasChunkAt(neighbor)) continue;
            var existing = level.getBlockState(neighbor);
            if (existing.isAir() || !BuiltInRegistries.BLOCK.getKey(existing.getBlock()).getNamespace().equals(CreateKombinat.MOD_ID)) continue;
            var shape = existing.getShape(level, neighbor);
            if (shape.isEmpty()) continue;
            int x = neighbor.getX() - pos.getX(), y = neighbor.getY() - pos.getY(), z = neighbor.getZ() - pos.getZ();
            if (Shapes.joinIsNotEmpty(placed, shape.move(x, y, z), BooleanOp.AND)
                && !pipeJoint(state, existing, x, y, z)) return true;
        }
        return false;
    }

    private static boolean pipeJoint(BlockState placed, BlockState existing, int x, int y, int z) {
        if (y != 0 || Math.abs(x) + Math.abs(z) != 1) return false;
        if (!PipeConnections.pipe(placed) && !(placed.getBlock() instanceof IAxisPipe) && !(placed.getBlock() instanceof PumpBlock)) return false;
        Direction port = portAt(existing, x, z);
        if (port == null) return false;
        if (placed.getBlock() instanceof IAxisPipe pipe) return pipe.getAxis(placed) == port.getAxis();
        if (placed.getBlock() instanceof PumpBlock) return PumpBlock.isOpenAt(placed, port.getOpposite());
        return true;
    }

    private static Direction portAt(BlockState existing, int x, int z) {
        if (existing.getBlock() instanceof DirectContactCoolerBlock) {
            Direction front = existing.getValue(DirectContactCoolerBlock.FACING);
            return existing.getValue(DirectContactCoolerBlock.SECTION) != DirectContactCoolerBlock.Section.MIDDLE
                && front.getStepX() == -x && front.getStepZ() == -z ? front : null;
        }
        if (!(existing.getBlock() instanceof FractionatingColumnBlock)) return null;
        int cut = existing.getValue(FractionatingColumnBlock.CUT);
        // The west liquid connections share the air column's oxygen and nitrogen outlet layers.
        return x == -1 && z == 0 && existing.getValue(FractionatingColumnBlock.INLET) > 0 ? Direction.EAST
            : x == 0 && z == 1 && cut > 0 ? Direction.NORTH
            : x == 1 && z == 0 && (cut == 1 || cut == 3) ? Direction.WEST : null;
    }
}
