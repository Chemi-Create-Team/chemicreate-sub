package net.createplant.block;

import java.util.ArrayList;
import java.util.List;
import net.createplant.block.entity.ReactorMachineBlockEntity;
import net.createplant.block.entity.ThermalPartBlockEntity;
import net.createplant.registry.CEHeating;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * The fluid heat exchangers, each a horizontal run of one casing block: the shell-and-tube exchanger, 1 x 1 across and 2 to 12 long,
 * the jacketed pipe, 1 x 1 across and 1 to 8 long, and the tubular reactor (PFR), a shell-and-tube exchanger whose tube-side stream reacts
 * on its way through (see {@link net.createplant.thermal.ThermalEquipment}), 2 to 12 high: it only stands upright, as real multitubular
 * reactors do, its tube side in at the bottom face and out at the top (or the other way), its shell side through the faces its casings
 * look towards on the bottom and top blocks.
 * A complete run turns one end's bottom casing into its controller.
 * The tube side (the jacketed pipe's core) flows in and out of the two end faces; the shell side (its jacket) through the top of
 * the first end slice and the top of the last (the jacketed pipe: the bottom of the last).
 */
public final class ExchangerStructure {
    public enum Kind {
        SHELL(1, 2, 12, 1, false), JACKET(1, 1, 8, 1, false), REACTOR(1, 2, 12, 1, true);

        /** Tube sections per block of length. */
        public final int width, min, max, sections;
        /** The run stands upright (only 1 across); the casings' facing then only turns the shell-side nozzles. */
        public final boolean vertical;

        Kind(int width, int min, int max, int sections, boolean vertical) {
            this.width = width; this.min = min; this.max = max; this.sections = sections; this.vertical = vertical;
        }

        public Block casing() {
            return switch (this) {
                case SHELL -> CEHeating.FLUID_EXCHANGER.get(); case JACKET -> CEHeating.JACKET.get(); case REACTOR -> CEHeating.TUBULAR_REACTOR.get();
            };
        }
        public Block controller() {
            return switch (this) {
                case SHELL -> CEHeating.EXCHANGER_CONTROLLER.get(); case JACKET -> CEHeating.JACKET_CONTROLLER.get();
                case REACTOR -> CEHeating.TUBULAR_REACTOR_CONTROLLER.get();
            };
        }
    }

    /**
     * Casing cells: the segment along the run (0 first end, 1 middle, 2 last end, 3 a one-block jacketed pipe) times 13, plus the place
     * across it: across + width * up.
     */
    public static final int SEGMENTS = 4, PLACES = 13;

    private ExchangerStructure() { }

    /** The way the run goes from its first end: up for an upright run, else the controller's facing. */
    public static Direction along(ReactorMachineBlockEntity be) { return be.exchanger().vertical ? Direction.UP : be.getBlockState().getValue(ThermalMachineBlock.FACING); }

    /** The face the shell side goes through on the first and last blocks: the top, or for an upright run the side its casings face. */
    public static Direction shellSide(ReactorMachineBlockEntity be) { return be.exchanger().vertical ? be.getBlockState().getValue(ThermalMachineBlock.FACING) : Direction.UP; }

    /** The block at {@code across} (0 or 1 sideways) and {@code up} of the slice whose controller-side bottom block is {@code origin}. */
    private static BlockPos cell(BlockPos origin, Direction along, int across, int up) {
        // An upright run is one block across, so its slice is its one block.
        if (along.getAxis().isVertical()) return origin;
        return origin.relative(along.getClockWise(), across).above(up);
    }

    /** Whether the slice is all casings lying along the run. */
    private static boolean slice(Level level, BlockPos origin, Direction along, Kind kind, BlockPos controller) {
        for (int across = 0; across < kind.width; across++) for (int up = 0; up < kind.width; up++) {
            BlockPos pos = cell(origin, along, across, up);
            if (!level.hasChunkAt(pos)) return false;
            BlockState state = level.getBlockState(pos);
            boolean casing = state.is(kind.casing())
                && (along.getAxis().isVertical() || state.getValue(ThermalCasingBlock.FACING).getAxis() == along.getAxis());
            if (!casing && !pos.equals(controller)) return false;
        }
        return true;
    }

    /** How many complete slices follow {@code origin} in {@code direction}, up to {@code limit}. */
    private static int run(Level level, BlockPos origin, Direction direction, Direction along, Kind kind, BlockPos controller, int limit) {
        int count = 0;
        while (count < limit && slice(level, origin.relative(direction, count + 1), along, kind, controller)) count++;
        return count;
    }

    public static ReactorStructure.Result scan(ReactorMachineBlockEntity be, Kind kind) {
        Level level = be.getLevel();
        BlockPos controller = be.getBlockPos();
        Direction along = along(be);
        if (!slice(level, controller, along, kind, controller)) return new ReactorStructure.Result(0, List.of(), controller, "jacket");
        int back = run(level, controller, along.getOpposite(), along, kind, controller, kind.max), ahead = run(level, controller, along, along, kind, controller, kind.max);
        int length = back + 1 + ahead;
        BlockPos first = controller.relative(along.getOpposite(), back);
        if (length < kind.min || length > kind.max) return new ReactorStructure.Result(0, List.of(), first, "thermal_length");
        List<BlockPos> parts = new ArrayList<>(length * kind.width * kind.width);
        for (int index = 0; index < length; index++)
            for (int across = 0; across < kind.width; across++) for (int up = 0; up < kind.width; up++) {
                BlockPos pos = cell(first.relative(along, index), along, across, up);
                if (level.getBlockEntity(pos) instanceof ThermalPartBlockEntity proxy && proxy.owner() != null && proxy.owner() != be && proxy.owner().owns(pos))
                    return new ReactorStructure.Result(0, List.of(), pos, "shared");
                parts.add(pos);
            }
        return new ReactorStructure.Result(length * kind.sections, List.copyOf(parts), controller, "ready");
    }

    /** Where {@code pos} is in the run: its slice from the first end and its quadrant across, or null outside it. */
    private static int[] place(ReactorMachineBlockEntity be, BlockPos pos, List<BlockPos> members, Kind kind) {
        int index = members.indexOf(pos);
        if (index < 0) return null;
        int cells = kind.width * kind.width, quadrant = index % cells;
        return new int[] {index / cells, quadrant / kind.width + quadrant % kind.width * kind.width};
    }

    public static void shape(ReactorMachineBlockEntity be, List<BlockPos> members, int sections, Kind kind) {
        int length = sections / kind.sections;
        Level level = be.getLevel();
        Direction along = along(be);
        for (BlockPos pos : members) {
            BlockState state = level.getBlockState(pos);
            if (!state.is(kind.casing())) continue;
            int[] place = place(be, pos, members, kind);
            int segment = length == 1 ? 3 : place[0] == 0 ? 0 : place[0] == length - 1 ? 2 : 1;
            BlockState formed = state.setValue(ThermalCasingBlock.FORMED, true).setValue(ExchangerCasingBlock.CELL, segment * PLACES + place[1])
                .setValue(ThermalCasingBlock.FACING, along.getAxis().isVertical() ? be.getBlockState().getValue(ThermalMachineBlock.FACING) : along);
            if (formed != state) level.setBlock(pos, formed, Block.UPDATE_CLIENTS);
            if (level.getBlockEntity(pos) instanceof ThermalPartBlockEntity proxy) proxy.assign(be.getBlockPos());
        }
    }

    public static IFluidHandler port(ReactorMachineBlockEntity be, List<BlockPos> members, int sections, Kind kind, BlockPos pos, Direction side) {
        int length = sections / kind.sections;
        int[] place = place(be, pos, members, kind);
        if (place == null) return null;
        Direction along = along(be);
        boolean first = place[0] == 0, last = place[0] == length - 1, top = place[1] >= kind.width * (kind.width - 1);
        if (first && side == along.getOpposite()) return be.thermal().rowPort(0, 0);
        if (last && side == along) return be.thermal().rowPort(0, 1);
        Direction shell = shellSide(be);
        if (first && top && side == shell) return be.thermal().rowPort(1, 0);
        Direction lastJacket = kind == Kind.JACKET ? Direction.DOWN : shell;
        if (last && (kind == Kind.JACKET || top) && side == lastJacket) return be.thermal().rowPort(1, 1);
        return null;
    }

    /** Where a shell controller sits in its exchanger: segment, across, up and width; null for any other block. */
    public static int[] cell(BlockState state) {
        if (state.getBlock() instanceof ExchangerControllerBlock controller) return controller.kind != Kind.SHELL ? null : new int[] {0, 0, 0, controller.kind.width};
        return null;
    }

    /** Whether two blocks are neighbouring cells of the same formed shell-and-tube exchanger, so their tank textures run on into each other. */
    public static boolean joined(BlockState state, BlockPos pos, BlockState other, BlockPos otherPos) {
        int[] at = cell(state), to = cell(other);
        if (at == null || to == null || at[3] != to[3]) return false;
        Direction along = state.getValue(ThermalCasingBlock.FACING);
        if (other.getValue(ThermalCasingBlock.FACING) != along) return false;
        BlockPos offset = otherPos.subtract(pos);
        Direction side = along.getClockWise();
        int ahead = offset.getX() * along.getStepX() + offset.getZ() * along.getStepZ(), across = offset.getX() * side.getStepX() + offset.getZ() * side.getStepZ();
        if (to[1] != at[1] + across || to[2] != at[2] + offset.getY()) return false;
        return ahead == 0 ? at[0] == to[0] : ahead == 1 ? at[0] != 2 && to[0] != 0 : ahead == -1 && at[0] != 0 && to[0] != 2;
    }

    /**
     * After a casing is placed or removed: exchangers along its line check themselves again, and a complete run of casings with no
     * controller yet gets one at its first end's bottom corner.
     */
    public static void changed(Level level, BlockPos pos, Block casing) {
        if (level.isClientSide) return;
        Kind[] kinds = java.util.Arrays.stream(Kind.values()).filter(kind -> kind.casing() == casing).toArray(Kind[]::new);
        int width = kinds[0].width, max = kinds[0].max;
        for (Direction.Axis axis : kinds[0].vertical ? new Direction.Axis[] {Direction.Axis.Y} : new Direction.Axis[] {Direction.Axis.X, Direction.Axis.Z}) {
            Direction along = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
            for (int step = -max; step <= max; step++)
                for (int across = 1 - width; across < width; across++) for (int up = 1 - width; up <= 0; up++)
                    if (level.getBlockEntity(cell(pos.relative(along, step), along, across, up)) instanceof ReactorMachineBlockEntity be
                        && be.exchanger() != null && be.exchanger().casing() == casing && affects(be, pos)) be.invalidateStructure();
        }
        BlockState placed = level.getBlockState(pos);
        if (!placed.is(casing)) return;
        for (Kind kind : kinds) if (form(level, pos, placed.getValue(ThermalCasingBlock.FACING), kind)) return;
    }

    /** Whether a casing changed at {@code pos} can change the exchanger: one of its own, or one in line with its ends; not one beside it. */
    private static boolean affects(ReactorMachineBlockEntity be, BlockPos pos) {
        Direction.Axis axis = along(be).getAxis();
        return !be.formed() || be.owns(pos) || be.owns(pos.relative(axis, 1)) || be.owns(pos.relative(axis, -1));
    }

    private static boolean form(Level level, BlockPos pos, Direction facing, Kind kind) {
        // The run is tried first the way its casings were laid, so it starts where the player started it.
        for (Direction along : kind.vertical ? new Direction[] {Direction.UP, Direction.DOWN} : new Direction[] {facing, facing.getOpposite()}) {
            for (int across = 0; across < kind.width; across++) for (int up = 0; up < kind.width; up++) {
                BlockPos origin = cell(pos, along, -across, -up);
                if (!slice(level, origin, along, kind, null)) continue;
                BlockPos first = origin.relative(along.getOpposite(), run(level, origin, along.getOpposite(), along, kind, null, kind.max));
                int length = 1 + run(level, first, along, along, kind, null, kind.max);
                if (length < kind.min || length > kind.max
                    || controlled(level, first.relative(along.getOpposite()), along, kind) || controlled(level, first.relative(along, length), along, kind)) continue;
                if (owned(level, first, along, kind, length)) continue;
                level.setBlock(first, kind.controller().defaultBlockState().setValue(ThermalMachineBlock.FACING, kind.vertical ? facing : along)
                    .setValue(ReactorMachineBlock.AXIS, along.getAxis()), Block.UPDATE_ALL);
                return true;
            }
        }
        return false;
    }

    /** Whether the slice at {@code origin} holds an exchanger's controller, which then takes the new casings into its run. */
    private static boolean controlled(Level level, BlockPos origin, Direction along, Kind kind) {
        for (int across = 0; across < kind.width; across++) for (int up = 0; up < kind.width; up++)
            if (level.getBlockState(cell(origin, along, across, up)).is(kind.controller())) return true;
        return false;
    }

    /** Whether any casing of the run already belongs to an exchanger, which then takes the new casing itself. */
    private static boolean owned(Level level, BlockPos first, Direction along, Kind kind, int length) {
        for (int index = 0; index < length; index++)
            for (int across = 0; across < kind.width; across++) for (int up = 0; up < kind.width; up++)
                if (level.getBlockEntity(cell(first.relative(along, index), along, across, up)) instanceof ThermalPartBlockEntity proxy && proxy.owner() != null)
                    return true;
        return false;
    }
}
