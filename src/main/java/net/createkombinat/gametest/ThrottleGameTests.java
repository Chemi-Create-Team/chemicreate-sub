package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.PressureValveBlock;
import net.createkombinat.block.entity.PressureValveBlockEntity;
import net.createkombinat.registry.*;
import net.createkombinat.thermal.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public final class ThrottleGameTests {
    @GameTest(template = "test_petrochemical")
    public static void joulesThomsonDropMatchesRealGases(GameTestHelper h) {
        var air = new FluidStack(CEFluids.AIR_GAS.get(), 1000);
        double high = 300 - Throttle.outletKelvin(air, 300, 20e6, 0.1e6), low = 300 - Throttle.outletKelvin(air, 300, 0.8e6, 0.1e6);
        var nitrogen = new FluidStack(CEFluids.NITROGEN_GAS.get(), 1000);
        double n2 = 300 - Throttle.outletKelvin(nitrogen, 300, 20e6, 0.1e6);
        System.out.println("THROTTLE air20MPa=" + high + " air0.8MPa=" + low + " n2=" + n2);
        h.assertTrue(high > 25 && high < 50, "Air 20 MPa drop " + high);
        h.assertTrue(low > 1.2 && low < 2.5, "Air 0.8 MPa drop " + low);
        h.assertTrue(n2 > 25 && n2 < 50, "Nitrogen 20 MPa drop " + n2);
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void coldAirFlashesPartlyToLiquid(GameTestHelper h) {
        var air = new FluidStack(CEFluids.AIR_GAS.get(), 1000);
        double t = Throttle.outletKelvin(air, 120, 4e6, 0.15e6);
        var out = Throttle.flash(air, t, 0.15e6, 1000);
        double liquid = 1 - Throttle.quality(out);
        System.out.println("THROTTLE flash T=" + t + " out=" + FluidState.kelvin(out) + " liquid=" + liquid);
        h.assertTrue(TwoPhase.is(out) && out.getAmount() == 1000, "Two-phase stream keeps its amount");
        h.assertTrue(Math.abs(FluidState.kelvin(out) - 80) < 6, "Leaves near boiling: " + FluidState.kelvin(out));
        h.assertTrue(liquid > 0.05 && liquid < 0.6, "Liquid share " + liquid);
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void reducingValveCoolsAir(GameTestHelper h) {
        var at = new BlockPos(2, 2, 2);
        h.setBlock(at, CEPressure.REDUCER.get().defaultBlockState().setValue(PressureValveBlock.FACING, Direction.EAST).setValue(PressureValveBlock.AXIS, Direction.Axis.X));
        var valve = (PressureValveBlockEntity) h.getBlockEntity(at);
        valve.setTargetKPa(800);
        var feed = FluidState.with(new FluidStack(CEFluids.AIR_GAS.get(), 1000), 300, 6.4e6);
        h.assertTrue(valve.port(Direction.WEST).fill(feed, EXECUTE) > 0, "Valve takes the air");
        valve.tick();
        var out = valve.port(Direction.EAST).drain(4000, SIMULATE);
        System.out.println("THROTTLE valve out=" + out + " K=" + FluidState.kelvin(out) + " Pa=" + FluidState.pascal(out));
        h.assertTrue(!out.isEmpty() && FluidState.kelvin(out) < 299, "Outlet colder than inlet: " + FluidState.kelvin(out));
        h.succeed();
    }
}
