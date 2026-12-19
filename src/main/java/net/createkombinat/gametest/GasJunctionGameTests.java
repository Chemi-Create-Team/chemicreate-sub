package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.createkombinat.CreateKombinat;
import net.createkombinat.mixture.MixtureHelper;
import net.createkombinat.registry.CEChlorAlkali;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CEPetroFluids;
import net.createkombinat.registry.CETransport;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.transport.ContainmentWear;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** Two pumps feed a copper pipe tee from its west and east branches; the pipe out of the tee takes what they supply. A pump's pressure runs up to its range into every branch of the tee, so the pumps stand within three pipes of it: each branch ends in the other's pump and nothing is pushed back. */
@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GasJunctionGameTests {
    private GasJunctionGameTests() { }

    /** The two source tanks, and the pipe that leaves the tee. */
    record Tee(FluidTank west, FluidTank east, int westStart, int eastStart, BlockPos out) { }

    static int amountOf(FluidStack stack, Fluid fluid) {
        return stack.isEmpty() ? 0 : MixtureHelper.extractContents(stack).amounts().getOrDefault(BuiltInRegistries.FLUID.getKey(fluid), 0);
    }

    static FluidStack gas(Fluid fluid, int amount) {
        return FluidState.with(new FluidStack(fluid, amount), 293.15, FluidState.ATMOSPHERIC_PA);
    }

    /** Fills a gas tank with {@code gas} to {@code pascal}: a tank reads its pressure from its content, so the amount is corrected until it holds. */
    private static void charge(FluidTank tank, FluidStack gas, double pascal) {
        int amount = 4000;
        for (int i = 0; i < 4; i++) {
            tank.drain(Integer.MAX_VALUE, EXECUTE);
            tank.fill(gas.copyWithAmount(amount), EXECUTE);
            amount = (int) Math.max(1, Math.round(amount * pascal / FluidState.pascal(tank.getFluid())));
        }
        tank.drain(Integer.MAX_VALUE, EXECUTE);
        tank.fill(gas.copyWithAmount(amount), EXECUTE);
    }

    private static FluidTank tank(GameTestHelper h, BlockPos at, boolean gas) {
        h.setBlock(at, gas ? CETransport.IRON_TANK.get().defaultBlockState() : AllBlocks.FLUID_TANK.get().defaultBlockState());
        return ((FluidTankBlockEntity) h.getBlockEntity(at)).getControllerBE().getTankInventory();
    }

    private static BlockState pipe(boolean stainless, Direction... open) {
        var state = stainless ? CETransport.STAINLESS_ENCASED_PIPE.get().defaultBlockState() : AllBlocks.FLUID_PIPE.get().defaultBlockState();
        for (Direction side : Direction.values()) state = state.setValue(FluidPipeBlock.PROPERTY_BY_DIRECTION.get(side), java.util.List.of(open).contains(side));
        return state;
    }

    /** A pump three cells from the tee on {@code side}, pushing toward it, driven at {@code rpm}. */
    private static void pump(GameTestHelper h, BlockPos tee, Direction side, int rpm, boolean stainless) {
        var pump = tee.relative(side, 3);
        h.setBlock(tee.relative(side), pipe(stainless, side, side.getOpposite()));
        h.setBlock(tee.relative(side, 2), pipe(stainless, side, side.getOpposite()));
        h.setBlock(pump, (stainless ? BuiltInRegistries.BLOCK.get(CreateKombinat.location("stainless_steel_pump")) : AllBlocks.MECHANICAL_PUMP.get()).defaultBlockState().setValue(BlockStateProperties.FACING, side.getOpposite()));
        h.setBlock(pump.north(), AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        h.setBlock(pump.north().relative(side), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, side.getOpposite()));
        ((CreativeMotorBlockEntity) h.getBlockEntity(pump.north().relative(side))).generatedSpeed.setValue(rpm);
    }

    /** A tee at {@code tee} with its west and east tanks holding {@code west} and {@code east} (gas at {@code westPa} and {@code eastPa}), pumps at {@code westRpm} and {@code eastRpm}, the pipe leaving toward {@code out}, and nothing at the end of it. */
    static Tee build(GameTestHelper h, BlockPos tee, Direction out, FluidStack west, double westPa, int westRpm, FluidStack east, double eastPa, int eastRpm) {
        return build(h, tee, out, west, westPa, westRpm, east, eastPa, eastRpm, false);
    }

    /** The same with stainless steel pumps and encased pipes, as the plants lay them, when {@code stainless}. */
    static Tee build(GameTestHelper h, BlockPos tee, Direction out, FluidStack west, double westPa, int westRpm, FluidStack east, double eastPa, int eastRpm, boolean stainless) {
        var westTank = tank(h, tee.west(4), FluidState.gas(west));
        var eastTank = tank(h, tee.east(4), FluidState.gas(east));
        if (FluidState.gas(west)) charge(westTank, west, westPa); else westTank.fill(west, EXECUTE);
        if (FluidState.gas(east)) charge(eastTank, east, eastPa); else eastTank.fill(east, EXECUTE);
        h.setBlock(tee, pipe(stainless, Direction.WEST, Direction.EAST, out));
        pump(h, tee, Direction.WEST, westRpm, stainless);
        pump(h, tee, Direction.EAST, eastRpm, stainless);
        h.setBlock(tee.relative(out), pipe(stainless, out, out.getOpposite()));
        return new Tee(westTank, eastTank, westTank.getFluidAmount(), eastTank.getFluidAmount(), tee.relative(out));
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 400)
    public static void nitrogenAndHydrogenMeetAtATeeAndArriveAsOneMixtureInTheSuppliedRatio(GameTestHelper h) {
        var tee = new BlockPos(10, 3, 6);
        var rig = build(h, tee, Direction.NORTH, gas(CEFluids.NITROGEN_GAS.get(), 1), 101325, 4, gas(CEFluids.HYDROGEN_GAS.get(), 1), 101325, 12);
        var target = tank(h, tee.north(2), true);
        int[] from = new int[4];
        // Each gas reaches the tee at its own pace, so the ratio is read once both flow: between two later moments.
        h.runAfterDelay(150, () -> {
            var arrived = target.getFluid();
            from[0] = amountOf(arrived, CEFluids.NITROGEN_GAS.get());
            from[1] = amountOf(arrived, CEFluids.HYDROGEN_GAS.get());
            from[2] = rig.westStart() - rig.west().getFluidAmount();
            from[3] = rig.eastStart() - rig.east().getFluidAmount();
            h.assertTrue(MixtureHelper.isMixture(arrived) && MixtureHelper.gas(arrived), "The tank holds one gas mixture: " + arrived);
        });
        h.runAfterDelay(300, () -> {
            var arrived = target.getFluid();
            int n2 = amountOf(arrived, CEFluids.NITROGEN_GAS.get()), h2 = amountOf(arrived, CEFluids.HYDROGEN_GAS.get());
            int lostN2 = rig.westStart() - rig.west().getFluidAmount(), lostH2 = rig.eastStart() - rig.east().getFluidAmount();
            h.assertTrue(n2 == lostN2 && h2 == lostH2 && n2 > 0 && h2 > 0, "What left the sources is what arrived: " + n2 + "/" + lostN2 + " N2, " + h2 + "/" + lostH2 + " H2");
            double ratio = (h2 - from[1]) / (double) (n2 - from[0]);
            h.assertTrue(n2 - from[0] > 50 && Math.abs(ratio - 3) < .6, "While both flow the mixture is in the ratio the 4 and 12 rpm pumps supply, though the faster pump pushes against the slower: " + (n2 - from[0]) + " N2, " + (h2 - from[1]) + " H2");
            // The flow in the pipe past the tee shows the same shares, not half and half.
            var inPipe = net.createkombinat.transport.PipeMaterial.contents(h.getBlockEntity(tee.north()));
            double shown = amountOf(inPipe, CEFluids.HYDROGEN_GAS.get()) / (double) Math.max(1, amountOf(inPipe, CEFluids.NITROGEN_GAS.get()));
            h.assertTrue(MixtureHelper.isMixture(inPipe) && Math.abs(shown - ratio) < .6, "The pipe past the tee carries the gases in the ratio they flow, " + ratio + ": " + inPipe + " " + MixtureHelper.extractContents(inPipe).amounts());
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 400)
    public static void aTankRightAtAStainlessTeeTakesTheMixtureToo(GameTestHelper h) {
        var tee = new BlockPos(10, 3, 6);
        var rig = build(h, tee, Direction.NORTH, gas(CEFluids.NITROGEN_GAS.get(), 1), 101325, 4, gas(CEFluids.HYDROGEN_GAS.get(), 1), 101325, 12, true);
        var target = tank(h, rig.out(), true);
        h.runAfterDelay(250, () -> {
            var arrived = target.getFluid();
            h.assertTrue(MixtureHelper.isMixture(arrived) && amountOf(arrived, CEFluids.NITROGEN_GAS.get()) > 0 && amountOf(arrived, CEFluids.HYDROGEN_GAS.get()) > 0, "The tank next to the stainless tee holds both gases: " + arrived);
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 200)
    public static void aTeeStillKeepsLiquidsApartAndGasFromLiquid(GameTestHelper h) {
        var water = new FluidStack(Fluids.WATER, 4000);
        var oil = new FluidStack(CEPetroFluids.CRUDE_OIL.get(), 4000);
        var liquids = build(h, new BlockPos(10, 3, 6), Direction.NORTH, water, 0, 16, oil, 0, 16);
        var liquidTarget = tank(h, new BlockPos(10, 3, 4), false);
        var mixed = build(h, new BlockPos(10, 3, 16), Direction.NORTH, gas(CEFluids.NITROGEN_GAS.get(), 1), 101325, 16, water, 0, 16);
        var mixedTarget = tank(h, new BlockPos(10, 3, 14), false);
        h.runAfterDelay(120, () -> {
            for (var target : new FluidTank[] {liquidTarget, mixedTarget}) {
                var arrived = target.getFluid();
                h.assertTrue(!MixtureHelper.isMixture(arrived), "Nothing is mixed at the tee: " + arrived);
            }
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 300)
    public static void aCorrosiveGasJoiningAtATeeStillWearsTheCopperPipeBeyondIt(GameTestHelper h) {
        var tee = new BlockPos(10, 3, 6);
        var rig = build(h, tee, Direction.NORTH, gas(CEFluids.NITROGEN_GAS.get(), 1), 101325, 16, gas(CEChlorAlkali.CHLORINE.get(), 1), 101325, 16);
        var target = tank(h, tee.north(2), true);
        h.succeedWhen(() -> {
            var wear = BlockEntityBehaviour.get(h.getBlockEntity(rig.out()), ContainmentWear.TYPE);
            var arrived = target.getFluid();
            h.assertTrue(wear != null && wear.wear() > 0, "The pipe after the tee is worn by the chlorine in the mixture: " + (wear == null ? "no wear" : wear.wear()) + " " + arrived);
            h.assertTrue(amountOf(arrived, CEChlorAlkali.CHLORINE.get()) > 0 && amountOf(arrived, CEFluids.NITROGEN_GAS.get()) > 0, "Both gases arrive: " + arrived);
        });
    }
}
