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
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ProtrudingShapePlacement {
    private ProtrudingShapePlacement() { }

    // Axial trim can meet a support or connector. Keep the full radial clearance.
    private static final java.util.Map<VoxelShape, VoxelShape> CLEARANCE = new java.util.concurrent.ConcurrentHashMap<>();

    private static VoxelShape clearance(BlockState state, VoxelShape shape) {
        Direction.Axis axis;
        if (state.getBlock() instanceof SmartControlPipeBlock pipe) axis = pipe.getAxis(state);
        else if (state.getBlock() instanceof LargeFlywheelBlock wheel) axis = wheel.getRotationAxis(state);
        else return shape;
        if (shape.isEmpty()) return shape;
        return CLEARANCE.computeIfAbsent(shape, original -> {
            var bounds = original.bounds();
            var slab = Shapes.box(axis == Direction.Axis.X ? 0 : bounds.minX,
                axis == Direction.Axis.Y ? 0 : bounds.minY, axis == Direction.Axis.Z ? 0 : bounds.minZ,
                axis == Direction.Axis.X ? 1 : bounds.maxX, axis == Direction.Axis.Y ? 1 : bounds.maxY,
                axis == Direction.Axis.Z ? 1 : bounds.maxZ);
            return Shapes.join(original, slab, BooleanOp.AND);
        });
    }

    public static boolean overlaps(BlockPlaceContext context, BlockState state) {
        return !obstructions(context, state).isEmpty();
    }

    public static java.util.List<BlockPos> obstructions(BlockPlaceContext context, BlockState state) {
        var blocked = new java.util.ArrayList<BlockPos>();
        var level = context.getLevel();
        var pos = context.getClickedPos();
        boolean machine = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals(CreateKombinat.MOD_ID);
        var placed = clearance(state, state.getShape(level, pos));
        if (!machine) placed = Shapes.join(placed, Shapes.block(), BooleanOp.AND);
        if (placed.isEmpty()) return blocked;
        for (BlockPos neighbor : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
            if (neighbor.equals(pos) || !level.hasChunkAt(neighbor)) continue;
            var existing = level.getBlockState(neighbor);
            if (existing.isAir() || !machine && !BuiltInRegistries.BLOCK.getKey(existing.getBlock()).getNamespace().equals(CreateKombinat.MOD_ID)) continue;
            var shape = BuiltInRegistries.BLOCK.getKey(existing.getBlock()).getNamespace().equals(CreateKombinat.MOD_ID)
                ? clearance(existing, existing.getShape(level, neighbor)) : existing.getCollisionShape(level, neighbor);
            if (shape.isEmpty()) continue;
            int x = neighbor.getX() - pos.getX(), y = neighbor.getY() - pos.getY(), z = neighbor.getZ() - pos.getZ();
            var compared = placed;
            if (state.getBlock() instanceof InstrumentLinkBlock link && neighbor.equals(link.getTargetPos(state, pos))
                && existing.getBlock() instanceof CoolerRadiatorBlock && InstrumentLinkBlock.offset(level, pos, state) < 0)
                continue;
            if (state.getBlock() instanceof InstrumentLinkBlock link && neighbor.equals(link.getTargetPos(state, pos))
                && (PipeConnections.pipe(existing) || existing.getBlock() instanceof IAxisPipe))
                compared = Shapes.join(placed, Shapes.block(), BooleanOp.AND);
            if (intersects(compared, shape, x, y, z)
                && !pipeJoint(state, existing, x, y, z)
                && !pipeJoint(existing, state, -x, -y, -z)) blocked.add(neighbor.immutable());
        }
        return blocked;
    }

    private static boolean intersects(net.minecraft.world.phys.shapes.VoxelShape placed,
                                      net.minecraft.world.phys.shapes.VoxelShape existing, int x, int y, int z) {
        if (placed.isEmpty() || existing.isEmpty()) return false;
        // A shared face, including a floor at y=0, has no volume.
        var bounds = existing.bounds().move(x, y, z);
        if (!placed.bounds().intersects(bounds)) return false;
        for (var a : placed.toAabbs()) {
            if (!a.intersects(bounds)) continue;
            for (var b : existing.toAabbs())
                if (a.deflate(1e-7).intersects(b.move(x, y, z))) return true;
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
        if (existing.getBlock() instanceof AmmoniaSeparatorBlock && existing.getValue(AmmoniaSeparatorBlock.TOP))
            return Direction.fromDelta(-x, 0, -z);
        if (!(existing.getBlock() instanceof FractionatingColumnBlock)) return null;
        int cut = existing.getValue(FractionatingColumnBlock.CUT);
        // The west liquid connections share the air column's oxygen and nitrogen outlet layers.
        return x == -1 && z == 0 && existing.getValue(FractionatingColumnBlock.INLET) > 0 ? Direction.EAST
            : x == 0 && z == 1 && cut > 0 ? Direction.NORTH
            : x == 1 && z == 0 && (cut == 1 || cut == 3) ? Direction.WEST : null;
    }
}
