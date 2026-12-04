package net.createplant.gametest;

import net.createplant.CreatePlant;
import net.createplant.api.fluid.FluidStates;
import net.createplant.api.fluid.PhaseState;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreatePlant.MOD_ID)
@PrefixGameTestTemplate(false)
public class FluidStatesGameTests {
    @GameTest(template = "test_fractionation")
    public static void theFluidStatesFacadeRoundTripsStateAndPresets(GameTestHelper h) {
        var water = new FluidStack(Fluids.WATER, 1000);
        var hot = FluidStates.with(water, 360, 2e5);
        h.assertTrue(Math.abs(FluidStates.kelvin(hot) - 360) < 0.01 && Math.abs(FluidStates.pascal(hot) - 2e5) < 1, "with() gives the stack its state: " + FluidStates.kelvin(hot) + " K, " + FluidStates.pascal(hot) + " Pa");
        h.assertTrue(FluidStates.phase(hot) == PhaseState.LIQUID && !FluidStates.gas(hot) && FluidStates.gas(FluidStates.with(water, 500, 101325)) && FluidStates.phase(FluidStates.with(water, 500, 101325)) == PhaseState.GAS, "Water is liquid at 360 K and 2 bar and gas at 500 K and 1 atm");
        var warm = FluidStates.preset("warm_water");
        h.assertTrue(warm != null && warm.name().equals("warm_water") && warm.matches(warm.stack(1000)) && Math.abs(FluidStates.kelvin(warm.stack(1)) - warm.kelvin()) < 0.01, "warm_water matches its own stack");
        h.assertTrue(FluidStates.preset("no_such_preset") == null && FluidStates.liquidOf(Fluids.WATER) == null && FluidStates.liquidOf(FluidStates.preset("liquid_helium").fluid()).name().equals("liquid_helium"), "Presets are found by name and by liquefiable gas");
        h.succeed();
    }
}
