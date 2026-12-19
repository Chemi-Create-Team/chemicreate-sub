package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.FluidThermal;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;

/** The fluid_properties data map overrides the fallback; fluids without an entry keep today's numbers. */
@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public final class FluidPropertiesGameTests {
    @GameTest(template = "test_empty")
    public static void dataMapEntryOverridesFallback(GameTestHelper h) {
        var honey = BuiltInRegistries.FLUID.get(ResourceLocation.parse("create:honey"));
        var p = FluidThermal.properties(new FluidStack(honey, 1000));
        h.assertTrue(p.kilogramsPerLitre() == 1.42 && p.joulesPerKilogramKelvin() == 2400, "honey comes from the data map: " + p);
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void fluidWithoutEntryKeepsOldValues(GameTestHelper h) {
        var water = FluidThermal.properties(new FluidStack(Fluids.WATER, 1000));
        h.assertTrue(water.kilogramsPerLitre() == 1 && water.joulesPerKilogramKelvin() == 4180, "water " + water);
        var lava = FluidThermal.properties(new FluidStack(Fluids.LAVA, 1000));
        h.assertTrue(lava.kilogramsPerLitre() == 3 && lava.joulesPerKilogramKelvin() == 1000, "lava " + lava);
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void gasesUseTheirRealSpecificHeat(GameTestHelper h) {
        double nitrogen = FluidThermal.properties(new FluidStack(CEFluids.NITROGEN_GAS.get(), 1000)).joulesPerKilogramKelvin();
        h.assertTrue(nitrogen == 1040, "nitrogen " + nitrogen);
        double argon = FluidThermal.properties(new FluidStack(CEFluids.ARGON_GAS.get(), 1000)).joulesPerKilogramKelvin();
        h.assertTrue(argon == 520, "argon had no row and used 1000: " + argon);
        var steam = FluidState.with(new FluidStack(Fluids.WATER, 1000), 400, FluidState.ATMOSPHERIC_PA);
        h.assertTrue(FluidState.gas(steam), "water at 400 K and 1 atm is steam");
        double vapour = FluidThermal.properties(steam).joulesPerKilogramKelvin();
        h.assertTrue(vapour == 2080, "water vapour " + vapour);
        h.assertTrue(FluidThermal.properties(new FluidStack(Fluids.WATER, 1000)).joulesPerKilogramKelvin() == 4180, "liquid water keeps 4180");
        h.succeed();
    }
}
