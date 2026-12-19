package net.createkombinat.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.CreativeFluidTankBlockEntity;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;
import net.createkombinat.block.CentrifugalTurbomachineBlock;
import net.createkombinat.registry.CETransport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import org.slf4j.Logger;

/**
 * Builds a development playtest plant with real Create pipes, pumps, motors, tanks and signs: stainless lines between machine ports that never
 * join a neighbour by accident, pumps driven through cogs, stores for side products, and the checks that the lines do not wear.
 */
public final class PlaytestPlant {
    public static final int RPM = 128, PUMP_SPACING = 14;
    public final List<BlockPos> LINES = new ArrayList<>(), PUMPS = new ArrayList<>();
    public final List<BlockPos[]> DRIVES = new ArrayList<>();
    /** Lays straight runs with the stainless straight pipe, which joins nothing sideways; regular pipes only where a line turns. */
    public boolean straightRuns;
    /** Lays no pumps in {@link #route}; {@link #pumpRoutes} fits them once every neighbour stands, where a drive has room. */
    public boolean deferPumps;
    /** Cells where a line has been given a branch on purpose, so they open on more than their own two sides. */
    public final List<BlockPos> branches = new ArrayList<>();
    private final java.util.Set<List<BlockPos>> pumped = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    /** Lines whose last pump stands within {@link #CLOSE} cells of their end: a gas line that joins another at a tee, so the pumps' pressure, which runs up to 16 cells into every branch, does not push into the other line. */
    public final java.util.Set<List<BlockPos>> nearEnd = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private static final int CLOSE = 6;
    public final List<Object[]> ROUTES = new ArrayList<>();
    private final ServerLevel level;
    private final int ground;

    public PlaytestPlant(ServerLevel level, int ground) {
        this.level = level;
        this.ground = ground;
    }

    /** A fractionating column of the height its recipe needs, on {@code origin}. */
    public net.createkombinat.block.entity.FractionatingColumnBlockEntity column(BlockPos origin, String recipe) {
        var column = net.createkombinat.gametest.DistillationGameTests.build(level, origin, net.createkombinat.chemistry.DistillationProfile.REQUIRED_WIDTH, net.createkombinat.chemistry.DistillationProfile.requiredHeight(recipe));
        require(column.ready(), "The column for " + recipe + " forms: " + column.status());
        return column;
    }

    /** The pipe position east of the column's feed layer. */
    public BlockPos inlet(net.createkombinat.block.entity.FractionatingColumnBlockEntity column, String recipe) {
        int layer = net.createkombinat.chemistry.DistillationProfile.feedLayer(net.createkombinat.chemistry.DistillationProfile.requiredHeight(recipe));
        return column.getBlockPos().offset(column.getWidth(), layer, 0);
    }

    public record Cut(Fluid fluid, BlockPos pipe) { }

    /** Each cut's pipe position north of its outlet layer. */
    public List<Cut> cuts(net.createkombinat.block.entity.FractionatingColumnBlockEntity column, String recipe) {
        var fraction = net.createkombinat.chemistry.DistillationProfile.fraction(recipe);
        int height = net.createkombinat.chemistry.DistillationProfile.requiredHeight(recipe), count = fraction.outputs().size();
        var cuts = new ArrayList<Cut>();
        for (int i = 0; i < count; i++)
            cuts.add(new Cut(fraction.outputs().get(i).getFluid(), column.getBlockPos().offset(0, net.createkombinat.chemistry.DistillationProfile.fractionLayer(i + 1, height, count), -1)));
        return cuts;
    }

