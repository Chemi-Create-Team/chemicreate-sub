package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.api.fluid.FluidStates;
import net.createkombinat.api.fluid.PhaseState;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID)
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
        h.assertTrue(FluidStates.preset("no_such_preset") == null && FluidStates.liquidOf(Fluids.WATER) == null && FluidStates.liquidOf(FluidStates.preset("liquid_nitrogen").fluid()).name().equals("liquid_nitrogen"), "Presets are found by name and by liquefiable gas");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void theFluidStatesFacadeRegistersThermalAndTransportProperties(GameTestHelper h) {
        // minecraft:empty is never carried as a real fluid, so registering it leaves the global tables unchanged for every real one.
        var spare = Fluids.EMPTY;
        FluidStates.registerThermal(spare, 300, 0.8, 2100);
        boolean twice = false;
        try {
            FluidStates.registerThermal(spare, 300, 0.8, 2100);
        } catch (IllegalStateException expected) {
            twice = true;
        }
        h.assertTrue(twice, "registerThermal reaches FluidThermal, which rejects a second registration");
        FluidStates.registerTransport(Fluids.EMPTY, FluidStates.Corrosion.NONE, false);
        var p = net.createkombinat.transport.FluidHazards.nominal(Fluids.EMPTY);
        h.assertTrue(p.kelvin() == 293.15 && p.pascal() == 101325 && p.corrosion() == net.createkombinat.transport.FluidHazards.Corrosion.NONE && !p.gas(), "registerTransport stores ambient kelvin and pascal: " + p);
        for (var c : FluidStates.Corrosion.values()) {
            h.assertTrue(net.createkombinat.transport.FluidHazards.Corrosion.valueOf(c.name()) != null, "Corrosion mirrors FluidHazards: " + c);
        }
        h.succeed();
    }
}
