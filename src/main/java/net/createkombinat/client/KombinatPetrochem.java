package net.createkombinat.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.pipes.EncasedPipeBlock;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.createkombinat.block.ThermalMachineBlock;
import net.createkombinat.block.entity.ElectrolysisControllerBlockEntity;
import net.createkombinat.block.entity.FractionatingColumnBlockEntity;
import net.createkombinat.block.entity.ReactionTowerBlockEntity;
import net.createkombinat.block.entity.ReactorMachineBlockEntity;
import net.createkombinat.chemistry.ReactorModule;
import net.createkombinat.gametest.ReactionTowerGameTests;
import net.createkombinat.gametest.ReactorGameTests;
import net.createkombinat.gametest.ThermalControlGameTests;
import net.createkombinat.registry.CEChlorAlkali;
import net.createkombinat.registry.CEItems;
import net.createkombinat.registry.CEPetroFluids;
import net.createkombinat.registry.CEProcessFluids;
import net.createkombinat.registry.CETransport;
import net.createkombinat.thermal.FluidForm;
import net.createkombinat.thermal.FluidState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * North area of the complex: crude oil is distilled, its naphtha cracked to ethylene and its heavy oil hydrocracked to synthetic naphtha, which gives
 * butadiene and, through reforming, benzene; benzene and ethylene make styrene; butadiene, styrene and water make latex, which brine coagulates to rubber,
 * pressed with sulfur into rubber sheet. Every transfer is a real machine, a stainless line with Create pumps, a hopper or a basin.
 */
final class KombinatPetrochem implements KombinatPlaytestWorld.Section {
    private static final Logger LOG = LoggerFactory.getLogger(KombinatPetrochem.class);
    private static final int Y = KombinatPlaytestWorld.Y;
    // Columns and heater.
    private static final BlockPos CRUDE = at(36, 0, -34), HEATER = at(30, 1, -36), HEATER_2 = at(24, 1, -36), C1 = at(10, 0, -34);
    // Reaction towers by their north-west bottom corner.
    private static final BlockPos T_CRACK = at(34, 1, -57), T_HYDRO = at(34, 1, -41), T_REFORM = at(96, 1, -45), T_ETHYLBENZENE = at(118, 1, -75), T_STYRENE = at(118, 1, -89);
    private static final BlockPos COOLER = at(44, 0, -56), C_OLEFINS = at(54, 0, -66), C_BUTADIENE = at(70, 0, -52), C_BTX = at(108, 0, -52), BUFFER = at(66, 0, -44);
    private static final BlockPos LATEX = at(100, 1, -100), COAGULATOR = at(110, 2, -100), BASIN = at(115, 1, -100), DEPOT = BASIN.east().below();
    private static final List<BlockPos> HOPPERS = List.of(COAGULATOR.offset(2, -1, 0), COAGULATOR.offset(3, -1, 0), COAGULATOR.offset(4, -1, 0));
    // The diesel engines west of the ammonia area (the gearbox column that joins them is ENGINES long, an engine on every second gearbox) and the controller of the electrolysis cell they power, which the ammonia line builds.
    private static final int ENGINES = 10;
    private static final BlockPos ENGINE = at(-3, 1, -21), CELL_CONTROLLER = at(24, 1, -10);
    private final List<BlockPos> sources = new ArrayList<>();
    private ReactorMachineBlockEntity cooler;
    private final java.util.Map<String, FractionatingColumnBlockEntity> columns = new java.util.LinkedHashMap<>();
    private final java.util.Map<String, ReactionTowerBlockEntity> towers = new java.util.LinkedHashMap<>();
    private ServerLevel level;
    private PlaytestPlant plant;
    private long last;
    private List<BlockPos> dieselLine;

    private static BlockPos at(int x, int y, int z) { return new BlockPos(x, Y + y, z); }

    public String name() { return "petro"; }

    public double[] view() { return new double[] {66, 38, -69, 66, 0, -69.01}; }

