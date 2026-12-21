package net.createkombinat.gametest;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.CentrifugalTurbomachineBlock;
import net.createkombinat.block.CentrifugalTurbomachinePartBlock;
import net.createkombinat.block.entity.CentrifugalTurbomachineBlockEntity;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CEProcessBlocks;
import net.createkombinat.registry.CETurbomachine;
import net.createkombinat.thermal.FluidForm;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.FluidThermal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class CentrifugalTurbomachineGameTests {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final BlockPos CENTRE = new BlockPos(10, 3, 10);  // the template floor is at y 1, so the bottom layer is y 2

    private static FluidStack air(int amount) { return FluidThermal.at(new FluidStack(CEFluids.AIR_GAS.get(), amount), 300); }

    /** The cell {right, up} from the centre, moved {back} blocks behind the machine. */
    private static BlockPos cell(GameTestHelper h, BlockPos centre, Direction facing, int right, int up, int back) {
        return CentrifugalTurbomachineBlock.cell(h.absolutePos(centre), facing, right, up).relative(facing.getOpposite(), back);
    }

    private static CentrifugalTurbomachineBlockEntity build(GameTestHelper h, BlockPos centre, Direction facing, boolean expands) {
        CentrifugalTurbomachineBlock.place(h.getLevel(), h.absolutePos(centre), facing, expands);
        return (CentrifugalTurbomachineBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(centre));
    }

    /** A Create shaft on the back face of the machine and a creative motor behind it. */
    private static void drive(GameTestHelper h, BlockPos centre, Direction facing, int rpm) {
        var level = h.getLevel();
        level.setBlock(cell(h, centre, facing, 0, 0, 1), AllBlocks.SHAFT.getDefaultState().setValue(RotatedPillarKineticBlock.AXIS, facing.getAxis()), 3);
        BlockPos motor = cell(h, centre, facing, 0, 0, 2);
        level.setBlock(motor, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(DirectionalKineticBlock.FACING, facing), 3);
        ((CreativeMotorBlockEntity) level.getBlockEntity(motor)).generatedSpeed.setValue(rpm);
    }

    /** The gas port of the axial eye on the front face. */
    private static net.neoforged.neoforge.fluids.capability.IFluidHandler eyePort(GameTestHelper h, BlockPos centre, Direction facing) {
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, cell(h, centre, facing, 0, 0, 0), facing);
    }

    /** The port on the top of the east column: the compressor's discharge, the turbine's inlet. */
    private static net.neoforged.neoforge.fluids.capability.IFluidHandler dischargePort(GameTestHelper h, BlockPos centre, Direction facing) {
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, cell(h, centre, facing, 1, 1, 0), Direction.UP);
    }

    /** A compressor driven by a motor and 1000 mB of air fed to its eye. */
    private static CentrifugalTurbomachineBlockEntity scenario(GameTestHelper h, BlockPos centre, Direction facing, int rpm) {
        var machine = build(h, centre, facing, false);
        drive(h, centre, facing, rpm);
        var inlet = eyePort(h, centre, facing);
        h.assertTrue(inlet != null && inlet.fill(air(1000), FluidAction.EXECUTE) == 1000, "The eye takes gas from a pipe");
        return machine;
    }

    private static double ratio(net.createkombinat.thermal.ThermalFluidTank outlet) { return FluidState.pascal(outlet.getFluid()) / FluidState.pascal(air(1)); }

    private static void assertCompressed(GameTestHelper h, BlockPos centre, Direction facing, CentrifugalTurbomachineBlockEntity machine) {
        var outlet = machine.outlet();
        h.assertTrue(net.createkombinat.thermal.Compression.isAir(outlet.getFluid()) && !outlet.isEmpty() && ratio(outlet) > 7 && ratio(outlet) < 9, "Compressed air appears in the outlet at about eight times the pressure: " + machine.status() + " " + ratio(outlet));
        h.assertTrue(Math.abs(outlet.kelvin() - net.createkombinat.thermal.FluidState.kelvin(air(1))) < .5, "The compressed air keeps the inlet temperature: " + outlet.kelvin());
        h.assertTrue(machine.inlet().getFluidAmount() + outlet.getFluidAmount() == 1000, "No gas is lost to compression");
        var drive = (com.simibubi.create.content.kinetics.base.KineticBlockEntity) h.getLevel().getBlockEntity(cell(h, centre, facing, 0, 0, 0));
        h.assertTrue(machine.status().equals("running") || machine.work() == 0, "The machine reports its state: " + machine.status());
        h.assertTrue(drive.calculateStressApplied() >= 0, "The machine carries the load on its shaft");
        var port = dischargePort(h, centre, facing);
        h.assertTrue(port != null && port.fill(air(10), FluidAction.SIMULATE) == 0 && port.drain(1, FluidAction.SIMULATE).getAmount() == 1, "The discharge gives the compressed gas upward");
        h.assertTrue(h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, cell(h, centre, facing, 1, 1, 0), Direction.EAST) == null, "Only its top face is a port");
        h.assertTrue(h.getLevel().getBlockEntity(cell(h, centre, facing, 1, 0, 0)) == null, "The middle cell of the east column is plain casing");
        var eye = eyePort(h, centre, facing);
        h.assertTrue(eye != null && eye.drain(1, FluidAction.SIMULATE).isEmpty(), "The eye gives no gas back");
        h.assertTrue(h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, cell(h, centre, facing, 0, 0, 0), facing.getOpposite()) == null, "The back face has no gas port");
    }

    @GameTest(template = "test_fractionation")
    public static void placingBuildsNineCellsAndBreakingOneRemovesAll(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setYRot(0);
        player.setPos(h.absolutePos(new BlockPos(28, 2, 28)).getCenter());
        BlockPos centre = h.absolutePos(CENTRE);
        BlockPos floor = centre.below(2);
        var stack = CEProcessBlocks.CENTRIFUGAL_COMPRESSOR.toStack();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(floor.above().getCenter(), Direction.UP, floor, false));
        level.setBlock(centre.above().east(), Blocks.STONE.defaultBlockState(), 3);
        stack.useOn(hit);
        h.assertTrue(level.getBlockState(centre).isAir(), "One occupied cell stops the placement");
        level.setBlock(centre.above().east(), Blocks.AIR.defaultBlockState(), 3);
        stack.useOn(hit);
        h.assertTrue(level.getBlockState(centre).is(CEProcessBlocks.CENTRIFUGAL_COMPRESSOR.get())
            && level.getBlockState(centre).getValue(CentrifugalTurbomachineBlock.FACING) == Direction.NORTH, "The clicked block is the bottom middle, so the controller is one higher");
        h.assertTrue(count(level, centre) == 9, "The machine fills 9 cells");
        h.assertTrue(player.getItemInHand(InteractionHand.MAIN_HAND).isEmpty(), "Placing uses one item");

        level.destroyBlock(cell(h, CENTRE, Direction.NORTH, 1, 1, 0), false);
        h.assertTrue(count(level, centre) == 0, "Breaking one cell removes the whole machine");
        h.assertTrue(items(h, centre) == 1, "It drops one item");

        CentrifugalTurbomachineBlock.place(level, centre, Direction.NORTH);
        player.setShiftKeyDown(true);
        var wrench = AllItems.WRENCH.asStack();
        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        wrench.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(centre.getCenter(), Direction.UP, centre.below(), false)));
        h.assertTrue(count(level, centre) == 0 && items(h, centre) == 2, "Sneak-wrenching a cell removes the whole machine and drops one item");
        h.succeed();
    }

    private static int count(net.minecraft.world.level.Level level, BlockPos centre) {
        int cells = 0;
        for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-1, -1, -1), centre.offset(1, 1, 1)))
            if (level.getBlockState(pos).getBlock() instanceof CentrifugalTurbomachinePartBlock || level.getBlockState(pos).getBlock() instanceof CentrifugalTurbomachineBlock) cells++;
        return cells;
    }

    private static int items(GameTestHelper h, BlockPos centre) {
        int total = 0;
        for (var item : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(centre).inflate(4)))
            if (item.getItem().is(CEProcessBlocks.CENTRIFUGAL_COMPRESSOR.asItem())) total += item.getItem().getCount();
        return total;
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void compressedAirLeavesTheOutletAtTheInletTemperature(GameTestHelper h) {
        var machine = scenario(h, CENTRE, Direction.NORTH, 128);
        h.runAfterDelay(40, () -> {
            assertCompressed(h, CENTRE, Direction.NORTH, machine);
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void belowSixteenRpmNothingHappens(GameTestHelper h) {
        var machine = scenario(h, CENTRE, Direction.NORTH, 8);
        h.runAfterDelay(40, () -> {
            h.assertTrue(machine.outlet().isEmpty() && machine.inlet().getFluidAmount() == 1000, "Slow rotation does not compress");
            h.assertTrue(machine.status().equals("speed") && machine.flow() == 0, "It reports the missing speed: " + machine.status());
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void otherFacingsWorkInBothDirections(GameTestHelper h) {
        BlockPos east = new BlockPos(8, 3, 16), west = new BlockPos(22, 3, 16), south = new BlockPos(16, 3, 6);
        var a = scenario(h, east, Direction.EAST, 128);
        var b = scenario(h, west, Direction.WEST, 128);
        var c = scenario(h, south, Direction.SOUTH, 128);
        h.runAfterDelay(40, () -> {
            assertCompressed(h, east, Direction.EAST, a);
            assertCompressed(h, west, Direction.WEST, b);
            assertCompressed(h, south, Direction.SOUTH, c);
            h.succeed();
        });
    }

    /** A turbine driven by a motor and 1000 mB of compressed air fed to its inlet. */
    private static CentrifugalTurbomachineBlockEntity expander(GameTestHelper h, BlockPos centre, Direction facing, int rpm) {
        var machine = build(h, centre, facing, true);
        drive(h, centre, facing, rpm);
        feed(h, centre, facing, 1000);
        return machine;
    }

    private static void feed(GameTestHelper h, BlockPos centre, Direction facing, int amount) {
        var inlet = dischargePort(h, centre, facing);
        h.assertTrue(inlet != null && inlet.fill(FluidThermal.at(FluidForm.COMPRESSED_AIR.stack(amount), 300), FluidAction.EXECUTE) == amount, "The turbine inlet takes compressed gas");
    }

    /** Two encased fans on a gearbox in place of the drive's shaft: a fixed stress load on the shaft network. */
    private static void load(GameTestHelper h, BlockPos centre, Direction facing) {
        BlockPos gearbox = cell(h, centre, facing, 0, 0, 1);
        h.getLevel().setBlock(gearbox, AllBlocks.GEARBOX.getDefaultState().setValue(RotatedPillarKineticBlock.AXIS, Direction.Axis.Y), 3);
        for (int side : new int[] {-1, 1}) {
            BlockPos fan = cell(h, centre, facing, side, 0, 1);
            Direction out = Direction.getNearest(fan.getX() - gearbox.getX(), 0, fan.getZ() - gearbox.getZ());
            h.getLevel().setBlock(fan, AllBlocks.ENCASED_FAN.getDefaultState().setValue(DirectionalKineticBlock.FACING, out), 3);
        }
    }

    /** A turbine whose shaft network is settled before the gas arrives; the fans load the network when asked. */
    private static CentrifugalTurbomachineBlockEntity settled(GameTestHelper h, BlockPos centre, Direction facing, int rpm, int amount, boolean loaded) {
        var machine = build(h, centre, facing, true);
        drive(h, centre, facing, rpm);
        if (loaded) load(h, centre, facing);
        h.runAfterDelay(10, () -> feed(h, centre, facing, amount));
        return machine;
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void compressorPressureRatioRisesWithTheRotationSpeed(GameTestHelper h) {
        BlockPos east = new BlockPos(8, 3, 16), west = new BlockPos(22, 3, 16), south = new BlockPos(16, 3, 6);
        var slow = scenario(h, east, Direction.EAST, 64);
        var medium = scenario(h, west, Direction.WEST, 128);
        var fast = scenario(h, south, Direction.SOUTH, 256);
        h.runAfterDelay(40, () -> {
            double a = ratio(slow.outlet()), b = ratio(medium.outlet()), c = ratio(fast.outlet());
            LOGGER.info("TURBO_DATA compressor_ratio_air rpm64={} rpm128={} rpm256={}", a, b, c);
            h.assertTrue(a > 1.2 && a < b && b < c, "A faster rotor compresses more: " + a + " " + b + " " + c);
            h.assertTrue(b >= 7 && b <= 9, "Air at 128 RPM is compressed about eight-fold: " + b);
            h.assertTrue(c <= CentrifugalTurbomachineBlockEntity.MAX_RATIO + .01, "The ratio is capped: " + c);
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void compressedAirFedToADischargeExpandsOneStepDown(GameTestHelper h) {
        var machine = expander(h, CENTRE, Direction.NORTH, 128);
        h.runAfterDelay(40, () -> {
            var eye = machine.inlet();
            h.assertTrue(machine.expanding(), "Reverse feed selects expansion");
            h.assertTrue(net.createkombinat.thermal.Compression.isAir(eye.getFluid()) && !eye.isEmpty(), "Air leaves at the exhaust one grade lower: " + machine.status());
            h.assertTrue(Math.abs(FluidState.pascal(eye.getFluid()) * 8 - FluidState.pascal(FluidForm.COMPRESSED_AIR.stack(1))) < 1, "One pressure step down: " + FluidState.pascal(eye.getFluid()));
            h.assertTrue(eye.getFluidAmount() + machine.outlet().getFluidAmount() == 1000, "No gas is lost to expansion");
            h.assertTrue(eye.kelvin() <= FluidState.AMBIENT_K + .5, "Expansion never heats the gas: " + eye.kelvin());
            var exhaust = eyePort(h, CENTRE, Direction.NORTH);
            h.assertTrue(exhaust != null && exhaust.drain(1, FluidAction.SIMULATE).getAmount() == 1, "The exhaust gives the expanded gas");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void anExpanderOnAnUnloadedNetworkDoesNotCool(GameTestHelper h) {
        var machine = settled(h, CENTRE, Direction.NORTH, 128, 1000, false);
        h.runAfterDelay(30, () -> {
            h.assertTrue(machine.expanding() && !machine.inlet().isEmpty(), "It expands: " + machine.status());
            h.assertTrue(Math.abs(machine.inlet().kelvin() - FluidState.AMBIENT_K) < 1, "No other member takes shaft work, so the gas is only throttled: " + machine.inlet().kelvin());
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void anExpanderCoolsAsFarAsTheShaftNetworkTakesWork(GameTestHelper h) {
        var machine = settled(h, CENTRE, Direction.NORTH, 128, 1, true);
        h.runAfterDelay(30, () -> {
            double cooled = FluidState.AMBIENT_K - machine.inlet().kelvin();
            LOGGER.info("TURBO_DATA expander_cooling_loaded_K={} available_W={} demand_SU={} taken_W={}", cooled, machine.available(), machine.demand(), machine.work());
            h.assertTrue(machine.expanding() && machine.inlet().getFluidAmount() == 1, "It expands: " + machine.status());
            h.assertTrue(cooled > 5, "The fans on the shaft take work, so the gas cools: " + cooled);
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void expanderEfficiencyPeaksAtTheOptimalRotationSpeed(GameTestHelper h) {
        BlockPos east = new BlockPos(8, 3, 16), west = new BlockPos(22, 3, 16), south = new BlockPos(16, 3, 6), north = new BlockPos(16, 3, 22);
        var slow = expander(h, east, Direction.EAST, 16);
        var best = expander(h, west, Direction.WEST, 81);
        var fast = expander(h, south, Direction.SOUTH, 256);
        var middle = expander(h, north, Direction.NORTH, 128);
        h.runAfterDelay(40, () -> {
            LOGGER.info("TURBO_DATA expander_efficiency rpm16={} rpm81={} rpm128={} rpm256={}", slow.efficiency(), best.efficiency(), middle.efficiency(), fast.efficiency());
            h.assertTrue(best.efficiency() > .8 && best.efficiency() > middle.efficiency(), "The rotor is most efficient near its optimal speed: " + best.efficiency());
            h.assertTrue(best.efficiency() > slow.efficiency() && slow.efficiency() > 0, "Slower is worse: " + slow.efficiency());
            h.assertTrue(best.efficiency() > fast.efficiency(), "Faster is worse: " + fast.efficiency());
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void expandingGasReturnsShaftPowerToTheNetwork(GameTestHelper h) {
        var machine = settled(h, CENTRE, Direction.NORTH, 128, 1000, true);
        h.runAfterDelay(16, () -> {
            var drive = (com.simibubi.create.content.kinetics.base.KineticBlockEntity) h.getLevel().getBlockEntity(cell(h, CENTRE, Direction.NORTH, 0, 0, 0));
            h.assertTrue(machine.work() > 0 && machine.status().equals("expanding"), "It expands: " + machine.status());
            h.assertTrue(drive.calculateStressApplied() == 0, "Expansion has no applied stress: " + drive.calculateStressApplied());
            h.assertTrue(drive.hasNetwork() && drive.getOrCreateNetwork().sources.containsKey(drive) && drive.getOrCreateNetwork().getActualCapacityOf(drive) > 0, "The network counts the recovered power");
            h.assertTrue(machine.work() < machine.available(), "The shaft takes only what the fans draw: " + machine.work() + " of " + machine.available());
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void expandingGasGivesBackLessEnergyThanCompressingItTook(GameTestHelper h) {
        BlockPos west = new BlockPos(22, 3, 16);
        var compressor = scenario(h, CENTRE, Direction.NORTH, 128);
        var turbine = settled(h, west, Direction.WEST, 128, 1000, true);
        var compressorDrive = (com.simibubi.create.content.kinetics.base.KineticBlockEntity) h.getLevel().getBlockEntity(cell(h, CENTRE, Direction.NORTH, 0, 0, 0));
        var turbineDrive = (com.simibubi.create.content.kinetics.base.KineticBlockEntity) h.getLevel().getBlockEntity(cell(h, west, Direction.WEST, 0, 0, 0));
        double[] seen = new double[6];
        h.onEachTick(() -> {
            if (seen[0] == 0 && compressor.flow() > 0) { seen[0] = compressorDrive.calculateStressApplied() * 128; seen[1] = compressor.flow(); }
            if (seen[2] == 0 && turbine.flow() > 0) { seen[2] = turbine.work() / CentrifugalTurbomachineBlockEntity.WATTS_PER_SU; seen[3] = turbine.available() / CentrifugalTurbomachineBlockEntity.WATTS_PER_SU; seen[4] = turbine.flow(); }
        });
        h.runAfterDelay(40, () -> {
            LOGGER.info("TURBO_DATA energy compressor_SU={} expander_returned_SU={} compressor_SU_per_mB={} expander_available_SU_per_mB={}", seen[0], seen[2], seen[0] / seen[1], seen[3] / seen[4]);
            h.assertTrue(seen[0] > 0 && seen[2] > 0, "Both machines run: " + compressor.status() + " " + turbine.status());
            h.assertTrue(seen[0] > seen[2], "The compressor draws more shaft power than the expander returns: " + seen[0] + " vs " + seen[2]);
            h.assertTrue(seen[0] / seen[1] > seen[3] / seen[4], "Per mB the expansion cannot recover what the compression took: " + seen[0] / seen[1] + " vs " + seen[3] / seen[4]);
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void reverseGasStartsAndDrivesAFanThenStops(GameTestHelper h) {
        var machine = build(h, CENTRE, Direction.NORTH, false);
        load(h, CENTRE, Direction.NORTH);
        BlockPos fanPos = cell(h, CENTRE, Direction.NORTH, 1, 0, 1);
        var fan = (com.simibubi.create.content.kinetics.base.KineticBlockEntity) h.getLevel().getBlockEntity(fanPos);
        h.runAfterDelay(10, () -> {
            h.assertTrue(machine.getSpeed() == 0 && fan.getSpeed() == 0, "There is no motor or rotation");
            feed(h, CENTRE, Direction.NORTH, 40);
        });
        h.runAfterDelay(14, () -> {
            h.assertTrue(machine.isSource() && !machine.hasSource() && machine.getSpeed() != 0, "Reverse gas alone starts the rotor");
            h.assertTrue(fan.getSpeed() != 0 && machine.work() > 0, "The turbine alone drives the actual fan");
            h.assertTrue(machine.getOrCreateNetwork().getActualCapacityOf(machine) > 0, "Create registers the turbine's capacity");
            h.assertTrue(machine.inlet().getFluidAmount() + machine.outlet().getFluidAmount() == 40, "Gas is conserved");
            h.assertTrue(machine.inlet().kelvin() < 299, "The shaft work cools the exhaust");
        });
        h.runAfterDelay(40, () -> {
            h.assertTrue(machine.outlet().isEmpty() && machine.work() == 0 && !machine.isSource(), "Exhausted feed removes capacity");
            h.assertTrue(machine.getSpeed() == 0 && fan.getSpeed() == 0, "The disconnected-from-power network stops");
            eyePort(h, CENTRE, Direction.NORTH).drain(1000, FluidAction.EXECUTE);
            h.assertTrue(eyePort(h, CENTRE, Direction.NORTH).fill(air(40), FluidAction.EXECUTE) == 40, "Forward feed restores compression");
        });
        h.runAfterDelay(50, () -> {
            h.assertTrue(!machine.expanding() && machine.getSpeed() == 0 && machine.outlet().isEmpty(), "Compression cannot drive itself");
            drive(h, CENTRE, Direction.NORTH, 128);
        });
        h.runAfterDelay(75, () -> {
            h.assertTrue(!machine.outlet().isEmpty() && !machine.isSource(), "External power resumes compression");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void blockedExpanderLosesCapacityAndRestartsWhenDrained(GameTestHelper h) {
        var machine = build(h, CENTRE, Direction.NORTH, false);
        load(h, CENTRE, Direction.NORTH);
        var fan = (com.simibubi.create.content.kinetics.base.KineticBlockEntity) h.getLevel().getBlockEntity(cell(h, CENTRE, Direction.NORTH, 1, 0, 1));
        h.runAfterDelay(10, () -> feed(h, CENTRE, Direction.NORTH, 100));
        h.runAfterDelay(15, () -> {
            h.assertTrue(fan.getSpeed() != 0, "The gas drives the fan first");
            machine.inlet().fill(air(machine.inlet().getCapacity() * 2), FluidAction.EXECUTE);
        });
        h.runAfterDelay(25, () -> {
            h.assertTrue(machine.status().equals("output") && !machine.isSource() && fan.getSpeed() == 0, "A full product tank stops the turbine: " + machine.status() + ", source=" + machine.isSource() + ", fan=" + fan.getSpeed() + ", space=" + machine.inlet().getSpace());
            int retained = machine.outlet().getFluidAmount();
            h.assertTrue(retained > 0, "Blocked gas remains in the feed tank");
            var access = h.getLevel().registryAccess();
            machine.loadWithComponents(machine.saveWithFullMetadata(access), access);
            h.assertTrue(machine.outlet().getFluidAmount() == retained && !machine.isSource(), "Reload preserves blocked gas without generation");
        });
        h.runAfterDelay(35, () -> {
            h.assertTrue(fan.getSpeed() == 0 && machine.work() == 0, "Reload cannot generate against a blocked exhaust");
            eyePort(h, CENTRE, Direction.NORTH).drain(Integer.MAX_VALUE, FluidAction.EXECUTE);
        });
        h.runAfterDelay(40, () -> {
            h.assertTrue(machine.isSource() && fan.getSpeed() != 0, "Draining the exhaust restarts the rotor");
            h.getLevel().destroyBlock(cell(h, CENTRE, Direction.NORTH, 1, 0, 0), false);
        });
        h.runAfterDelay(50, () -> {
            h.assertTrue(h.getLevel().getBlockEntity(h.absolutePos(CENTRE)) == null && fan.getSpeed() == 0, "Dismantling removes the generating source");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void activeExpanderReloadRevalidatesItsFuel(GameTestHelper h) {
        var original = build(h, CENTRE, Direction.NORTH, false);
        load(h, CENTRE, Direction.NORTH);
        var level = h.getLevel();
        BlockPos pos = h.absolutePos(CENTRE);
        var fan = (com.simibubi.create.content.kinetics.base.KineticBlockEntity) level.getBlockEntity(cell(h, CENTRE, Direction.NORTH, 1, 0, 1));
        h.runAfterDelay(10, () -> feed(h, CENTRE, Direction.NORTH, 100));
        h.runAfterDelay(15, () -> {
            h.assertTrue(original.isSource() && fan.getSpeed() != 0, "The original source runs");
            var saved = original.saveWithFullMetadata(level.registryAccess());
            int amount = original.outlet().getFluidAmount();
            original.onChunkUnloaded();
            h.assertTrue(fan.getSpeed() == 0, "Unloading withdraws the source from the still-loaded fan");
            level.removeBlockEntity(pos);
            var restored = new CentrifugalTurbomachineBlockEntity(pos, level.getBlockState(pos));
            restored.loadWithComponents(saved, level.registryAccess());
            level.setBlockEntity(restored);
            h.assertTrue(restored.outlet().getFluidAmount() == amount && restored.calculateAddedStressCapacity() == 0, "The saved gas remains but capacity must be earned again");
        });
        h.runAfterDelay(25, () -> {
            var restored = (CentrifugalTurbomachineBlockEntity) level.getBlockEntity(pos);
            h.assertTrue(restored.isSource() && fan.getSpeed() != 0 && restored.work() > 0, "The restored machine resumes processing and driving");
            restored.outlet().drain(Integer.MAX_VALUE, FluidAction.EXECUTE);
        });
        h.runAfterDelay(35, () -> {
            var restored = (CentrifugalTurbomachineBlockEntity) level.getBlockEntity(pos);
            h.assertTrue(!restored.isSource() && fan.getSpeed() == 0, "No saved energy remains after the gas is gone");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void expanderSharesAndTakesOverAnExternallyDrivenNetwork(GameTestHelper h) {
        var machine = settled(h, CENTRE, Direction.NORTH, 128, 20, true);
        var level = h.getLevel();
        BlockPos motorPos = cell(h, CENTRE, Direction.NORTH, 0, 0, 2);
        var fan = (com.simibubi.create.content.kinetics.base.KineticBlockEntity) level.getBlockEntity(cell(h, CENTRE, Direction.NORTH, 1, 0, 1));
        h.runAfterDelay(12, () -> {
            h.assertTrue(machine.hasSource() && machine.isSource() && fan.getSpeed() != 0, "Gas supplies capacity alongside the existing motor");
            h.assertTrue(Math.abs(machine.getGeneratedSpeed()) == 128, "The turbine respects the motor speed");
        });
        h.runAfterDelay(20, () -> {
            h.assertTrue(!machine.isSource() && machine.hasSource() && fan.getSpeed() != 0, "Dry turbine withdraws only its own capacity");
            h.assertTrue(!machine.getOrCreateNetwork().sources.containsKey(machine), "No dry turbine source remains in the motor network");
            feed(h, CENTRE, Direction.NORTH, 100);
        });
        h.runAfterDelay(24, () -> {
            h.assertTrue(machine.isSource(), "Refilling restores capacity");
            level.destroyBlock(motorPos, false);
        });
        h.runAfterDelay(30, () -> {
            h.assertTrue(!machine.hasSource() && machine.isSource() && fan.getSpeed() != 0, "Gas takes over after motor removal");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void compressionRejectsReverseFeedUntilEmpty(GameTestHelper h) {
        var compressor = scenario(h, CENTRE, Direction.NORTH, 128);
        h.runAfterDelay(40, () -> {
            var discharge = dischargePort(h, CENTRE, Direction.NORTH);
            var compressed = FluidThermal.at(FluidForm.COMPRESSED_AIR.stack(10), 300);
            h.assertTrue(!compressor.outlet().isEmpty(), "The compressor holds product");
            h.assertTrue(discharge.fill(compressed, FluidAction.SIMULATE) == 0 && discharge.fill(compressed, FluidAction.EXECUTE) == 0 && !discharge.isFluidValid(0, compressed),
                "A discharge fill is refused");
            discharge.drain(1000, FluidAction.EXECUTE);
            h.assertTrue(compressor.outlet().isEmpty() && discharge.fill(compressed, FluidAction.EXECUTE) == 0, "Remaining forward feed prevents reversal");
            compressor.inlet().drain(1000, FluidAction.EXECUTE);
            h.assertTrue(discharge.fill(compressed, FluidAction.SIMULATE) > 0 && !compressor.expanding(), "Simulation does not switch modes");
            h.assertTrue(discharge.fill(compressed, FluidAction.EXECUTE) > 0 && compressor.expanding(), "Reverse feed switches the empty machine to expansion");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void expansionRejectsForwardFeedUntilEmpty(GameTestHelper h) {
        var turbine = expander(h, CENTRE, Direction.NORTH, 128);
        h.runAfterDelay(40, () -> {
            var exhaust = eyePort(h, CENTRE, Direction.NORTH);
            h.assertTrue(turbine.expanding() && !turbine.inlet().isEmpty(), "The turbine holds expanded product");
            h.assertTrue(exhaust.fill(air(10), FluidAction.SIMULATE) == 0 && exhaust.fill(air(10), FluidAction.EXECUTE) == 0 && !exhaust.isFluidValid(0, air(10)), "An exhaust fill is refused");
            h.assertTrue(!exhaust.drain(1000, FluidAction.EXECUTE).isEmpty(), "The product can be drained");
            turbine.outlet().drain(1000, FluidAction.EXECUTE);
            h.assertTrue(exhaust.fill(air(10), FluidAction.SIMULATE) == 10 && turbine.expanding(), "Simulation does not switch modes");
            h.assertTrue(exhaust.fill(air(10), FluidAction.EXECUTE) == 10 && !turbine.expanding(), "Forward feed switches the empty machine to compression");
            var inlet = dischargePort(h, CENTRE, Direction.NORTH);
            h.assertTrue(inlet.drain(1, FluidAction.SIMULATE).isEmpty(), "The inlet gives no gas back");
            h.assertTrue(h.getLevel().getBlockEntity(cell(h, CENTRE, Direction.NORTH, -1, 1, 0)) == null, "The turbine has no second suction nozzle");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation")
    public static void migratedUnmarkedInventoryCanBeRecoveredWithoutProcessing(GameTestHelper h) {
        var machine = build(h, CENTRE, Direction.NORTH, false);
        var access = h.getLevel().registryAccess();
        var high = FluidForm.COMPRESSED_AIR.stack(20);
        machine.inlet().fill(air(30), FluidAction.EXECUTE);
        machine.outlet().fill(high, FluidAction.EXECUTE);
        var saved = machine.saveWithFullMetadata(access);
        saved.remove("Expand");
        saved.remove("LegacyInventory");
        machine.loadWithComponents(saved, access);
        var eye = eyePort(h, CENTRE, Direction.NORTH);
        var discharge = dischargePort(h, CENTRE, Direction.NORTH);
        h.assertTrue(eye.fill(air(1), FluidAction.SIMULATE) == 0 && discharge.fill(high, FluidAction.SIMULATE) == 0, "Unmarked contents must be recovered before a new direction");
        h.assertTrue(eye.drain(30, FluidAction.EXECUTE).getAmount() == 30, "The original eye inventory is recoverable");
        h.assertTrue(discharge.drain(20, FluidAction.EXECUTE).getAmount() == 20, "The original tangential inventory is recoverable");
        h.assertTrue(discharge.fill(air(1), FluidAction.EXECUTE) == 0, "Ambient gas cannot trigger reverse flow");
        h.assertTrue(discharge.fill(high, FluidAction.EXECUTE) == 20 && machine.expanding(), "High-pressure reverse feed selects expansion");
        machine.loadWithComponents(machine.saveWithFullMetadata(access), access);
        h.assertTrue(machine.expanding() && machine.outlet().getFluidAmount() == 20, "Expansion direction and inventory survive a reload");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void theOldTurbomachineIdLoadsAsTheCompressor(GameTestHelper h) {
        var level = h.getLevel();
        var access = level.registryAccess();
        var old = CreateKombinat.location("centrifugal_turbomachine");
        h.assertTrue(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(CreateKombinat.location("expansion_turbine")) == CEProcessBlocks.CENTRIFUGAL_COMPRESSOR.asItem(), "Retired turbine items resolve to the compressor");
        h.assertTrue(net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(CreateKombinat.location("expansion_turbine")) == CEProcessBlocks.CENTRIFUGAL_COMPRESSOR.get(), "Retired turbine blocks resolve to the compressor");
        h.assertTrue(net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(CreateKombinat.location("expansion_turbine_part")) == CETurbomachine.COMPRESSOR_PART.get(), "Retired turbine parts resolve to compressor parts");
        h.assertTrue(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(old) == CEProcessBlocks.CENTRIFUGAL_COMPRESSOR.asItem(), "The old item id resolves to the compressor item");
        BlockPos centre = h.absolutePos(CENTRE);
        var machine = build(h, CENTRE, Direction.NORTH, false);
        h.assertTrue(eyePort(h, CENTRE, Direction.NORTH).fill(air(1000), FluidAction.EXECUTE) == 1000, "The compressor takes gas");
        var saved = machine.saveWithFullMetadata(access);
        for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-1, -1, -1), centre.offset(1, 1, 1))) level.removeBlock(pos, false);

        var controller = new net.minecraft.nbt.CompoundTag();
        controller.putString("Name", old.toString());
        var properties = new net.minecraft.nbt.CompoundTag();
        properties.putString("facing", "north");
        controller.put("Properties", properties);
        var state = net.minecraft.nbt.NbtUtils.readBlockState(level.holderLookup(net.minecraft.core.registries.Registries.BLOCK), controller);
        h.assertTrue(state.is(CEProcessBlocks.CENTRIFUGAL_COMPRESSOR.get()), "A saved old controller state is the compressor");
        var part = new net.minecraft.nbt.CompoundTag();
        part.putString("Name", old + "_part");
        var partProperties = new net.minecraft.nbt.CompoundTag();
        partProperties.putString("facing", "north");
        partProperties.putString("x", "1");
        partProperties.putString("y", "1");
        partProperties.putString("z", "0");
        part.put("Properties", partProperties);
        var partState = net.minecraft.nbt.NbtUtils.readBlockState(level.holderLookup(net.minecraft.core.registries.Registries.BLOCK), part);
        h.assertTrue(partState.is(CETurbomachine.COMPRESSOR_PART.get()) && CentrifugalTurbomachinePartBlock.isLegacy(partState), "A saved old part cell is the compressor's, and in front of the centre layer");

        level.setBlock(centre, state, 3);
        CentrifugalTurbomachineBlock.placeParts(level, centre, state);
        for (int right = -1; right <= 1; right++) for (int up = -1; up <= 1; up++) for (int z = -1; z <= 1; z += 2)
            level.setBlock(CentrifugalTurbomachineBlock.cell(centre, Direction.NORTH, right, up).relative(Direction.SOUTH, z), CentrifugalTurbomachinePartBlock.cell(false, Direction.NORTH, right, up, z), 3);
        h.assertTrue(count(level, centre) == 9 + 18 && level.getBlockState(centre.north()).getBlock() instanceof CentrifugalTurbomachinePartBlock, "The old 3x3x3 cells are in the world");
        CentrifugalTurbomachineBlock.removeLegacy(level, centre, Direction.NORTH);
        h.assertTrue(count(level, centre) == 9 && level.getBlockState(centre.north()).isAir() && level.getBlockState(centre.south()).isAir(), "Loading removes the old cells in front of and behind the centre layer and keeps the new nine");
        var loaded = (CentrifugalTurbomachineBlockEntity) level.getBlockEntity(centre);
        loaded.loadWithComponents(saved, access);
        h.assertTrue(!loaded.expanding() && loaded.inlet().getFluidAmount() == 1000, "The old machine keeps its gas and compresses");
        h.assertTrue(eyePort(h, CENTRE, Direction.NORTH) != null && dischargePort(h, CENTRE, Direction.NORTH) != null, "Its eye and discharge are ports");
        h.succeed();
    }
}