    /** A centrifugal turbomachine facing north on {@code centre}: gas goes into the eye on the north face from {@link #suction}, a motor turns the south face through a shaft, and compressed gas leaves upward through {@link #discharge}. */
    /** A reciprocating compressor: the cylinder, its engine on the east side, the crank shaft beyond and a motor turning it. Suction is above the cylinder, discharge below. */
    public void reciprocating(BlockPos cylinder) {
        put(cylinder, net.createkombinat.registry.CEReciprocating.CYLINDER.get().defaultBlockState());
        var state = net.createkombinat.registry.CEReciprocating.COMPRESSOR.get().defaultBlockState()
            .setValue(net.createkombinat.block.ReciprocatingCompressorBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.WALL)
            .setValue(net.createkombinat.block.ReciprocatingCompressorBlock.FACING, Direction.EAST);
        BlockPos enginePos = cylinder.east();
        put(enginePos, state);
        BlockPos shaft = net.createkombinat.block.ReciprocatingCompressorBlock.shaftPos(state, enginePos);
        put(shaft, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, net.createkombinat.block.ReciprocatingCompressorBlock.shaftAxis(state)));
        ((net.createkombinat.block.entity.ReciprocatingCompressorBlockEntity) level.getBlockEntity(enginePos)).attachShaft();
        Direction along = Direction.get(Direction.AxisDirection.NEGATIVE, net.createkombinat.block.ReciprocatingCompressorBlock.shaftAxis(state));
        motor(shaft.relative(along), along.getOpposite(), RPM);
        for (int y = ground; y < cylinder.getY(); y++) if (level.getBlockState(new BlockPos(enginePos.getX(), y, enginePos.getZ())).isAir())
            put(new BlockPos(enginePos.getX(), y, enginePos.getZ()), Blocks.SMOOTH_STONE.defaultBlockState());
    }

    public void compressor(BlockPos centre) { compressor(centre, RPM); }

    public void compressor(BlockPos centre, int rpm) {
        CentrifugalTurbomachineBlock.place(level, centre, Direction.NORTH);
        BlockPos shaft = centre.south();
        put(shaft, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        motor(shaft.south(), Direction.NORTH, rpm);
        for (int y = ground; y < centre.getY() - 1; y++) if (level.getBlockState(new BlockPos(centre.getX(), y, centre.getZ())).isAir())
            put(new BlockPos(centre.getX(), y, centre.getZ()), Blocks.SMOOTH_STONE.defaultBlockState());
    }

    /** The last cell of a line into the turbomachine on {@code centre}; the line enters it through {@code SOUTH}. */
    public static BlockPos suction(BlockPos centre) { return centre.north(); }

    /** The turbomachine's discharge cell, whose top face gives the compressed gas. */
    public static BlockPos outlet(BlockPos centre) { return centre.east().above(); }

    /** The first cell of a line from the turbomachine on {@code centre}; the line leaves it through {@code UP}. */
    public static BlockPos discharge(BlockPos centre) { return outlet(centre).above(); }

    /** Fits every pump laid so far with its cog and motor; called once the lines are laid so the drives keep clear of them. */
    public void driveAll() { for (BlockPos pump : PUMPS) drive(pump); }

    /**
     * Turns a pump through a cog beside it on {@code side}, with the motor beyond the cog along {@code along}. For a vertical pump {@code along} is
     * {@link Direction#DOWN}: a shaft column runs from the cog to a motor standing on the ground.
     */
    public void drive(BlockPos pump, Direction side, Direction along) {
        var axis = level.getBlockState(pump).getValue(BlockStateProperties.FACING).getAxis();
        BlockPos cog = pump.relative(side), end = cog.relative(along);
        require(side.getAxis() != axis && along.getAxis() == axis, "The drive of the pump at " + pump.toShortString() + " turns on the pump's axis");
        require(level.getBlockState(cog).isAir(), "The cog of the pump at " + pump.toShortString() + " has no room");
        put(cog, AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, axis));
        for (; along == Direction.DOWN && end.getY() > ground; end = end.below()) {
            require(level.getBlockState(end).isAir(), "The shaft beside the pump at " + pump.toShortString() + " has no room");
            put(end, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, axis));
        }
        require(level.getBlockState(end).isAir(), "The motor of the pump at " + pump.toShortString() + " has no room");
        motor(end, along.getOpposite());
        DRIVES.add(new BlockPos[] {pump, end});
    }

    /**
     * Fits the pumps of every route laid with {@link #deferPumps}: the first near the source and one at most every {@code PUMP_SPACING} cells after, each on a
     * straight cell where a drive fits from the ground. A pump on a level cell stands on the ground and is turned by a cog and a motor beside it; a pump on a
     * vertical cell by a cog beside it and a shaft column down to a motor on the ground. Routes in {@code levelOnly} take only the first kind, with room for a clutch between the cog and the motor.
     */
    public void pumpRoutes(java.util.Collection<List<BlockPos>> levelOnly) {
        for (var route : ROUTES) {
            @SuppressWarnings("unchecked") var cells = (List<BlockPos>) route[0];
            if (!pumped.add(cells)) continue;
            boolean level = levelOnly.stream().anyMatch(only -> only == cells), near = nearEnd.contains(cells);
            int last = -1, size = cells.size();
            while (last < 0 || size - 1 - last > (near ? CLOSE : PUMP_SPACING)) {
                int from = last < 0 ? 1 : last + 6, to = Math.min(last < 0 ? PUMP_SPACING : last + PUMP_SPACING, size - 2), best = -1;
                // The first pump stands as near the source as it can, unless the line is short enough for it to stand at the end; the others as near to the spacing's end.
                boolean first = last < 0 && !(near && size - 2 <= PUMP_SPACING);
                for (int i = from; i <= to; i++) {
                    if (driveFor(cells, i, level) == null) continue;
                    best = i;
                    if (first) break;
                }
                require(best > 0, "A pump with a ground drive fits no straight cell of the line " + cells.getFirst().toShortString() + " to " + cells.getLast().toShortString() + " between " + from + " and " + to);
                var drive = driveFor(cells, best, level);
                BlockPos cell = cells.get(best);
                Direction ahead = direction(cell, cells.get(best + 1));
                put(cell, BuiltInRegistries.BLOCK.get(net.createkombinat.CreateKombinat.location("stainless_steel_pump")).defaultBlockState().setValue(BlockStateProperties.FACING, ahead));
                PUMPS.add(cell);
                drive(cell, drive[0], drive[1]);
                last = best;
            }
            require(!near || size - 1 - last <= CLOSE, "The last pump of the line " + cells.getFirst().toShortString() + " to " + cells.getLast().toShortString() + " stands " + (size - 1 - last) + " cells from its end");
        }
    }

    /** The side and direction of a drive that fits the cell as a pump, or null. */
    private Direction[] driveFor(List<BlockPos> cells, int i, boolean levelOnly) {
        BlockPos cell = cells.get(i);
        if (level.getBlockState(cell).getBlock() != CETransport.STAINLESS_STRAIGHT_PIPE.get()) return null;
        Direction ahead = direction(cell, cells.get(i + 1));
        if (!freeOfKinetics(cell, null)) return null;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (side.getAxis() == ahead.getAxis()) continue;
            BlockPos cog = cell.relative(side);
            if (!level.getBlockState(cog).isAir() || !freeOfKinetics(cog, cell)) continue;
            if (ahead.getAxis().isVertical()) {
                if (levelOnly) continue;
                BlockPos end = cog.below();
                boolean room = true;
                for (; end.getY() >= ground; end = end.below()) room &= level.getBlockState(end).isAir();
                if (room && cog.getY() > ground) return new Direction[] {side, Direction.DOWN};
            } else if (cell.getY() == ground) {
                for (var along : new Direction[] {ahead, ahead.getOpposite()}) {
                    BlockPos motor = cog.relative(along);
                    if (level.getBlockState(motor).isAir() && (!levelOnly || level.getBlockState(motor.relative(along)).isAir()) && freeOfKinetics(motor, cog)) return new Direction[] {side, along};
                }
            }
        }
        return null;
    }

    /** Whether no kinetic block but {@code allowed} touches the cell, which would join its network. */
    private boolean freeOfKinetics(BlockPos pos, BlockPos allowed) {
        for (Direction side : Direction.values()) {
            BlockPos beside = pos.relative(side);
            if (!beside.equals(allowed) && level.getBlockEntity(beside) instanceof KineticBlockEntity) return false;
        }
        return true;
    }

    /** Opens a regular pipe of a line on {@code side} as well, for a branch laid or stored there. */
    public void branch(BlockPos cell, Direction side) {
        var state = level.getBlockState(cell);
        require(state.hasProperty(PipeBlock.PROPERTY_BY_DIRECTION.get(side)), "A pipe to branch at " + cell.toShortString() + ": " + state);
        put(cell, state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), true));
        branches.add(cell);
    }

    /** A column of stone from the floor up to the block below {@code pos}, under a block that would otherwise hang. */
    public void support(BlockPos pos) {
        for (int y = ground; y < pos.getY(); y++) if (level.getBlockState(pos.atY(y)).isAir()) put(pos.atY(y), Blocks.SMOOTH_STONE.defaultBlockState());
    }

    /** A cog or belt train sets each drive's turning direction; reverses the motor of any drive the test says runs backwards. */
    public void correctDrives(BiPredicate<BlockPos, Float> wrongWay) {
        for (BlockPos[] pair : DRIVES) {
            var driven = level.getBlockEntity(pair[0]) instanceof KineticBlockEntity kinetic ? kinetic : null;
            if (driven != null && wrongWay.test(pair[0], driven.getSpeed()) && level.getBlockEntity(pair[1]) instanceof CreativeMotorBlockEntity motor)
                motor.generatedSpeed.setValue(-motor.generatedSpeed.getValue());
        }
    }

    /** Fails on the first line block that has started to wear from what it carries. */
    public void requireNoWear() {
        for (var pos : LINES) {
            var wear = level.getBlockEntity(pos) instanceof com.simibubi.create.foundation.blockEntity.SmartBlockEntity smart ? smart.getBehaviour(net.createkombinat.transport.ContainmentWear.TYPE) : null;
            if (wear != null) require(wear.wear() == 0, "The line at " + pos.toShortString() + " wears: " + wear.reason());
        }
    }

    /** Fails on the first line pipe that is open on a side the line does not use, where it would join a neighbour. */
    public void requireIsolated() {
        for (var route : ROUTES) {
            @SuppressWarnings("unchecked") var cells = (List<BlockPos>) route[0];
            for (int i = 0; i < cells.size(); i++) {
                if (branches.contains(cells.get(i))) continue;
                BlockState state = level.getBlockState(cells.get(i));
                Direction back = i == 0 ? ((Direction) route[1]).getOpposite() : direction(cells.get(i), cells.get(i - 1));
                Direction ahead = i == cells.size() - 1 ? (Direction) route[2] : direction(cells.get(i), cells.get(i + 1));
                for (Direction side : Direction.values()) {
                    var open = PipeBlock.PROPERTY_BY_DIRECTION.get(side);
                    if (state.hasProperty(open)) require(state.getValue(open) == (side == back || side == ahead), "The line at " + cells.get(i).toShortString() + " is " + state + " where it should open only " + back + " and " + ahead);
                }
            }
        }
    }

    /** Logs what waits at each line's source and target, for following a stalled plant. */
    public void logLines(Logger log, String tag) {
        for (int r = 0; r < ROUTES.size(); r++) {
            @SuppressWarnings("unchecked") var cells = (List<BlockPos>) ROUTES.get(r)[0];
            Direction from = (Direction) ROUTES.get(r)[1], into = (Direction) ROUTES.get(r)[2];
            var source = level.getCapability(Capabilities.FluidHandler.BLOCK, cells.getFirst().relative(from.getOpposite()), from);
            var target = level.getCapability(Capabilities.FluidHandler.BLOCK, cells.getLast().relative(into), into.getOpposite());
            if (source != null && source.getTanks() > 0 && !source.getFluidInTank(0).isEmpty()) log.debug("{} line {} source state {}", tag, r, describe(source.getFluidInTank(0)));
            // What the target would take of the first thing the source holds, to see why a stalled line does not move.
            FluidStack held = FluidStack.EMPTY;
            for (int t = 0; source != null && held.isEmpty() && t < source.getTanks(); t++) held = source.getFluidInTank(t);
            String accepts = target == null || held.isEmpty() ? "-" : target.fill(net.createkombinat.mixture.MixtureHelper.portion(held, Math.min(1000, held.getAmount())), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE) + " mB";
            log.info("{} line {} {}: source={} target={} accepts={}", tag, r, cells.getFirst().toShortString(), source == null ? "-" : describeAll(source),
                target == null ? "- (" + level.getBlockState(cells.getLast().relative(into)).getBlock() + " at " + cells.getLast().relative(into).toShortString() + ")" : describeAll(target), accepts);
        }
    }

    public static String describeAll(net.neoforged.neoforge.fluids.capability.IFluidHandler handler) {
        var parts = new ArrayList<String>();
        for (int t = 0; t < handler.getTanks(); t++) {
            var stack = handler.getFluidInTank(t);
            parts.add(stack.isEmpty() ? "-" : stack.getAmount() + " " + BuiltInRegistries.FLUID.getKey(stack.getFluid()).getPath() + " " + Math.round(net.createkombinat.thermal.FluidThermal.kelvin(stack)) + "K " + Math.round(net.createkombinat.thermal.FluidState.pascal(stack) / 1000) + "kPa"
                + (net.createkombinat.mixture.MixtureHelper.composite(stack) ? " " + net.createkombinat.mixture.MixtureHelper.extractContents(stack).amounts() : ""));
        }
        return parts.toString();
    }

    public static String describe(FluidStack stack) {
        return stack.isEmpty() ? "empty" : stack.getAmount() + " " + BuiltInRegistries.FLUID.getKey(stack.getFluid()) + " " + stack.getComponentsPatch();
    }

    public int amount(BlockPos pos, Direction face, Fluid fluid) {
        var handler = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, face);
        int total = 0;
        if (handler != null) for (int tank = 0; tank < handler.getTanks(); tank++)
            if (fluid == null || handler.getFluidInTank(tank).is(fluid)) total += handler.getFluidInTank(tank).getAmount();
        return total;
    }

    public void supply(BlockPos pos, FluidStack stack) {
        var tank = ((FluidTankBlockEntity) level.getBlockEntity(pos)).getControllerBE();
        ((CreativeFluidTankBlockEntity.CreativeSmartFluidTank) tank.getTankInventory()).setContainedFluid(stack);
    }

    /**
     * A stainless line from a port: it leaves through {@code from} at {@code first}, rises one block where a pump turned by a cog and motor sits,
     * runs straight between the waypoints and enters the last one's neighbour through {@code into}. Returns the pipe positions.
     */
    public List<BlockPos> route(Direction from, BlockPos first, List<BlockPos> waypoints, Direction into) {
        return route(from, first, waypoints, into, -1);
    }

    /** As above, with the first pump at the given cell instead of the first rise. */
    public List<BlockPos> route(Direction from, BlockPos first, List<BlockPos> waypoints, Direction into, int firstPump) {
        var cells = new ArrayList<BlockPos>();
        cells.add(first);
        BlockPos at = first;
        for (BlockPos target : waypoints) {
            require(at.getX() == target.getX() && at.getY() == target.getY() || at.getX() == target.getX() && at.getZ() == target.getZ()
                || at.getY() == target.getY() && at.getZ() == target.getZ(), "A straight segment from " + at.toShortString() + " to " + target.toShortString());
            while (!at.equals(target)) {
                at = at.offset(Integer.signum(target.getX() - at.getX()), Integer.signum(target.getY() - at.getY()), Integer.signum(target.getZ() - at.getZ()));
                cells.add(at);
            }
        }
        // The pump stands on the first vertical step, or on the second cell when the line starts level.
        int pump = 1;
        if (firstPump > 0) pump = firstPump;
        else for (int i = 1; i < cells.size() - 1; i++) if (cells.get(i).getY() != cells.get(i - 1).getY()) { pump = i; break; }
        // A pump reaches 16 blocks, so the first one never stands further than that from the source.
        if (pump > PUMP_SPACING) pump = 1;
        for (int i = 0; i < cells.size(); i++) {
            BlockPos cell = cells.get(i);
            Direction back = i == 0 ? from.getOpposite() : direction(cell, cells.get(i - 1));
            Direction ahead = i == cells.size() - 1 ? into : direction(cell, cells.get(i + 1));
            require(level.getBlockState(cell).isAir(), "The line crosses " + level.getBlockState(cell) + " at " + cell.toShortString());
            // Create joins an open pipe to any neighbouring pipe or fluid port; where a line passes one, it runs in an encased pipe open only along the line.
            boolean crowded = false;
            for (Direction side : Direction.values()) {
                if (side == back || side == ahead) continue;
                BlockPos beside = cell.relative(side);
                crowded |= LINES.contains(beside) || level.getBlockState(beside).getBlock() instanceof com.simibubi.create.content.fluids.pipes.FluidPipeBlock
                    || level.getCapability(Capabilities.FluidHandler.BLOCK, beside, side.getOpposite()) != null;
            }
            // Create re-reads the open sides of a regular pipe from its neighbours, and a machine port that opens only once it runs, like the column's, would close it.
            crowded |= straightRuns && (i == 0 || i == cells.size() - 1);
            // Create's pumps reach 16 blocks, so a long line carries another pump every 14.
            if (!deferPumps && i >= pump && back == ahead.getOpposite() && i != cells.size() - 1) {
                put(cell, BuiltInRegistries.BLOCK.get(net.createkombinat.CreateKombinat.location("stainless_steel_pump")).defaultBlockState().setValue(BlockStateProperties.FACING, ahead));
                PUMPS.add(cell);
                pump = i + PUMP_SPACING;
            }
            else if (straightRuns && back == ahead.getOpposite()) {
                put(cell, CETransport.STAINLESS_STRAIGHT_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS, ahead.getAxis()));
            }
            else if (crowded) {
                BlockState state = CETransport.STAINLESS_ENCASED_PIPE.get().defaultBlockState();
                for (Direction side : Direction.values())
                    state = state.setValue(com.simibubi.create.content.fluids.pipes.EncasedPipeBlock.FACING_TO_PROPERTY_MAP.get(side), side == back || side == ahead);
                put(cell, state);
            } else {
                BlockState state = CETransport.STAINLESS_PIPE.get().defaultBlockState();
                for (Direction side : Direction.values()) state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), side == back || side == ahead);
                put(cell, state);
            }
            LINES.add(cell);
        }
        ROUTES.add(new Object[] {cells, from, into});
        return cells;
    }

    private static Direction direction(BlockPos from, BlockPos to) {
        return Direction.fromDelta(to.getX() - from.getX(), to.getY() - from.getY(), to.getZ() - from.getZ());
    }

    /** Turns a placed pump through a cog beside it and a motor beyond the cog, once every line is laid. */
    private void drive(BlockPos pos) {
        var axis = level.getBlockState(pos).getValue(BlockStateProperties.FACING).getAxis();
        for (Direction side : Direction.values()) {
            if (side.getAxis() == axis) continue;
            BlockPos cog = pos.relative(side);
            // The motor sits on the cog's own axis, which is the pump's.
            for (var along : new Direction[] {Direction.get(Direction.AxisDirection.POSITIVE, axis), Direction.get(Direction.AxisDirection.NEGATIVE, axis)}) {
                BlockPos motor = cog.relative(along);
                if (!level.getBlockState(cog).isAir() || !level.getBlockState(motor).isAir()) continue;
                put(cog, AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, axis));
                motor(motor, along.getOpposite());
                DRIVES.add(new BlockPos[] {pos, motor});
                return;
            }
        }
        throw new IllegalStateException("No room to drive the pump at " + pos.toShortString());
    }

    public enum Kind { LIQUID, GAS, ANY }

    /** A two-block store beside a line end that the pipe opens into: a gas tank container for gases, a Create tank for liquids, a stirred tank for either. */
    public void store(BlockPos pipe, Direction side, String name, boolean gas) { store(pipe, side, name, gas ? Kind.GAS : Kind.LIQUID); }

    public void store(BlockPos pipe, Direction side, String name, Kind kind) {
        BlockPos at = pipe.relative(side);
        var state = level.getBlockState(pipe);
        if (state.hasProperty(PipeBlock.PROPERTY_BY_DIRECTION.get(side))) put(pipe, state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), true));
        var tank = switch (kind) {
            case GAS -> net.createkombinat.registry.CEGasBell.TANK.get().defaultBlockState();
            case LIQUID -> AllBlocks.FLUID_TANK.getDefaultState();
            case ANY -> com.simibubi.create.AllBlocks.FLUID_TANK.get().defaultBlockState();
        };
        put(at, tank);
        put(at.relative(side == Direction.DOWN ? Direction.DOWN : Direction.UP), tank);
        sign(at.relative(side.getAxis() == Direction.Axis.Y ? Direction.NORTH : side.getClockWise()), name);
    }

    /** A pressure-reducing valve in a line: the pipe before it opens into its back and the pipe after it leaves through {@code facing}. */
    public void reducer(BlockPos pos, Direction facing) {
        put(pos, net.createkombinat.registry.CEPressure.REDUCER.get().defaultBlockState().setValue(net.createkombinat.block.PressureValveBlock.FACING, facing)
            .setValue(net.createkombinat.block.PressureValveBlock.AXIS, facing.getAxis()));
    }

    public void burner(BlockPos pos, BlazeBurnerBlock.HeatLevel heat) {
        put(pos, AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL, heat));
        if (level.getBlockEntity(pos) instanceof BlazeBurnerBlockEntity burner) burner.isCreative = true;
    }

    private int burnerHeld;
    private long burnerTaken;

    /** A blaze burner that runs on the fuel gas piped into it: lit with a bucket of water gas to start the plant, it burns what arrives after. */
    public void fedBurner(BlockPos pos) {
        put(pos, AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.SMOULDERING));
        var bucket = new net.minecraft.world.item.ItemStack(net.createkombinat.registry.CEProcessFluids.WATER_GAS.get().getBucket());
        require(BlazeBurnerBlock.tryInsert(level.getBlockState(pos), level, pos, bucket, true, true, false).getResult().consumesAction(), "The burner at " + pos.toShortString() + " takes its start charge");
    }

    /** Counts the fuel gas the fed burner at {@code pos} takes in, every tick: what it holds toward its next litre grows with each slice and starts over when the litre is burnt. */
    public void meterBurner(BlockPos pos) {
        int held = level.getBlockEntity(pos) instanceof BlazeBurnerBlockEntity burner ? net.createkombinat.compat.WaterGasBurner.held(burner) : 0;
        burnerTaken += held >= burnerHeld ? held - burnerHeld : net.neoforged.neoforge.fluids.FluidType.BUCKET_VOLUME - burnerHeld;
        burnerHeld = held;
    }

    public long burnerTakenMb() { return burnerTaken; }

    public void motor(BlockPos pos, Direction facing) { motor(pos, facing, RPM); }

    public void motor(BlockPos pos, Direction facing, int rpm) {
        put(pos, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, facing));
        ((CreativeMotorBlockEntity) level.getBlockEntity(pos)).generatedSpeed.setValue(rpm);
    }

    public static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    public void put(BlockPos pos, BlockState state) { level.setBlock(pos, state, Block.UPDATE_ALL); }

    /** A sign on the ground below the given place, where it stands without support. */
    public void sign(BlockPos at, String label) { sign(at, label, 0); }

    /** As above, turned to {@code rotation} sixteenths of a turn from facing south, so it reads from the south at 0, the west at 4, the north at 8 and the east at 12. */
    public void sign(BlockPos at, String label, int rotation) {
        BlockPos pos = at.atY(ground);
        while (!level.getBlockState(pos).isAir() && pos.getY() < at.getY() + 8) pos = pos.above();
        if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.below()).isSolid()) return;
        put(pos, Blocks.OAK_SIGN.defaultBlockState().setValue(BlockStateProperties.ROTATION_16, rotation));
        if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) sign.setText(sign.getFrontText().setMessage(0, Component.literal(label)), true);
    }
}
