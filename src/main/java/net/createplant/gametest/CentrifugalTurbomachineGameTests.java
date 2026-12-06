package net.createplant.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.createplant.CreatePlant;
import net.createplant.block.CentrifugalTurbomachineBlock;
import net.createplant.block.CentrifugalTurbomachinePartBlock;
import net.createplant.block.entity.CentrifugalTurbomachineBlockEntity;
import net.createplant.registry.CEFluids;
import net.createplant.registry.CEProcessBlocks;
import net.createplant.registry.CETurbomachine;
import net.createplant.thermal.FluidForm;
import net.createplant.thermal.FluidState;
import net.createplant.thermal.FluidThermal;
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

@GameTestHolder(CreatePlant.MOD_ID) @PrefixGameTestTemplate(false)
public class CentrifugalTurbomachineGameTests {
    private static final BlockPos CENTRE = new BlockPos(10, 3, 10);  // the template floor is at y 1, so the bottom layer is y 2

    private static FluidStack air(int amount) { return FluidThermal.at(new FluidStack(CEFluids.AIR_GAS.get(), amount), 300); }

    private static BlockPos cell(GameTestHelper h, BlockPos centre, Direction facing, int right, int up, int z) {
        return CentrifugalTurbomachineBlock.cell(h.absolutePos(centre), facing, right, up, z);
    }

    private static CentrifugalTurbomachineBlockEntity build(GameTestHelper h, BlockPos centre, Direction facing) {
        CentrifugalTurbomachineBlock.place(h.getLevel(), h.absolutePos(centre), facing);
        return (CentrifugalTurbomachineBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(centre));
    }

    /** A Create shaft on the outer face of the eye and a creative motor behind it; eye 0 is the front one, 1 the back one. */
    private static void drive(GameTestHelper h, BlockPos centre, Direction facing, int eye, int rpm) {
        var level = h.getLevel();
        Direction out = eye == 0 ? facing : facing.getOpposite();
        int z = eye == 0 ? -2 : 2;
        level.setBlock(cell(h, centre, facing, 0, 0, z), AllBlocks.SHAFT.getDefaultState().setValue(RotatedPillarKineticBlock.AXIS, facing.getAxis()), 3);
        BlockPos motor = cell(h, centre, facing, 0, 0, eye == 0 ? -3 : 3);
        level.setBlock(motor, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(DirectionalKineticBlock.FACING, out.getOpposite()), 3);
        ((CreativeMotorBlockEntity) level.getBlockEntity(motor)).generatedSpeed.setValue(rpm);
    }

