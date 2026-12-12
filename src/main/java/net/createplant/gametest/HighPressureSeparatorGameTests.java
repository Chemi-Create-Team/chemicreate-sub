package net.createplant.gametest;

import net.createplant.CreatePlant;
import net.createplant.block.GasTankContainerBlock;
import net.createplant.registry.CETransport;
import net.createplant.thermal.FluidState;
import net.createplant.thermal.TwoPhase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

@GameTestHolder(CreatePlant.MOD_ID) @PrefixGameTestTemplate(false)
public class HighPressureSeparatorGameTests {
    private static BlockPos lay(GameTestHelper h, int width, int length, Direction.Axis axis) {
        var first = new BlockPos(2, 2, 2);
        var state = CETransport.HIGH_PRESSURE_SEPARATOR.get().defaultBlockState().setValue(GasTankContainerBlock.RUN_AXIS, axis);
        for (int i = 0; i < length; i++) for (int p = 0; p < width; p++) for (int q = 0; q < width; q++)
            h.setBlock(axis == Direction.Axis.Y ? first.offset(p, i, q) : first.offset(i, p, q), state);
        return first;
    }

    @GameTest(template = "test_fractionation")
    public static void theSeparatorSplitsTheReactorsWetStreamIntoWaterAndSteam(GameTestHelper h) {
        var first = lay(h, 1, 2, Direction.Axis.X);
        var level = h.getLevel();
        var at = h.absolutePos(first);
        var inlet = level.getCapability(Capabilities.FluidHandler.BLOCK, at, Direction.NORTH);
        var gas = level.getCapability(Capabilities.FluidHandler.BLOCK, at, Direction.UP);
        var liquid = level.getCapability(Capabilities.FluidHandler.BLOCK, at, Direction.DOWN);
        h.assertTrue(inlet != null && gas != null && liquid != null, "A finished separator exposes a side inlet, a top outlet and a bottom outlet");
        var wet = TwoPhaseGameTests.wetStream(1000, .5);
        h.assertTrue(TwoPhase.is(wet) && inlet.fill(wet, SIMULATE) == 1000 && gas.getFluidInTank(0).isEmpty() && liquid.getFluidInTank(0).isEmpty(),
            "The inlet previews the whole wet parcel without storing it");
        h.assertTrue(inlet.fill(wet, EXECUTE) == 1000, "The inlet takes the whole parcel");
        h.assertTrue(gas.getFluidInTank(0).getAmount() > 0 && liquid.getFluidInTank(0).getAmount() > 0, "Both buffers hold their phase after the split: gas=" + gas.getFluidInTank(0) + " liquid=" + liquid.getFluidInTank(0));
        var steam = gas.drain(Integer.MAX_VALUE, EXECUTE);
        var water = liquid.drain(2000, EXECUTE);
        h.assertTrue(steam.getAmount() > 0 && FluidState.gas(steam) && !TwoPhase.is(steam) && water.getAmount() > 0 && !FluidState.gas(water) && !TwoPhase.is(water)
            && steam.getAmount() / net.createplant.thermal.Steam.ratio() + water.getAmount() == 1000 && steam.getAmount() % net.createplant.thermal.Steam.ratio() == 0, "Steam leaves the top and water the bottom, the steam of each mB of the parcel that boiled: " + steam + " " + water);
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void anUprightSeparatorLetsSteamOutOfItsTopLayer(GameTestHelper h) {
        var first = lay(h, 2, 3, Direction.Axis.Y);
        h.runAfterDelay(2, () -> {
            var level = h.getLevel();
            h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(first.above(2)), Direction.UP) != null, "The top layer of an upright 2 x 2 x 3 has the steam outlet");
            h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(first.above()), Direction.UP) == null, "A middle layer has none");
            h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(first), Direction.DOWN) != null, "The bottom layer has the water outlet");
            h.succeed();
        });
    }
}
