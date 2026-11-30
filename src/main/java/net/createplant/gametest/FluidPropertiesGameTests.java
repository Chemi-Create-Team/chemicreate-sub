package net.createplant.gametest;

import net.createplant.CreatePlant;
import net.createplant.thermal.FluidThermal;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;

/** The fluid_properties data map overrides the fallback; fluids without an entry keep today's numbers. */
@GameTestHolder(CreatePlant.MOD_ID) @PrefixGameTestTemplate(false)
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
}
