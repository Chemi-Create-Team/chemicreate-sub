package net.createplant.client;

import java.util.ArrayList;
import java.util.List;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.CEERegistries;
import com.george_vi.electroenergetics.content.rotor.AlternatorBrushesBlock;
import com.george_vi.electroenergetics.content.rotor.StatorBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.basin.BasinBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.recipe.HeatCondition;
import net.createplant.block.ElectrodeHeadBlock;
import net.createplant.block.ElectrolysisCellBlock;
import net.createplant.block.ElectrolysisControllerBlock;
import net.createplant.block.entity.AmmoniaSeparatorBlockEntity;
import net.createplant.block.entity.ElectrolysisControllerBlockEntity;
import net.createplant.block.entity.ReactionTowerBlockEntity;
import net.createplant.block.entity.ReactorMachineBlockEntity;
import net.createplant.chemistry.ReactorModule;
import net.createplant.gametest.AbsorptionTowerGameTests;
import net.createplant.gametest.HaberBoschGameTests;
import net.createplant.gametest.ReactionTowerGameTests;
import net.createplant.gametest.ReactorGameTests;
import net.createplant.gametest.ThermalControlGameTests;
import net.createplant.registry.CEElectrolysis;
import net.createplant.registry.CEFluids;
import net.createplant.registry.CEItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.FluidStack;
import net.createplant.thermal.FluidForm;
import org.slf4j.Logger;

/**
 * The chemical half of the gunpowder playtest, built north of the liquid nitrogen plant and fed by its liquid nitrogen.
 * Water electrolysis gives the hydrogen and the oxygen; nitrogen and hydrogen meet in a gas tank as one mixture, which is compressed and converted over iron
 * (Haber-Bosch) to liquid ammonia; the ammonia is boiled, part of it is burnt over the oxidation catalyst (Ostwald), the nitric oxide is split from the reaction
 * water in a column, oxidised to the dioxide and absorbed in water as nitric acid; ammonia and nitric acid give ammonium nitrate, which a mixer blends with
 * charcoal and sulfur into gunpowder.
 */
final class GunpowderPlant {
    private static final int Y = -60;
    // Ammonia: the fertilizer playtest's proven synthesis loop, moved north of the air plant.
    private static final BlockPos NITROGEN_EVAPORATOR = new BlockPos(44, Y, -30);
    private static final BlockPos CELL = new BlockPos(20, Y + 1, -30), SYNGAS = new BlockPos(40, Y + 2, -36), FEED_COMPRESSOR = new BlockPos(47, Y + 3, -40),
        CONVERTER = new BlockPos(52, Y + 2, -44), COOLER = new BlockPos(58, Y, -40), SEPARATOR = new BlockPos(68, Y + 2, -42);
    // Nitric acid and the products.
    private static final BlockPos EVAPORATOR = new BlockPos(76, Y + 2, -49), OXIDIZER = new BlockPos(86, Y + 2, -50), NITRIC_COOLER = new BlockPos(92, Y, -46),
        NITRIC_COLUMN = new BlockPos(104, Y, -48), DIOXIDE = new BlockPos(112, Y + 2, -56), ABSORBER = new BlockPos(122, Y + 2, -55),
        NITRATE = new BlockPos(76, Y + 2, -57), BASIN = new BlockPos(78, Y + 1, -61), CHEST = BASIN.east();
    private static PlaytestPlant plant;
    private static ServerLevel level;
    static final List<BlockPos> WATER = new ArrayList<>();
    /** The creative tanks that give the chilled exchangers their liquid nitrogen. */
    static final List<BlockPos> LIQUID_NITROGEN = new ArrayList<>();
    /** The burner's and the nitrate tank's ammonia pumps, each turned through a clutch under a daylight sensor. */
    private static final BlockPos[] TIMED = new BlockPos[2];
    private static BlockPos[] cell;

    private GunpowderPlant() { }

    /** Lets another playtest build with this plant's units on its own plant and level. */
    static void attach(PlaytestPlant p, ServerLevel l) {
        plant = p;
        level = l;
    }


