package net.createkombinat.narrow;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class NarrowDrive {
    private NarrowDrive() {}

    static Axis column(Axis pipe) { return pipe == Axis.X ? Axis.Z : Axis.X; }
    static Axis row(Axis pipe) { return pipe == Axis.Y ? Axis.Z : Axis.Y; }

    static int quadrant(int corner, Axis pipe) {
        return ((corner & NarrowBE.axisBit(column(pipe))) == 0 ? 0 : 1)
            | ((corner & NarrowBE.axisBit(row(pipe))) == 0 ? 0 : 2);
    }

    static int mask(NarrowBE be, Axis pipe) {
        int mask = 0;
        for (int i = 0; i < NarrowBE.CELLS; i++)
            if (be.occupied(i) && be.pump(i) && be.mask(i) == NarrowBE.straight(pipe))
                mask |= 1 << quadrant(be.corner(i), pipe);
        return mask;
    }

    static KineticBlockEntity shaft(NarrowBE be, Axis pipe, int side) {
        var level = be.getLevel();
        if (level == null) return null;
        var pos = be.getBlockPos().relative(Direction.fromAxisAndDirection(column(pipe),
            side == 0 ? AxisDirection.NEGATIVE : AxisDirection.POSITIVE));
        if (!level.hasChunkAt(pos)) return null;
        var state = level.getBlockState(pos);
        if (!AllBlocks.SHAFT.has(state) || state.getValue(BlockStateProperties.AXIS) != pipe) return null;
        return level.getBlockEntity(pos) instanceof KineticBlockEntity shaft ? shaft : null;
    }

    static int assigned(int mask, int side, boolean own, boolean other) {
        if (!own) return 0;
        if (!other && (Integer.bitCount(mask) == 1 || mask == 6 || mask == 9)) return mask;
        int local = mask & (side == 0 ? 5 : 10);
        return local;
    }

    static int assigned(NarrowBE be, Axis pipe, int side) {
        return assigned(mask(be, pipe), side, shaft(be, pipe, side) != null, shaft(be, pipe, 1-side) != null);
    }

    public static int load(KineticBlockEntity shaft) {
        var level = shaft.getLevel();
        if (level == null || !AllBlocks.SHAFT.has(shaft.getBlockState())) return 0;
        Axis pipe = shaft.getBlockState().getValue(BlockStateProperties.AXIS);
        int pumps = 0;
        for (int side = 0; side < 2; side++) {
            var pos = shaft.getBlockPos().relative(Direction.fromAxisAndDirection(column(pipe),
                side == 0 ? AxisDirection.POSITIVE : AxisDirection.NEGATIVE));
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof NarrowBE be && !be.isRemoved())
                pumps += Integer.bitCount(assigned(be, pipe, side));
        }
        return pumps;
    }

    static void refresh(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        if (level.isClientSide) return;
        for (var face : Direction.Plane.HORIZONTAL) {
            var next = pos.relative(face);
            if (level.hasChunkAt(next) && AllBlocks.SHAFT.has(level.getBlockState(next))
                && level.getBlockEntity(next) instanceof KineticBlockEntity shaft && shaft.hasNetwork())
                shaft.getOrCreateNetwork().updateStressFor(shaft, shaft.calculateStressApplied());
        }
    }

    static float speed(NarrowBE be, int slot) {
        if (!be.occupied(slot) || !be.pump(slot)) return 0;
        for (Axis pipe : Axis.values()) {
            if (be.mask(slot) != NarrowBE.straight(pipe)) continue;
            int bit = 1 << quadrant(be.corner(slot), pipe);
            for (int side = 0; side < 2; side++) {
                var shaft = shaft(be, pipe, side);
                if (shaft != null && (assigned(mask(be, pipe), side, true, shaft(be, pipe, 1-side) != null) & bit) != 0)
                    return shaft.getSpeed();
            }
        }
        return 0;
    }
}