    public void build(ServerLevel lvl) {
        level = lvl;
        plant = new PlaytestPlant(level, Y);
        plant.straightRuns = true;
        plant.deferPumps = true;

        // Every unit, feed and store stands before any line is laid, so a bend beside one is encased instead of opening into it.
        crudeFeed();
        var crack = tower(T_CRACK, CEItems.CRACKING_CATALYST.get(), BlazeBurnerBlock.HeatLevel.SEETHING);
        var hydro = tower(T_HYDRO, CEItems.PLATINUM_ZEOLITE_CORE.get(), BlazeBurnerBlock.HeatLevel.SEETHING);
        var reform = tower(T_REFORM, CEItems.ZSM5_CATALYST_CORE.get(), BlazeBurnerBlock.HeatLevel.SEETHING);
        var alkyl = tower(T_ETHYLBENZENE, CEItems.ZSM5_CATALYST_CORE.get(), BlazeBurnerBlock.HeatLevel.KINDLED);
        var styrene = tower(T_STYRENE, CEItems.IRON_CATALYST.get(), BlazeBurnerBlock.HeatLevel.SEETHING);
        var c1 = plant.column(C1, "distill_crude");
        var olefins = plant.column(C_OLEFINS, "separate_olefins");
        var butadiene = plant.column(C_BUTADIENE, "separate_butadiene");
        var btx = plant.column(C_BTX, "separate_btx");
        columns.putAll(java.util.Map.of("distill", c1, "olefins", olefins, "butadiene", butadiene, "btx", btx));
        towers.putAll(java.util.Map.of("crack", crack, "hydro", hydro, "reform", reform, "ethylbenzene", alkyl, "styrene", styrene));
        cooler = ThermalControlGameTests.build(level, COOLER, Direction.NORTH, 3);
        PlaytestPlant.require(cooler.getBlockState().getValue(ThermalMachineBlock.FACING) == Direction.EAST, "The cooler's tubes run east");
        BlockPos water = at(26, 0, -59), hydrogen = at(28, 0, -45);
        feed(water, new FluidStack(Fluids.WATER, 1000));
        feed(hydrogen, FluidForm.COMPRESSED_HYDROGEN.stack(1000));
        BlockPos latexWater = at(101, 0, -91), brine = at(112, 0, -91);
        dose(latexWater, new FluidStack(Fluids.WATER, 8000));
        dose(brine, new FluidStack(CEChlorAlkali.BRINE.get(), 8000));
        for (BlockPos void_ : List.of(at(110, 0, -92))) plant.put(void_, AllBlocks.CREATIVE_FLUID_TANK.getDefaultState());
        for (int y = 0; y < 2; y++) plant.put(BUFFER.above(y), AllBlocks.FLUID_TANK.getDefaultState());
        vessel(LATEX, true);
        vessel(COAGULATOR, false);
        finish();

        // 1. Crude, warmed in the heater to the preheated state, into the column.
        route(Direction.WEST, CRUDE.west(), List.of(at(33, 0, -34), at(33, 1, -34)), Direction.WEST);
        route(Direction.WEST, at(29, 1, -34), List.of(at(29, 0, -34), at(27, 0, -34), at(27, 1, -34)), Direction.WEST);
        route(Direction.WEST, at(23, 1, -34), List.of(at(23, 0, -34), at(11, 0, -34), at(11, 2, -34)), Direction.WEST);
        var cuts = new ArrayList<>(plant.cuts(c1, "distill_crude"));
        cuts.sort(Comparator.comparingInt((PlaytestPlant.Cut cut) -> cut.pipe().getY()).reversed());
        PlaytestPlant.require(cuts.size() == 5 && cuts.getFirst().fluid().isSame(CEPetroFluids.NAPHTHA.get()) && cuts.getLast().fluid().isSame(CEPetroFluids.HEAVY_OIL.get()), "The crude cuts run naphtha to heavy oil");
        // Each cut leaves its pipe, runs along z=-36 at its own height to its own column, and drops: the higher the cut, the further, so no line crosses another.
        // Gasoline, kerosene and diesel go west to stores; naphtha goes to the cracker, and heavy oil, over the naphtha line, to the hydrocracker.
        run(cuts.get(0), 22, List.of(at(22, 0, -55), at(33, 0, -55), at(33, 1, -55)), Direction.EAST);
        westStore(cuts.get(1), 1, "ガソリン");
        westStore(cuts.get(2), 4, "灯油");
        diesel(cuts.get(3));
        plant.route(Direction.NORTH, cuts.get(4).pipe(), List.of(at(10, 0, -39), at(21, 0, -39), at(21, 3, -39), at(23, 3, -39), at(23, 0, -39), at(33, 0, -39), at(33, 1, -39)), Direction.EAST);

        // 2. Naphtha and water crack to hot olefins, which leave over the top, cool in the exchanger and are separated into ethylene and propylene.
        route(Direction.EAST, water.east(), List.of(at(33, 0, -59), at(33, 0, -57), at(33, 1, -57)), Direction.EAST);
        // Both the olefins and the water leave under the cracker, one after the other: the olefins go on to the cooler, the water branches off to a tank of water.
        BlockPos tubeIn = COOLER.west(), tubeOut = COOLER.east(3);
        route(Direction.DOWN, crack.getBlockPos().below(), List.of(at(35, 0, -58), at(40, 0, -58), at(40, 0, -56), tubeIn), Direction.EAST);
        waterTank(at(35, 0, -58), Direction.NORTH, "水回収");
        var members = cooler.members();
        int cells = cooler.exchanger().width * cooler.exchanger().width, top = cooler.exchanger().width - 1;
        BlockPos shellIn = members.get(members.size() - cells + top).above(), shellOut = members.get(top).above();
        // Water cannot cool the olefins below their 300 K boiling point, where the separation column takes them as the liquid it is set for; liquid ammonia can.
        feed(shellIn.above(3), FluidForm.LIQUID_AMMONIA.stack(1000));
        route(Direction.DOWN, shellIn.above(2), List.of(shellIn), Direction.DOWN);
        var warm = route(Direction.UP, shellOut, List.of(shellOut.above(2), shellOut.above(2).south(3), shellOut.south(3).atY(Y)), Direction.SOUTH);
        plant.put(warm.getLast().south(), AllBlocks.CREATIVE_FLUID_TANK.getDefaultState());
        route(Direction.EAST, tubeOut, List.of(at(57, 0, -56), at(57, 0, -66), at(57, 1, -66), at(55, 1, -66)), Direction.WEST);
        var olefinCuts = new ArrayList<>(plant.cuts(olefins, "separate_olefins"));
        olefinCuts.sort(Comparator.comparingInt((PlaytestPlant.Cut cut) -> cut.pipe().getY()).reversed());
        PlaytestPlant.require(olefinCuts.getFirst().fluid().isSame(CEPetroFluids.ETHYLENE.get()), "The olefin column gives ethylene first");
        // Ethylene runs the length of the plant to the ethylbenzene tower.
        lane(olefinCuts.get(0), 6, List.of(at(117, 0, -73), at(117, 1, -73)), Direction.EAST);
        store(olefinCuts.get(1), 3, 62, "プロピレン");

        // 3. Heavy oil and compressed hydrogen hydrocrack to synthetic naphtha (liquid, under the tower) and tail gas (over the top).
        route(Direction.EAST, hydrogen.east(), List.of(at(33, 0, -45), at(33, 0, -41), at(33, 1, -41)), Direction.EAST);
        BlockPos hydroOut = hydro.getBlockPos().below();
        route(Direction.DOWN, hydroOut, List.of(at(35, 0, -44), BUFFER.west()), Direction.EAST);
        gasBranch(at(35, 0, -44), Direction.NORTH, "軽質ガス");

        // 4. The synthetic naphtha tank gives both the butadiene column and the reformer.
        // They share one line and a tee, which splits the flow between them; two lines from the tank would give all of it to whichever pump is ahead.
        BlockPos tee = at(73, 0, -44);
        route(Direction.EAST, BUFFER.east(), List.of(tee, at(73, 0, -52), at(73, 2, -52), at(71, 2, -52)), Direction.WEST);
        plant.branch(tee, Direction.EAST);
        route(Direction.EAST, tee.east(), List.of(at(95, 0, -44), at(95, 1, -44)), Direction.EAST);
        var butadieneCuts = new ArrayList<>(plant.cuts(butadiene, "separate_butadiene"));
        butadieneCuts.sort(Comparator.comparingInt((PlaytestPlant.Cut cut) -> cut.pipe().getY()).reversed());
        PlaytestPlant.require(butadieneCuts.getFirst().fluid().isSame(CEProcessFluids.BUTADIENE.get()), "The butadiene column gives butadiene first");
        // Butadiene crosses over the ethylene line at height 3 to the latex vessel.
        lane(butadieneCuts.get(0), 9, List.of(at(95, 0, -62), at(95, 0, -70), at(95, 3, -70), at(95, 3, -76), at(95, 0, -76), at(95, 0, -99), at(99, 0, -99), at(99, 1, -99)), Direction.EAST);
        store(butadieneCuts.get(1), 6, 80, "ヘキサン");
        store(butadieneCuts.get(2), 3, 80, "低硫黄軽油");
        route(Direction.DOWN, reform.getBlockPos().below(), List.of(at(97, 0, -48), at(111, 0, -48), at(111, 0, -52), at(111, 2, -52), at(109, 2, -52)), Direction.WEST);
        gasBranch(at(97, 0, -48), Direction.NORTH, "改質ガス");
        var btxCuts = new ArrayList<>(plant.cuts(btx, "separate_btx"));
        btxCuts.sort(Comparator.comparingInt((PlaytestPlant.Cut cut) -> cut.pipe().getY()).reversed());
        PlaytestPlant.require(btxCuts.getFirst().fluid().isSame(CEProcessFluids.BENZENE.get()), "The BTX column gives benzene first");
        lane(btxCuts.get(0), 9, List.of(at(123, 0, -62), at(123, 0, -74), at(123, 1, -74), at(121, 1, -74)), Direction.WEST);
        store(btxCuts.get(1), 6, 116, "トルエン");
        store(btxCuts.get(2), 3, 116, "キシレン");

        // 5. Ethylbenzene, then styrene; the hydrogen it frees goes to a gas store.
        route(Direction.DOWN, alkyl.getBlockPos().below(), List.of(at(119, 0, -82), at(116, 0, -82), at(116, 0, -88), at(116, 1, -88), at(117, 1, -88)), Direction.EAST);

        // 6. Latex from butadiene, styrene and water; brine coagulates it to rubber, which a hopper chain carries to the basin under the press.
        route(Direction.DOWN, styrene.getBlockPos().below(), List.of(at(119, 0, -103), at(101, 0, -103), at(101, 0, -101), at(101, 1, -101)), Direction.SOUTH);
        gasBranch(at(119, 0, -103), Direction.EAST, "水素（副生）");
        route(Direction.NORTH, latexWater.north(), List.of(at(101, 0, -97), at(101, 1, -97)), Direction.NORTH);
        route(Direction.EAST, at(103, 1, -99), List.of(at(103, 0, -99), at(109, 0, -99), at(109, 2, -99)), Direction.EAST);
        route(Direction.NORTH, brine.north(), List.of(at(112, 0, -97), at(112, 2, -97)), Direction.NORTH);
        route(Direction.SOUTH, at(110, 2, -97), List.of(at(110, 0, -97), at(110, 0, -93)), Direction.SOUTH);

        plant.pumpRoutes(List.of());
        plant.requireIsolated();
        signs();
        plant.sign(ENGINE.south(2).below(), "ディーゼル発電（軽油→交流発電機→電解槽）");
        REPORT();
    }