    /** Builds the plant; {@code nitrogenTank} is the air plant's liquid nitrogen tank, drawn from its top. */
    static void build(PlaytestPlant p, ServerLevel l, BlockPos nitrogenTank) {
        plant = p;
        level = l;

        // Hydrogen and oxygen from water electrolysis.
        cell(CELL);
        creative(CELL.south(3), true);
        plant.route(Direction.NORTH, CELL.south(2), List.of(CELL.south(2).below(), CELL.below()), Direction.UP);

        // Nitrogen: the air plant's liquid nitrogen, drawn off its tank, is boiled by water in an exchanger (a gas tank takes no liquid, and a 77 K liquid wears a tank)
        // and the gas goes into the gas tank where it meets the hydrogen.
        mixer(plant, level, SYNGAS);
        BlockPos drawOff = nitrogenTank.above(2), nitrogenIn = new BlockPos(43, SYNGAS.getY(), SYNGAS.getZ() + 1);
        List<BlockPos> liquidNitrogen = new ArrayList<>();
        BlockPos nitrogenOut = cooler(NITROGEN_EVAPORATOR, false, tubeIn -> liquidNitrogen.addAll(plant.route(Direction.UP, drawOff, List.of(drawOff.atY(Y + 22),
            new BlockPos(drawOff.getX(), Y + 22, -16), new BlockPos(tubeIn.getX(), Y + 22, -16), tubeIn.atY(Y + 22), tubeIn), Direction.EAST)));
        plant.route(Direction.EAST, nitrogenOut, List.of(nitrogenOut.east(2), nitrogenOut.east(2).atY(nitrogenIn.getY()), new BlockPos(nitrogenOut.getX() + 2, nitrogenIn.getY(), nitrogenIn.getZ()),
            nitrogenIn), Direction.WEST);
        BlockPos cathode = CELL.west();
        plant.route(Direction.WEST, cathode, List.of(cathode.west(), cathode.west().atY(Y + 21), new BlockPos(cathode.getX() - 1, Y + 21, SYNGAS.getZ() + 2),
            new BlockPos(SYNGAS.getX() - 1, Y + 21, SYNGAS.getZ() + 2), new BlockPos(SYNGAS.getX() - 1, SYNGAS.getY(), SYNGAS.getZ() + 2)), Direction.EAST);
        // The cell makes more hydrogen than the nitrogen can take: a branch lets part of it go, so the gas tank does not fill with hydrogen.
        BlockPos hydrogenBranch = new BlockPos(30, Y + 21, SYNGAS.getZ() + 2);
        tee(hydrogenBranch, Direction.NORTH);
        creative(hydrogenBranch.north(), false);

        // The nitrogen-hydrogen mixture, compressed, to the converter; its hot gas through an exchanger chilled by liquid nitrogen, so the ammonia condenses in the separator, whose unreacted gas goes back.
        plant.compressor(FEED_COMPRESSOR, 256);
        BlockPos synOut = SYNGAS.offset(1, 2, 2), feedSuction = PlaytestPlant.suction(FEED_COMPRESSOR);
        plant.route(Direction.UP, synOut, List.of(synOut.above(), new BlockPos(synOut.getX(), synOut.getY() + 1, feedSuction.getZ()),
            new BlockPos(feedSuction.getX(), synOut.getY() + 1, feedSuction.getZ()), feedSuction), Direction.SOUTH);
        var converter = ReactionTowerGameTests.tower(level, CONVERTER, 6, ItemStack.EMPTY);
        for (int i = 0; i < 6; i++) converter.insert(CEItems.IRON_CATALYST.toStack());
        plant.burner(converter.getBlockPos().offset(-1, -1, -1), BlazeBurnerBlock.HeatLevel.KINDLED);
        BlockPos feedIn = converter.getBlockPos().west(2), feedOut = PlaytestPlant.discharge(FEED_COMPRESSOR);
        plant.route(Direction.UP, feedOut, List.of(feedOut.east(), feedOut.east().atY(Y + 1), new BlockPos(feedOut.getX() + 1, Y + 1, feedIn.getZ()),
            new BlockPos(feedIn.getX(), Y + 1, feedIn.getZ()), feedIn), Direction.EAST);
        BlockPos synthesisCold = cooler(COOLER, converter.getBlockPos().east(2), true);
        HaberBoschGameTests.separator(level, SEPARATOR);
        BlockPos coldIn = SEPARATOR.above().north();
        plant.route(Direction.EAST, synthesisCold, List.of(synthesisCold.east(2), synthesisCold.east(2).atY(coldIn.getY()), new BlockPos(synthesisCold.getX() + 2, coldIn.getY(), coldIn.getZ() - 1),
            new BlockPos(coldIn.getX(), coldIn.getY(), coldIn.getZ() - 1), coldIn), Direction.SOUTH);
        BlockPos recycle = SEPARATOR.above(2), recycleIn = converter.getBlockPos().north(2);
        plant.route(Direction.UP, recycle, List.of(recycle.above(), new BlockPos(recycle.getX(), recycle.getY() + 1, recycleIn.getZ()), new BlockPos(recycleIn.getX(), recycle.getY() + 1, recycleIn.getZ()),
            recycleIn), Direction.SOUTH);

        // The liquid ammonia boils in a heated stirred tank.
        vessel(EVAPORATOR, HeatCondition.HEATED);
        BlockPos liquid = SEPARATOR.below(), evaporatorIn = EVAPORATOR.offset(-1, 0, 1);
        plant.route(Direction.DOWN, liquid, List.of(liquid.west(), liquid.west().atY(Y + 9), new BlockPos(liquid.getX() - 1, Y + 9, evaporatorIn.getZ()),
            new BlockPos(evaporatorIn.getX(), Y + 9, evaporatorIn.getZ()), evaporatorIn), Direction.EAST);

        // Ostwald: ammonia burns in oxygen over the oxidation catalyst; the nitrate tank draws its ammonia from the evaporator separately.
        var oxidizer = ReactionTowerGameTests.tower(level, OXIDIZER, 3, ItemStack.EMPTY);
        for (int i = 0; i < 3; i++) oxidizer.insert(CEItems.OXIDATION_CATALYST.toStack());
        // The gauze has to be hot for the ammonia to burn on it at a useful rate.
        plant.burner(oxidizer.getBlockPos().offset(-1, -1, -1), BlazeBurnerBlock.HeatLevel.SEETHING);
        // Two lines leave the evaporator's roof, to the burner and to the nitrate tank north of it. Each pipe network holds one fluid
        // down to its temperature and pressure, so every batch of ammonia starts the flows afresh and the first line back takes all of it;
        // a daylight sensor on a clutch stops the burner's pump by day and an inverted one the nitrate pump by night, sharing the ammonia.
        BlockPos ammoniaOut = EVAPORATOR.offset(1, 2, 2), oxidizerIn = oxidizer.getBlockPos().west(2), nitrateAmmonia = NITRATE.offset(-1, 0, 2);
        var toOxidizer = plant.route(Direction.UP, ammoniaOut, List.of(ammoniaOut.above(2), new BlockPos(oxidizerIn.getX(), ammoniaOut.getY() + 2, ammoniaOut.getZ()),
            new BlockPos(oxidizerIn.getX(), ammoniaOut.getY() + 2, oxidizerIn.getZ()), oxidizerIn), Direction.EAST, 2);
        BlockPos ammoniaShare = EVAPORATOR.offset(2, 2, 0);
        var toNitrate = plant.route(Direction.UP, ammoniaShare, List.of(ammoniaShare.above(3), new BlockPos(ammoniaShare.getX(), ammoniaShare.getY() + 3, nitrateAmmonia.getZ() + 1),
            new BlockPos(nitrateAmmonia.getX(), ammoniaShare.getY() + 3, nitrateAmmonia.getZ() + 1), new BlockPos(nitrateAmmonia.getX(), ammoniaShare.getY() + 3, nitrateAmmonia.getZ()),
            nitrateAmmonia), Direction.EAST, 4);
        TIMED[0] = toOxidizer.get(3);
        TIMED[1] = toNitrate.get(4);

        // The hot nitric oxide gas is cooled and its reaction water split off in a column.
        BlockPos nitricCold = cooler(NITRIC_COOLER, oxidizer.getBlockPos().east(2), false);
        var column = plant.column(NITRIC_COLUMN, "separate_nitric_oxide");
        BlockPos columnIn = plant.inlet(column, "separate_nitric_oxide");
        plant.route(Direction.EAST, nitricCold, List.of(nitricCold.east(2), nitricCold.east(2).atY(Y + 15), new BlockPos(columnIn.getX(), Y + 15, nitricCold.getZ()),
            new BlockPos(columnIn.getX(), Y + 15, columnIn.getZ()), columnIn), Direction.WEST);

        // The nitric oxide and oxygen to the dioxide in a second tower; the dioxide into an absorption tower with water on top.
        var dioxide = ReactionTowerGameTests.tower(level, DIOXIDE, 3, ItemStack.EMPTY);
        for (int i = 0; i < 3; i++) dioxide.insert(CEItems.OXIDATION_CATALYST.toStack());
        BlockPos dioxideIn = dioxide.getBlockPos().west(2);
        for (var cut : plant.cuts(column, "separate_nitric_oxide")) {
            BlockPos at = cut.pipe();
            if (cut.fluid().isSame(Fluids.WATER)) {
                // The water turns west at once: a void under the nitric oxide line would take the gas through the pipe above it.
                plant.route(Direction.NORTH, at, List.of(at.north(), at.north().west(3)), Direction.WEST, 2);
                creative(at.north().west(4), false);
            } else plant.route(Direction.NORTH, at, List.of(z(at, dioxideIn.getZ()), dioxideIn.atY(at.getY()), dioxideIn), Direction.EAST, 1);
        }
        AbsorptionTowerGameTests.tower(level, ABSORBER, 4, Direction.WEST);
        BlockPos dioxideOut = dioxide.getBlockPos().east(2), absorberIn = ABSORBER.above().west(2);
        plant.route(Direction.EAST, dioxideOut, List.of(dioxideOut.above(), absorberIn), Direction.EAST);
        BlockPos absorberTop = ABSORBER.above(3);
        creative(absorberTop.above(4), true);
        plant.route(Direction.DOWN, absorberTop.above(3), List.of(absorberTop.above()), Direction.DOWN);
        BlockPos offgas = absorberTop.west(2), recycleNo = dioxide.getBlockPos().south(2);
        plant.route(Direction.WEST, offgas, List.of(offgas.north(), offgas.north().atY(Y + 12), new BlockPos(offgas.getX(), Y + 12, recycleNo.getZ() + 2),
            new BlockPos(recycleNo.getX(), Y + 12, recycleNo.getZ() + 2), new BlockPos(recycleNo.getX(), Y + 12, recycleNo.getZ()), recycleNo), Direction.NORTH);

        // The electrolysis oxygen to both towers' north ports.
        BlockPos oxidizerO2 = oxidizer.getBlockPos().north(2), dioxideO2 = dioxide.getBlockPos().north(2), anode = CELL.east(), oxygen = anode.east(2).atY(Y + 13);
        plant.route(Direction.EAST, anode, List.of(anode.east(2), oxygen, z(oxygen, -62), new BlockPos(oxidizerO2.getX(), oxygen.getY(), -62),
            new BlockPos(oxidizerO2.getX(), oxygen.getY(), oxidizerO2.getZ()), oxidizerO2), Direction.SOUTH);
        BlockPos split = new BlockPos(oxidizerO2.getX(), oxygen.getY(), -62);
        tee(split, Direction.EAST);
        plant.route(Direction.EAST, split.east(), List.of(new BlockPos(dioxideO2.getX(), oxygen.getY(), -62), new BlockPos(dioxideO2.getX(), oxygen.getY(), dioxideO2.getZ()), dioxideO2),
            Direction.SOUTH);

        // Ammonia and nitric acid to ammonium nitrate; hoppers carry it to the gunpowder mixer, which also takes charcoal and sulfur.
        vessel(NITRATE, HeatCondition.NONE);
        BlockPos acid = ABSORBER.west(2), nitrateAcid = NITRATE.offset(1, 0, -1);
        plant.route(Direction.WEST, acid, List.of(acid.atY(Y), new BlockPos(acid.getX(), Y, nitrateAcid.getZ()), new BlockPos(nitrateAcid.getX(), Y, nitrateAcid.getZ()), nitrateAcid),
            Direction.SOUTH);
        plant.put(BASIN.below(), Blocks.SMOOTH_STONE.defaultBlockState());
        plant.put(BASIN, AllBlocks.BASIN.getDefaultState().setValue(BasinBlock.FACING, Direction.EAST));
        plant.put(BASIN.above(2), AllBlocks.MECHANICAL_MIXER.getDefaultState());
        // The mixer turns as a cog, from a cogwheel beside it (a motor straight on its top leaves it standing).
        plant.put(BASIN.above(2).east(), AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        plant.motor(BASIN.above(3).east(), Direction.DOWN);
        plant.put(CHEST, Blocks.CHEST.defaultBlockState());
        hoppers(List.of(NITRATE.offset(2, -1, 0), NITRATE.offset(2, -1, -1), NITRATE.offset(2, -1, -2), NITRATE.offset(2, -1, -3)), BASIN);
        feeder(BASIN.north(), Direction.SOUTH, Items.CHARCOAL, "木炭");
        feeder(BASIN.west(), Direction.EAST, CEItems.SULFUR_DUST.get(), "硫黄");

        // The exchanger boils liquid only when little of it meets much water in a pass, so its pump trickles the liquid nitrogen in.
        for (BlockPos[] drive : plant.DRIVES) if (liquidNitrogen.contains(drive[0])) ((com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity) level.getBlockEntity(drive[1])).generatedSpeed.setValue(1);

        plant.sign(CELL.offset(-2, -1, 2), "水の電解（水素）");
        plant.sign(NITROGEN_EVAPORATOR.offset(0, 0, 3), "窒素蒸発器（水で温める）");
        plant.sign(SYNGAS.offset(-1, -2, 4), "混合ガス槽（窒素＋水素）");
        plant.sign(FEED_COMPRESSOR.offset(0, -3, 2), "窒素・水素の圧縮機");
        plant.sign(CONVERTER.offset(-1, -2, 4), "アンモニア合成塔（鉄触媒）");
        plant.sign(COOLER.offset(0, 0, 3), "冷却器（液体窒素）");
        plant.sign(SEPARATOR.offset(1, -2, 1), "アンモニア分離器");
        plant.sign(EVAPORATOR.offset(-1, -2, 4), "アンモニア蒸発器");
        plant.sign(OXIDIZER.offset(-1, -2, 4), "アンモニア酸化塔（オストワルト）");
        plant.sign(NITRIC_COOLER.offset(0, 0, 3), "冷却器");
        plant.sign(NITRIC_COLUMN.offset(-1, 0, 2), "一酸化窒素と水の分離塔");
        plant.sign(DIOXIDE.offset(-1, -2, 4), "二酸化窒素の生成塔");
        plant.sign(ABSORBER.offset(-2, -2, 3), "硝酸の吸収塔");
        plant.sign(NITRATE.offset(-1, -2, 4), "硝酸アンモニウム");
        plant.sign(CHEST.south(), "火薬");
    }

    /** One server tick: water and power on at tick 20, then the plant's own progress. */
    static void step(long tick, Logger log, String tag) {
        if (tick == 20) {
            for (BlockPos water : WATER) plant.supply(water, new FluidStack(Fluids.WATER, 1_000));
            for (BlockPos chill : LIQUID_NITROGEN) plant.supply(chill, FluidForm.LIQUID_NITROGEN.stack(1_000));
            startCell();
            level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(true, level.getServer());
            clutch(TIMED[0], false);
            clutch(TIMED[1], true);
        }
        if (tick % 200 == 0) log.info("{} gunpowder t={}{}", tag, tick, status());
        if (tick % 1200 == 0) plant.logLines(log, tag);
    }

    /** Gunpowder made so far: in the chest and still in the basin. */
    static int gunpowder() { return count(CHEST, Items.GUNPOWDER) + count(BASIN, Items.GUNPOWDER); }

    static String status() {
        var separator = level.getBlockEntity(SEPARATOR) instanceof AmmoniaSeparatorBlockEntity s ? s : null;
        var converter = level.getBlockEntity(CONVERTER.offset(1, 0, 1)) instanceof ReactionTowerBlockEntity t ? t : null;
        var oxidizer = level.getBlockEntity(OXIDIZER.offset(1, 0, 1)) instanceof ReactionTowerBlockEntity t ? t : null;
        var dioxide = level.getBlockEntity(DIOXIDE.offset(1, 0, 1)) instanceof ReactionTowerBlockEntity t ? t : null;
        return "\n  N2+H2 tank   " + tanks(SYNGAS) + "\n  converter    " + (converter == null ? "-" : converter.status()) + " | separator feed " + (separator == null ? "-" : separator.feed().getAmount())
            + " NH3 " + (separator == null ? "-" : separator.liquid().getAmount()) + "\n  evaporator   " + tanks(EVAPORATOR) + "\n  oxidizer     " + (oxidizer == null ? "-" : oxidizer.status())
            + " | dioxide " + (dioxide == null ? "-" : dioxide.status()) + "\n  nitrate      " + tanks(NITRATE) + " | items " + count(NITRATE.offset(2, -1, 0), CEItems.AMMONIUM_NITRATE.get())
            + "\n  gunpowder    " + gunpowder() + " (basin " + items(BASIN) + ")";
    }

    private static BlockPos z(BlockPos at, int z) { return new BlockPos(at.getX(), at.getY(), z); }

    static String tanks(BlockPos base) {
        var handler = level.getCapability(Capabilities.FluidHandler.BLOCK, base, null);
        return handler == null ? "-" : PlaytestPlant.describeAll(handler);
    }

    static String items(BlockPos pos) {
        var handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        if (handler == null) return "-";
        var sb = new StringBuilder();
        for (int i = 0; i < handler.getSlots(); i++) if (!handler.getStackInSlot(i).isEmpty()) sb.append(handler.getStackInSlot(i).getCount()).append(' ').append(handler.getStackInSlot(i).getItem()).append(' ');
        return sb.toString().trim();
    }

    static int count(BlockPos pos, Item item) {
        var handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        int n = 0;
        if (handler != null) for (int i = 0; i < handler.getSlots(); i++) if (handler.getStackInSlot(i).is(item)) n += handler.getStackInSlot(i).getCount();
        return n;
    }

    /**
     * The tube side of an exchanger east of {@code at}: hot gas in from {@code hot} (leaving east), cooling water from a creative tank, or with {@code chilled} liquid nitrogen that boils off to a void
     * (water cannot cool ammonia below its condensing point at this pressure); returns the cold end's first pipe.
     */
    private static BlockPos cooler(BlockPos at, BlockPos hot, boolean chilled) {
        return cooler(at, chilled, tubeIn -> plant.route(Direction.EAST, hot, List.of(hot.east(), hot.east().atY(Y + 7), new BlockPos(hot.getX() + 1, Y + 7, tubeIn.getZ()),
            new BlockPos(tubeIn.getX(), Y + 7, tubeIn.getZ()), tubeIn), Direction.EAST));
    }

    /** The same exchanger with its tube side fed by {@code feed}, which lays the line to the tube end it is given. */
    private static BlockPos cooler(BlockPos at, boolean chilled, java.util.function.Consumer<BlockPos> feed) {
        var cooler = ThermalControlGameTests.build(level, at, Direction.NORTH, 3);
        var along = cooler.getBlockState().getValue(net.createplant.block.ThermalMachineBlock.FACING);
        var members = cooler.members();
        int cells = cooler.exchanger().width * cooler.exchanger().width, top = cooler.exchanger().width - 1;
        BlockPos tubeIn = members.getFirst().relative(along.getOpposite()), tubeOut = members.get(members.size() - cells).relative(along);
        BlockPos shellIn = members.get(members.size() - cells + top).above(), shellOut = members.get(top).above();
        feed.accept(tubeIn);
        creative(shellIn.above(3), !chilled);
        if (chilled) LIQUID_NITROGEN.add(shellIn.above(3));
        plant.route(Direction.DOWN, shellIn.above(2), List.of(shellIn), Direction.DOWN);
        var warm = plant.route(Direction.UP, shellOut, List.of(shellOut.above(2), shellOut.above(2).south(3), shellOut.south(3).atY(Y)), Direction.SOUTH);
        // The warmed cooling water is liquid (or the boiled-off nitrogen a gas): it drains to a void, a gas tank would refuse the water and stop the cooler.
        tee(warm.getLast(), Direction.SOUTH);
        creative(warm.getLast().south(), false);
        PlaytestPlant.require(along == Direction.EAST, "The cooler's tubes run east: " + along);
        return tubeOut;
    }

    /** Puts a clutch between a pump's cog and its motor, the motor one block further out, and a daylight sensor beside the clutch. */
    static void clutch(BlockPos pump, boolean inverted) {
        PlaytestPlant.require(level.getBlockEntity(pump) instanceof com.simibubi.create.content.fluids.pump.PumpBlockEntity, "A pump at " + pump.toShortString());
        for (BlockPos[] drive : plant.DRIVES) {
            if (!drive[0].equals(pump)) continue;
            BlockPos at = drive[1];
            var facing = level.getBlockState(at).getValue(BlockStateProperties.FACING);
            int rpm = ((com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity) level.getBlockEntity(at)).generatedSpeed.getValue();
            BlockPos motor = at.relative(facing.getOpposite());
            PlaytestPlant.require(level.getBlockState(motor).isAir(), "Room for the motor behind the clutch at " + motor.toShortString());
            plant.put(at, AllBlocks.CLUTCH.getDefaultState().setValue(BlockStateProperties.AXIS, facing.getAxis()));
            plant.motor(motor, facing, rpm);
            drive[1] = motor;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos sensor = at.relative(side);
                if (side.getAxis() == facing.getAxis() || !level.getBlockState(sensor).isAir() || !level.canSeeSky(sensor)) continue;
                plant.put(sensor, Blocks.DAYLIGHT_DETECTOR.defaultBlockState().setValue(net.minecraft.world.level.block.DaylightDetectorBlock.INVERTED, inverted));
                return;
            }
            throw new IllegalStateException("No open sky beside the clutch at " + at.toShortString());
        }
        throw new IllegalStateException("No drive for the pump at " + pump.toShortString());
    }