    private static net.neoforged.neoforge.fluids.capability.IFluidHandler eyePort(GameTestHelper h, BlockPos centre, Direction facing, int eye) {
        int z = eye == 0 ? -1 : 1;
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, cell(h, centre, facing, 0, 0, z), eye == 0 ? facing : facing.getOpposite());
    }

    /** A machine with the drive on one eye and 1000 mB of air fed to the other one. */
    private static CentrifugalTurbomachineBlockEntity scenario(GameTestHelper h, BlockPos centre, Direction facing, int driveEye, int rpm) {
        var machine = build(h, centre, facing);
        drive(h, centre, facing, driveEye, rpm);
        var inlet = eyePort(h, centre, facing, 1 - driveEye);
        h.assertTrue(inlet != null && inlet.fill(air(1000), FluidAction.EXECUTE) == 1000, "The eye without a shaft takes gas from a pipe");
        return machine;
    }

    private static void assertCompressed(GameTestHelper h, BlockPos centre, Direction facing, int driveEye, CentrifugalTurbomachineBlockEntity machine) {
        var outlet = machine.outlet();
        h.assertTrue(FluidForm.COMPRESSED_AIR.matches(outlet.getFluid()) && !outlet.isEmpty(), "Compressed air appears in the outlet: " + machine.status());
        h.assertTrue(Math.abs(outlet.kelvin() - net.createplant.thermal.FluidState.kelvin(air(1))) < .5, "The compressed air keeps the inlet temperature: " + outlet.kelvin());
        h.assertTrue(machine.inlet().getFluidAmount() + outlet.getFluidAmount() == 1000, "No gas is lost to compression");
        var drive = (com.simibubi.create.content.kinetics.base.KineticBlockEntity) h.getLevel().getBlockEntity(cell(h, centre, facing, 0, 0, driveEye == 0 ? -1 : 1));
        h.assertTrue(machine.status().equals("running") || machine.work() == 0, "The machine reports its state: " + machine.status());
        h.assertTrue(drive.calculateStressApplied() >= 0, "The drive eye carries the load");
        for (int z : new int[] {-1, 1}) {
            var port = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, cell(h, centre, facing, 1, 1, z), Direction.UP);
            h.assertTrue(port != null && port.fill(air(10), FluidAction.SIMULATE) == 0 && port.drain(1, FluidAction.SIMULATE).getAmount() == 1, "Both discharge cells give the compressed gas upward");
            h.assertTrue(h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, cell(h, centre, facing, 1, 1, z), Direction.EAST) == null, "Only their top face is a port");
        }
        var eye = eyePort(h, centre, facing, driveEye);
        h.assertTrue(eye != null && eye.fill(air(10), FluidAction.SIMULATE) == 0, "The turning eye takes no gas");
    }

    @GameTest(template = "test_fractionation")
    public static void placingBuildsTwentySevenCellsAndBreakingOneRemovesAll(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setYRot(0);
        player.setPos(h.absolutePos(new BlockPos(28, 2, 28)).getCenter());
        BlockPos centre = h.absolutePos(CENTRE);
        BlockPos floor = centre.below(2);
        var stack = CEProcessBlocks.CENTRIFUGAL_TURBOMACHINE.toStack();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(floor.above().getCenter(), Direction.UP, floor, false));
        level.setBlock(centre.above().east(), Blocks.STONE.defaultBlockState(), 3);
        stack.useOn(hit);
        h.assertTrue(level.getBlockState(centre).isAir(), "One occupied cell stops the placement");
        level.setBlock(centre.above().east(), Blocks.AIR.defaultBlockState(), 3);
        stack.useOn(hit);
        h.assertTrue(level.getBlockState(centre).is(CEProcessBlocks.CENTRIFUGAL_TURBOMACHINE.get())
            && level.getBlockState(centre).getValue(CentrifugalTurbomachineBlock.FACING) == Direction.NORTH, "The clicked block is the bottom middle, so the controller is one higher");
        h.assertTrue(count(level, centre) == 27, "The machine fills 27 cells");
        h.assertTrue(player.getItemInHand(InteractionHand.MAIN_HAND).isEmpty(), "Placing uses one item");

        level.destroyBlock(cell(h, CENTRE, Direction.NORTH, 1, 1, 1), false);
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
            if (level.getBlockState(pos).is(CETurbomachine.PART.get()) || level.getBlockState(pos).is(CEProcessBlocks.CENTRIFUGAL_TURBOMACHINE.get())) cells++;
        return cells;
    }

    private static int items(GameTestHelper h, BlockPos centre) {
        int total = 0;
        for (var item : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(centre).inflate(4)))
            if (item.getItem().is(CEProcessBlocks.CENTRIFUGAL_TURBOMACHINE.asItem())) total += item.getItem().getCount();
        return total;
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void compressedAirLeavesTheOutletAtTheInletTemperature(GameTestHelper h) {
        var machine = scenario(h, CENTRE, Direction.NORTH, 1, 128);
        h.runAfterDelay(40, () -> {
            assertCompressed(h, CENTRE, Direction.NORTH, 1, machine);
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void belowSixteenRpmNothingHappens(GameTestHelper h) {
        var machine = scenario(h, CENTRE, Direction.NORTH, 1, 8);
        h.runAfterDelay(40, () -> {
            h.assertTrue(machine.outlet().isEmpty() && machine.inlet().getFluidAmount() == 1000, "Slow rotation does not compress");
            h.assertTrue(machine.status().equals("speed") && machine.flow() == 0, "It reports the missing speed: " + machine.status());
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void theMirroredMachineDrivesFromTheFrontEye(GameTestHelper h) {
        var machine = scenario(h, CENTRE, Direction.NORTH, 0, 128);
        h.runAfterDelay(40, () -> {
            assertCompressed(h, CENTRE, Direction.NORTH, 0, machine);
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void otherFacingsWorkInBothDirections(GameTestHelper h) {
        BlockPos east = new BlockPos(8, 3, 16), west = new BlockPos(22, 3, 16), south = new BlockPos(16, 3, 6);
        var a = scenario(h, east, Direction.EAST, 1, 128);
        var b = scenario(h, west, Direction.WEST, 0, 128);
        var c = scenario(h, south, Direction.SOUTH, 1, 128);
        h.runAfterDelay(40, () -> {
            assertCompressed(h, east, Direction.EAST, 1, a);
            assertCompressed(h, west, Direction.WEST, 0, b);
            assertCompressed(h, south, Direction.SOUTH, 1, c);
            h.succeed();
        });
    }

    /** A machine with the drive on one eye and 1000 mB of compressed air fed to a discharge. */
    private static CentrifugalTurbomachineBlockEntity expander(GameTestHelper h, BlockPos centre, Direction facing, int driveEye, int rpm) {
        var machine = build(h, centre, facing);
        drive(h, centre, facing, driveEye, rpm);
        var discharge = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, cell(h, centre, facing, 1, 1, 1), Direction.UP);
        h.assertTrue(discharge != null && discharge.fill(FluidThermal.at(FluidForm.COMPRESSED_AIR.stack(1000), 300), FluidAction.EXECUTE) == 1000, "A discharge takes compressed gas");
        return machine;
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void compressedAirFedToADischargeExpandsAndCools(GameTestHelper h) {
        var machine = expander(h, CENTRE, Direction.NORTH, 1, 128);
        h.runAfterDelay(40, () -> {
            var eye = machine.inlet();
            double ideal = 300 - .8 * 300 * (1 - Math.pow(8, -1 / 3.5));
            h.assertTrue(machine.expanding(), "Gas entering a discharge makes it an expansion turbine");
            h.assertTrue(net.createplant.thermal.Compression.isAir(eye.getFluid()) && !eye.isEmpty(), "Air leaves at the free eye one grade lower: " + machine.status());
            h.assertTrue(Math.abs(FluidState.pascal(eye.getFluid()) * 8 - FluidState.pascal(FluidForm.COMPRESSED_AIR.stack(1))) < 1, "One pressure step down: " + FluidState.pascal(eye.getFluid()));
            h.assertTrue(eye.getFluidAmount() + machine.outlet().getFluidAmount() == 1000, "No gas is lost to expansion");
            h.assertTrue(Math.abs(eye.kelvin() - ideal) < 6 && eye.kelvin() < 250, "The gas leaves near the isentropic " + ideal + " K (adiabatic exponent 1.4): " + eye.kelvin());
            var free = eyePort(h, CENTRE, Direction.NORTH, 0);
            h.assertTrue(free != null && free.drain(1, FluidAction.SIMULATE).getAmount() == 1, "The free eye gives the expanded gas");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void expandingGasReturnsShaftPowerToTheNetwork(GameTestHelper h) {
        var machine = expander(h, CENTRE, Direction.NORTH, 1, 128);
        h.runAfterDelay(6, () -> {
            var drive = (com.simibubi.create.content.kinetics.base.KineticBlockEntity) h.getLevel().getBlockEntity(cell(h, CENTRE, Direction.NORTH, 0, 0, 1));
            h.assertTrue(machine.work() > 0 && machine.status().equals("expanding"), "It expands: " + machine.status());
            h.assertTrue(drive.calculateStressApplied() < 0, "The drive eye has a negative stress impact: " + drive.calculateStressApplied());
            h.assertTrue(drive.hasNetwork() && drive.getOrCreateNetwork().getActualStressOf(drive) < 0, "The network counts the recovered power");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void aModeSwitchWaitsUntilTheOutputIsEmpty(GameTestHelper h) {
        var compressor = scenario(h, CENTRE, Direction.NORTH, 1, 128);
        var other = new BlockPos(22, 3, 16);
        var turbine = expander(h, other, Direction.WEST, 0, 128);
        h.runAfterDelay(40, () -> {
            var discharge = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, cell(h, CENTRE, Direction.NORTH, 1, 1, 1), Direction.UP);
            var compressed = FluidThermal.at(FluidForm.COMPRESSED_AIR.stack(10), 300);
            h.assertTrue(!compressor.expanding() && !compressor.outlet().isEmpty(), "The compressor holds product");
            h.assertTrue(discharge.fill(compressed, FluidAction.SIMULATE) == 0 && discharge.fill(compressed, FluidAction.EXECUTE) == 0 && !compressor.expanding(), "A discharge fill is refused while the compressed product is present");
            discharge.drain(1000, FluidAction.EXECUTE);
            h.assertTrue(discharge.fill(compressed, FluidAction.EXECUTE) == 10 && compressor.expanding(), "It switches to expansion once the product is gone");

            var free = eyePort(h, other, Direction.WEST, 1);
            var turning = eyePort(h, other, Direction.WEST, 0);
            h.assertTrue(turbine.expanding() && !turbine.inlet().isEmpty(), "The expander holds product");
            h.assertTrue(free.fill(air(10), FluidAction.SIMULATE) == 0 && free.fill(air(10), FluidAction.EXECUTE) == 0 && turbine.expanding(), "An eye fill is refused while the expanded product is present");
            h.assertTrue(turning.fill(air(10), FluidAction.SIMULATE) == 0 && turning.drain(1, FluidAction.SIMULATE).isEmpty(), "The turning eye refuses gas in both modes");
            h.assertTrue(!free.drain(1000, FluidAction.EXECUTE).isEmpty(), "The product can be drained");
            h.assertTrue(free.fill(air(10), FluidAction.EXECUTE) == 10 && !turbine.expanding(), "It switches back to compression once the product is gone");
            h.succeed();
        });
    }
}