    private void REPORT() { KombinatPlaytestWorld.REPORT.put("petroLines", plant.ROUTES.size()); }

    /**
     * A creative tank of crude and two heaters in series, each a 3x3 tank over nine burners: a heater passes only what its burners can warm, so each adds its
     * power to the flow that reaches the column's 573 K feed state.
     */
    private void crudeFeed() {
        feed(CRUDE, new FluidStack(CEPetroFluids.CRUDE_OIL.get(), 1000));
        for (BlockPos heater : List.of(HEATER, HEATER_2)) for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
            plant.burner(heater.offset(x, -1, z), BlazeBurnerBlock.HeatLevel.SEETHING);
            plant.put(heater.offset(x, 0, z), AllBlocks.FLUID_TANK.getDefaultState());
        }
    }

    /** The product chest, the press over the basin, the sulfur feeder and the hopper chain. */
    private void finish() {
        plant.burner(BASIN.below(), BlazeBurnerBlock.HeatLevel.KINDLED);
        // The basin's spout reaches only a belt or depot beside and below it, which must stand first or the basin turns its spout to the floor again: a depot takes the sheets.
        plant.put(DEPOT, AllBlocks.DEPOT.getDefaultState());
        plant.put(BASIN, AllBlocks.BASIN.getDefaultState().setValue(BasinBlock.FACING, Direction.EAST));
        BlockPos press = BASIN.above(2);
        for (var facing : new Direction[] {Direction.EAST, Direction.NORTH}) {
            var state = AllBlocks.MECHANICAL_PRESS.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
            if (((com.simibubi.create.content.kinetics.base.KineticBlock) state.getBlock()).getRotationAxis(state) != Direction.Axis.X) continue;
            plant.put(press, state);
            break;
        }
        PlaytestPlant.require(level.getBlockState(press).is(AllBlocks.MECHANICAL_PRESS.get()), "The press turns on the X axis");
        plant.motor(press.west(), Direction.EAST);
        for (int i = 0; i < HOPPERS.size(); i++) {
            plant.put(HOPPERS.get(i), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST));
            plant.support(HOPPERS.get(i));
        }
        BlockPos sulfur = BASIN.south();
        plant.put(sulfur, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.NORTH));
        plant.put(sulfur.above(), Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH));
        var chest = (ChestBlockEntity) level.getBlockEntity(sulfur.above());
        for (int slot = 0; slot < chest.getContainerSize(); slot++) chest.setItem(slot, new ItemStack(CEItems.SULFUR_DUST.get(), 64));
        plant.support(sulfur);
        plant.sign(BASIN.below().south(3), "硫黄");
    }

    private ReactionTowerBlockEntity tower(BlockPos corner, Item catalyst, BlazeBurnerBlock.HeatLevel heat) {
        var tower = ReactionTowerGameTests.tower(level, corner, 3, new ItemStack(catalyst));
        plant.burner(corner.below(), heat);
        return tower;
    }

    /** A creative tank that gives {@code stack} without end. */
    private void feed(BlockPos pos, FluidStack stack) {
        plant.put(pos, AllBlocks.CREATIVE_FLUID_TANK.getDefaultState());
        plant.supply(pos, stack);
        sources.add(pos);
    }

    /** A tank with a measured charge, for a stirred tank's feed: an endless one would fill its shared volume and leave no room for the other feeds. */
    private void dose(BlockPos pos, FluidStack stack) {
        plant.put(pos, AllBlocks.FLUID_TANK.getDefaultState());
        var tank = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, null);
        PlaytestPlant.require(tank != null && tank.fill(stack, IFluidHandler.FluidAction.EXECUTE) == stack.getAmount(), "The tank at " + pos.toShortString() + " takes its charge");
    }

    /** A 3x3 stirred tank two layers high with its stirrer on the roof, a cogwheel turning the stirrer under a motor, and a burner when heated. */
    private ReactorMachineBlockEntity vessel(BlockPos base, boolean heated) {
        var vessel = ReactorGameTests.assemble(level, base, ReactorModule.STIRRED, 2);
        BlockPos cog = base.offset(0, 2, 1);
        plant.put(cog, AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        plant.motor(cog.above(), Direction.DOWN);
        if (heated) plant.burner(base.below(), BlazeBurnerBlock.HeatLevel.KINDLED);
        return vessel;
    }

    private List<BlockPos> route(Direction from, BlockPos first, List<BlockPos> waypoints, Direction into) {
        return plant.route(from, first, waypoints, into);
    }

    /**
     * A column's cut onto a lane {@code depth} cells north of the cut pipe: the line runs north at the cut's height, down to the floor and on through
     * {@code onward}. The higher the cut, the further its lane, so no line crosses another.
     */
    private List<BlockPos> lane(PlaytestPlant.Cut cut, int depth, List<BlockPos> onward, Direction into) {
        BlockPos pipe = cut.pipe(), far = pipe.north(depth);
        var way = new ArrayList<BlockPos>();
        way.add(far);
        if (far.getY() > Y) way.add(far.atY(Y));
        way.addAll(onward);
        return route(Direction.NORTH, pipe, way, into);
    }

    /** A cut's line along z=-36 at its own height to column {@code x}, down to the floor and on through {@code onward}, which starts with the move north. */
    private List<BlockPos> run(PlaytestPlant.Cut cut, int x, List<BlockPos> onward, Direction into) {
        BlockPos pipe = cut.pipe();
        var way = new ArrayList<BlockPos>(List.of(pipe.north(), new BlockPos(x, pipe.getY(), pipe.getZ() - 1)));
        if (pipe.getY() > Y) way.add(new BlockPos(x, Y, pipe.getZ() - 1));
        way.addAll(onward);
        return route(Direction.NORTH, pipe, way, into);
    }

    /** A cut's line west along z=-36 and north to a store beside its end. */
    private void westStore(PlaytestPlant.Cut cut, int x, String label) {
        var line = run(cut, x, List.of(at(x, 0, -44)), Direction.NORTH);
        sink(line.getLast(), Direction.NORTH, label);
    }

    /**
     * The diesel cut runs round the west end of the plant to a row of Create Diesel Generators engines, which turn the ammonia line's alternator. The rotor
     * loads the shaft with 582 su per rpm and an engine gives 64, which five engines at 96 rpm carry only at half the speed: a small cogwheel on a large one
     * turns the alternator at 48 rpm, where the cell still runs. Each engine stands on a gearbox of one column that joins their shafts, over its own fuel pipe;
     * a line of pipes opened up into more than five engines fuels only every second one. The engines take only what they burn: the line goes on past them to
     * a creative tank that takes the rest and keeps the column from backing up. A network fills its nearest target first, so the tank must lie further along the
     * line than the engines.
     */
    private void diesel(PlaytestPlant.Cut cut) {
        for (int i = 0; i < ENGINES; i++) {
            if (i % 2 == 1) plant.put(ENGINE.north(i), BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("createdieselgenerators", "diesel_engine")).defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST));
            gearbox(ENGINE.north(i).east(), Direction.Axis.Y);
        }
        // The last gearbox gives the shaft, which runs east on the ground outside the ammonia area and steps down through a small cogwheel on a large one (they mesh
        // diagonally, one block up), then on at the alternator's height, south through a gearbox to a second one that turns it east into the alternator.
        for (int x = -1; x < 10; x++) shaft(at(x, 1, -21), Direction.Axis.X);
        cogwheel(at(10, 1, -21), false);
        cogwheel(at(10, 2, -20), true);
        for (int x = 11; x < 26; x++) shaft(at(x, 2, -20), Direction.Axis.X);
        gearbox(at(26, 2, -20), Direction.Axis.Y);
        for (int z = -19; z < -12; z++) shaft(at(26, 2, z), Direction.Axis.Z);
        gearbox(at(26, 2, -12), Direction.Axis.Y);
        // The line runs under the engines, opens up into each fuel port, then turns west to the tank.
        BlockPos fuel = ENGINE.below();
        var line = dieselLine = run(cut, 7, List.of(at(7, 0, -47), at(-3, 0, -47), fuel, fuel.west(3)), Direction.WEST);
        for (int i = 1; i < ENGINES; i += 2) {
            BlockState state = CETransport.STAINLESS_PIPE.get().defaultBlockState();
            for (Direction side : Direction.values()) state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), side == Direction.UP || side == Direction.NORTH || side == Direction.SOUTH);
            plant.put(fuel.north(i), state);
            plant.branches.add(fuel.north(i));
        }
        sink(line.getLast(), Direction.WEST, "軽油（余剰）");
    }

    private void cogwheel(BlockPos pos, boolean large) {
        PlaytestPlant.require(level.getBlockState(pos).isAir(), "The diesel cogwheel crosses " + level.getBlockState(pos) + " at " + pos.toShortString());
        plant.put(pos, (large ? AllBlocks.LARGE_COGWHEEL : AllBlocks.COGWHEEL).getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
    }

    private void shaft(BlockPos pos, Direction.Axis axis) {
        PlaytestPlant.require(level.getBlockState(pos).isAir(), "The diesel shaft crosses " + level.getBlockState(pos) + " at " + pos.toShortString());
        plant.put(pos, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, axis));
    }

    /** A gearbox has shafts on every side except along {@code axis}. */
    private void gearbox(BlockPos pos, Direction.Axis axis) {
        PlaytestPlant.require(level.getBlockState(pos).isAir(), "The diesel gearbox crosses " + level.getBlockState(pos) + " at " + pos.toShortString());
        plant.put(pos, AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS, axis));
    }

    /** A cut's lane to a store at the east end of {@code endX}. */
    private void store(PlaytestPlant.Cut cut, int depth, int endX, String label) {
        BlockPos pipe = cut.pipe();
        var line = lane(cut, depth, List.of(new BlockPos(endX, Y, pipe.getZ() - depth)), Direction.EAST);
        if (FluidState.gas(new FluidStack(cut.fluid(), 1))) plant.store(line.getLast(), Direction.EAST, label, PlaytestPlant.Kind.GAS);
        else sink(line.getLast(), Direction.EAST, label);
    }

    /** A product nothing else uses ends in a creative tank, which takes it without end, so its column never stops for want of room. */
    private void sink(BlockPos pipe, Direction side, String label) {
        plant.store(pipe, side, label, PlaytestPlant.Kind.LIQUID);
        plant.put(pipe.relative(side), AllBlocks.CREATIVE_FLUID_TANK.getDefaultState());
        plant.put(pipe.relative(side).above(), Blocks.AIR.defaultBlockState());
    }

    /** A gas that leaves a tower's bottom with its liquid: the line's bend opens to a gas store, which takes the gas and refuses the liquid. */
    private void gasBranch(BlockPos bend, Direction side, String label) {
        plant.branch(bend, side);
        plant.store(bend, side, label, PlaytestPlant.Kind.GAS);
    }

    /** A branch to a tank filled with water, which takes the water a tower gives and nothing else. */
    private void waterTank(BlockPos bend, Direction side, String label) {
        plant.branch(bend, side);
        plant.store(bend, side, label, PlaytestPlant.Kind.LIQUID);
        var tank = level.getCapability(Capabilities.FluidHandler.BLOCK, bend.relative(side), null);
        PlaytestPlant.require(tank != null && tank.fill(new FluidStack(Fluids.WATER, 1), IFluidHandler.FluidAction.EXECUTE) == 1, "The water tank takes water");
    }

    private void signs() {
        plant.sign(CRUDE.south(2), "原油受入（予熱後に蒸留）");
        plant.sign(at(28, 0, -32), "原油予熱器（2段）");
        plant.sign(C1.south(3), "原油蒸留塔");
        plant.sign(T_CRACK.south(5), "ナフサ分解塔（水蒸気）");
        plant.sign(at(26, 0, -60), "水受入");
        plant.sign(COOLER.south(5), "オレフィン冷却器");
        plant.sign(C_OLEFINS.south(3), "オレフィン分離塔");
        plant.sign(T_HYDRO.south(6), "重油水素化分解塔");
        plant.sign(at(28, 0, -46), "水素受入（圧縮）");
        plant.sign(BUFFER.south(2), "合成ナフサ緩衝タンク");
        plant.sign(C_BUTADIENE.south(3), "ブタジエン分離塔");
        plant.sign(T_REFORM.south(5), "合成ナフサ改質塔");
        plant.sign(C_BTX.south(3), "BTX分離塔");
        plant.sign(T_ETHYLBENZENE.south(4), "エチルベンゼン塔");
        plant.sign(T_STYRENE.south(4), "スチレン塔");
        plant.sign(LATEX.south(5), "合成ラテックス槽");
        plant.sign(COAGULATOR.south(7), "凝固槽（ブライン）");
        plant.sign(at(101, 0, -90), "水受入");
        plant.sign(at(112, 0, -90), "ブライン受入");
        plant.sign(DEPOT.south(2), "合成ゴムシート");
    }

    // Observation.

    private String stacks(BlockPos pos) {
        var handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        var text = new ArrayList<String>();
        if (handler != null) for (int i = 0; i < handler.getSlots(); i++) if (!handler.getStackInSlot(i).isEmpty()) text.add(handler.getStackInSlot(i).toString());
        return text.toString();
    }

    private int count(BlockPos pos, Item item) {
        var handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        int n = 0;
        if (handler != null) for (int i = 0; i < handler.getSlots(); i++) if (handler.getStackInSlot(i).is(item)) n += handler.getStackInSlot(i).getCount();
        return n;
    }

    private boolean tower(BlockPos corner, Fluid fluid) {
        if (!(level.getBlockEntity(corner.offset(1, 0, 1)) instanceof ReactionTowerBlockEntity tower)) return false;
        for (int i = 0; i < 4; i++) if (tower.tank(i).is(fluid)) return true;
        return false;
    }

    private boolean vessel(BlockPos base, Fluid fluid) {
        if (!(level.getBlockEntity(base) instanceof ReactorMachineBlockEntity vessel)) return false;
        var port = vessel.port(Direction.NORTH);
        for (int slot = 0; slot < port.getTanks(); slot++) if (port.getFluidInTank(slot).is(fluid)) return true;
        return false;
    }

    private int rubber() {
        int n = count(COAGULATOR, CEItems.SYNTHETIC_RUBBER.get()) + count(BASIN, CEItems.SYNTHETIC_RUBBER.get());
        for (BlockPos hopper : HOPPERS) n += count(hopper, CEItems.SYNTHETIC_RUBBER.get());
        return n;
    }

    private int sheets() { return count(DEPOT, CEItems.SYNTHETIC_RUBBER_SHEET.get()); }

    /** The engine turns its shaft within what the network bears and, where the ammonia line stands, its alternator powers the electrolysis cell. */
    private void dieselPower() {
        var shaft = level.getBlockEntity(ENGINE.east()) instanceof KineticBlockEntity kinetic ? kinetic : null;
        float rpm = shaft == null ? 0 : Math.abs(shaft.getSpeed());
        var controller = level.getBlockEntity(CELL_CONTROLLER) instanceof ElectrolysisControllerBlockEntity cell ? cell : null;
        double watts = controller == null ? 0 : controller.watts();
        if (rpm > 0 && !shaft.isOverStressed() && (controller == null || watts > 0)) KombinatPlaytestWorld.mark("dieselPower");
        if (rpm > 0) {
            KombinatPlaytestWorld.REPORT.put("dieselRpm", rpm);
            KombinatPlaytestWorld.REPORT.put("dieselCellWatts", watts);
        }
    }

    public boolean done() { return level != null && sheets() > 0 && KombinatPlaytestWorld.REPORT.containsKey("dieselPowerAt"); }

    public void tick(ServerLevel lvl, long serverTicks) {
        // A cog sets each pump's turning direction; a pump of the diesel line pumps the right way when the sign of its speed is that of its facing along the axis.
        if (serverTicks == 5 || serverTicks == 40) plant.correctDrives((pos, speed) -> dieselLine.contains(pos) && speed * level.getBlockState(pos).getValue(BlockStateProperties.FACING).getAxisDirection().getStep() < 0);
        int sheets = sheets();
        dieselPower();
        boolean latex = vessel(LATEX, CEProcessFluids.SYNTHETIC_LATEX.get()) || vessel(COAGULATOR, CEProcessFluids.SYNTHETIC_LATEX.get());
        boolean rubber = rubber() > 0 || sheets > 0;
        if (tower(T_ETHYLBENZENE, CEPetroFluids.ETHYLENE.get()) || tower(T_ETHYLBENZENE, CEProcessFluids.ETHYLBENZENE.get()) || tower(T_STYRENE, CEProcessFluids.ETHYLBENZENE.get())) KombinatPlaytestWorld.mark("ethylene");
        if (tower(T_ETHYLBENZENE, CEProcessFluids.BENZENE.get()) || tower(T_ETHYLBENZENE, CEProcessFluids.ETHYLBENZENE.get())) KombinatPlaytestWorld.mark("benzene");
        if (vessel(LATEX, CEProcessFluids.BUTADIENE.get())) KombinatPlaytestWorld.mark("butadiene");
        if (vessel(LATEX, CEProcessFluids.STYRENE.get())) KombinatPlaytestWorld.mark("styrene");
        if (latex || rubber) KombinatPlaytestWorld.mark("latex");
        if (rubber) KombinatPlaytestWorld.mark("rawRubber");
        if (sheets > 0) {
            KombinatPlaytestWorld.mark("sheet");
            plant.requireNoWear();
            KombinatPlaytestWorld.REPORT.put("petroSheets", sheets);
            KombinatPlaytestWorld.REPORT.put("petroRubberLeft", rubber());
        }
        if (serverTicks - last >= 1_200) {
            last = serverTicks;
            plant.logLines(LOG, "PETRO");
            int fueled = 0;
            for (int i = 1; i < ENGINES; i += 2) if (plant.amount(ENGINE.north(i), Direction.DOWN, null) > 0) fueled++;
            LOG.info("PETRO diesel engines fuelled {}/5, shaft {} rpm, cell {} W", fueled, level.getBlockEntity(ENGINE.east()) instanceof KineticBlockEntity kinetic ? kinetic.getSpeed() : "-",
                level.getBlockEntity(CELL_CONTROLLER) instanceof ElectrolysisControllerBlockEntity cell ? cell.watts() : "-");
            var heater = level.getCapability(Capabilities.FluidHandler.BLOCK, HEATER_2, null);
            var cooled = level.getCapability(Capabilities.FluidHandler.BLOCK, COOLER.east(2), Direction.EAST);
            LOG.info("PETRO heater {} {} K, cooler out {} {} K, latex vessel {}", heater == null ? "-" : PlaytestPlant.describeAll(heater), heater == null ? 0 : FluidState.kelvin(heater.getFluidInTank(0)),
                cooled == null ? "-" : PlaytestPlant.describeAll(cooled), cooled == null ? 0 : FluidState.kelvin(cooled.getFluidInTank(0)), PlaytestPlant.describeAll(((ReactorMachineBlockEntity) level.getBlockEntity(LATEX)).port(Direction.NORTH)));
            LOG.info("PETRO cooler {}: tube in {} | tube out {} | shell in {} | shell out {}", cooler.status(), PlaytestPlant.describeAll(ThermalControlGameTests.tube(cooler, 0)), PlaytestPlant.describeAll(ThermalControlGameTests.tube(cooler, 1)),
                PlaytestPlant.describeAll(ThermalControlGameTests.shell(cooler, 0)), PlaytestPlant.describeAll(ThermalControlGameTests.shell(cooler, 1)));
            LOG.info("PETRO rubber: coagulator {} hoppers {} basin {} sulfur {} sheets {}", count(COAGULATOR, CEItems.SYNTHETIC_RUBBER.get()), HOPPERS.stream().map(hopper -> count(hopper, CEItems.SYNTHETIC_RUBBER.get())).toList(),
                count(BASIN, CEItems.SYNTHETIC_RUBBER.get()), count(BASIN.south(), CEItems.SULFUR_DUST.get()), sheets());
            LOG.info("PETRO finish: {} depot {} basin {} press speed {} burner {} items {}", level.getBlockState(BASIN), stacks(DEPOT), stacks(BASIN), level.getBlockEntity(BASIN.above(2)) instanceof com.simibubi.create.content.kinetics.base.KineticBlockEntity press ? press.getSpeed() : "-",
                level.getBlockState(BASIN.below()), level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(BASIN).inflate(6)).stream().map(e -> e.getItem() + " at " + e.blockPosition().toShortString()).toList());
            columns.forEach((name, column) -> LOG.info("PETRO column {} {} {}/{}: stocks {} {} {} {} {} {}", name, column.status(), column.stock(0), column.capacity(),
                column.stock(1), column.stock(2), column.stock(3), column.stock(4), column.stock(5), column.running()));
            towers.forEach((name, tower) -> LOG.info("PETRO tower {} {} {}K: {} | {} | {} | {}", name, tower.status(), Math.round(tower.layerTemperature(0)),
                PlaytestPlant.describe(tower.tank(0)), PlaytestPlant.describe(tower.tank(1)), PlaytestPlant.describe(tower.tank(2)), PlaytestPlant.describe(tower.tank(3))));
        }
    }
}