    /** A gas tank three wide and two high where gases meet as one mixture: a tank without a stirrer keeps whatever gases it is given together, drawn off in proportion. */
    static void mixer(PlaytestPlant plant, ServerLevel level, BlockPos base) {
        for (int y = 0; y < 2; y++) for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) plant.put(base.offset(x, y, z), net.createplant.registry.CETransport.IRON_TANK.get().defaultBlockState());
        var tank = (com.simibubi.create.content.fluids.tank.FluidTankBlockEntity) level.getBlockEntity(base);
        com.simibubi.create.api.connectivity.ConnectivityHandler.formMulti(tank);
        PlaytestPlant.require(tank.getControllerBE().getWidth() == 3 && tank.getControllerBE().getHeight() == 2, "The gas tank at " + base.toShortString() + " forms 3x3x2");
    }

    static void creative(BlockPos pos, boolean water) {
        plant.put(pos, AllBlocks.CREATIVE_FLUID_TANK.getDefaultState());
        if (water) WATER.add(pos);
    }

    static void tee(BlockPos cell, Direction side) {
        var state = level.getBlockState(cell);
        PlaytestPlant.require(state.hasProperty(PipeBlock.PROPERTY_BY_DIRECTION.get(side)), "A pipe to branch at " + cell.toShortString() + ": " + state);
        plant.put(cell, state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), true));
    }

    /** A 3x3 stirred tank two layers high with its stirrer on the roof, a cogwheel turning the stirrer from the west under a motor, and a burner for the heat. */
    static ReactorMachineBlockEntity vessel(BlockPos base, HeatCondition heat) {
        var vessel = ReactorGameTests.assemble(level, base, ReactorModule.STIRRED, 2);
        BlockPos cog = base.offset(0, 2, 1);
        plant.put(cog, AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        plant.motor(cog.above(), Direction.DOWN);
        if (heat != HeatCondition.NONE) plant.burner(base.below(), BlazeBurnerBlock.HeatLevel.KINDLED);
        return vessel;
    }

    /** A chest of raw material over a hopper that feeds it into the block beside. */
    static void feeder(BlockPos hopper, Direction into, Item item, String name) {
        plant.put(hopper, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, into));
        plant.put(hopper.above(), Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, into.getOpposite()));
        var chest = (ChestBlockEntity) level.getBlockEntity(hopper.above());
        for (int slot = 0; slot < chest.getContainerSize(); slot++) chest.setItem(slot, new ItemStack(item, item.getDefaultMaxStackSize()));
        plant.sign(hopper.relative(into.getOpposite()), name);
    }

    /** A chain of hoppers, the first under a tank corner, each pointing at the next and the last into {@code target}. */
    static void hoppers(List<BlockPos> chain, BlockPos target) {
        for (int i = 0; i < chain.size(); i++) {
            BlockPos next = i + 1 < chain.size() ? chain.get(i + 1) : target, at = chain.get(i);
            var facing = Direction.fromDelta(next.getX() - at.getX(), next.getY() - at.getY(), next.getZ() - at.getZ());
            PlaytestPlant.require(facing != null && facing != Direction.UP, "A hopper at " + at.toShortString() + " cannot point at " + next.toShortString());
            plant.put(at, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, facing));
        }
    }

    /** An electrolysis cell along Z with its head, a controller panel on the north, and a motor-driven alternator to the east. */
    static void cell(BlockPos at) {
        plant.put(at, CEElectrolysis.CELL.get().defaultBlockState().setValue(ElectrolysisCellBlock.AXIS, Direction.Axis.Z));
        plant.put(at.above(), CEElectrolysis.HEAD.get().defaultBlockState().setValue(ElectrodeHeadBlock.AXIS, Direction.Axis.Z));
        for (int y = 0; y < 2; y++)
            plant.put(at.north().above(y), CEElectrolysis.CONTROLLER.get().defaultBlockState().setValue(ElectrolysisControllerBlock.FACING, Direction.NORTH));
        BlockPos brush = at.offset(4, 1, -3), rotor = brush.east();
        plant.motor(brush.west(), Direction.EAST, 256);
        plant.put(brush, CEEBlocks.ALTERNATOR_BRUSHES.getDefaultState().setValue(BlockStateProperties.FACING, Direction.WEST).setValue(AlternatorBrushesBlock.ROLL, true));
        plant.put(rotor, CEEBlocks.ALTERNATOR_ROTOR.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        for (var side : new Direction[] {Direction.NORTH, Direction.SOUTH, Direction.UP, Direction.DOWN})
            plant.put(rotor.relative(side), CEEBlocks.STATOR.getDefaultState().setValue(StatorBlock.FACING, side.getOpposite()).setValue(StatorBlock.ROLL, true));
        cell = new BlockPos[] {at, brush};
    }

    /** Fits the cell's sixteen electrode plates, wires its alternator to the panel and presses START, as a player would. */
    static void startCell() {
        var copper = CEERegistries.WIRE_TYPE.get(ResourceLocation.fromNamespaceAndPath("electroenergetics", "copper"));
        var wiring = InfrastructureSavedData.load(level);
        var player = FakePlayerFactory.getMinecraft(level);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        BlockPos at = cell[0], brush = cell[1], panel = at.north().above();
        var rack = level.getCapability(Capabilities.ItemHandler.BLOCK, at.above(), Direction.UP);
        PlaytestPlant.require(rack != null && rack.insertItem(1, new ItemStack(CEElectrolysis.NICKEL_ELECTRODE_PLATE.get(), 16), false).isEmpty(), "Sixteen nickel plates fill the head");
        var controller = (ElectrolysisControllerBlockEntity) level.getBlockEntity(at.north());
        PlaytestPlant.require(controller.validate(), "The electrolysis cell forms: " + controller.status());
        for (int terminal = 0; terminal < 2; terminal++) wiring.connect(new InWorldNode(terminal, brush), new InWorldNode(terminal, panel), copper);
        level.getBlockState(panel).useWithoutItem(level, player, new BlockHitResult(Vec3.atLowerCornerOf(panel).add(.75, .21, 0), Direction.NORTH, panel, false));
        PlaytestPlant.require(controller.enabled(), "START enables the cell");
    }
}
