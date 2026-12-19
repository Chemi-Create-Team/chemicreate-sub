package net.createkombinat.gametest;

import java.util.Map;
import net.createkombinat.CreateKombinat;
import net.createkombinat.chemistry.Moles;
import net.createkombinat.mixture.MixtureContents;
import net.createkombinat.mixture.MixtureHelper;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.thermal.FluidMaterials;
import net.createkombinat.thermal.TankPressure;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;

/** A gas is an amount of substance: its mass is n·M and a mixture's partial pressures follow its mole fractions. */
@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public final class GasMassGameTests {
    private static FluidStack mixture(Fluid first, int a, Fluid second, int b) {
        return MixtureHelper.createStack(new MixtureContents(Map.of(BuiltInRegistries.FLUID.getKey(first), a, BuiltInRegistries.FLUID.getKey(second), b)), false);
    }

    private static boolean near(double value, double expected) { return Math.abs(value - expected) <= expected * 1e-9; }

    @GameTest(template = "test_empty")
    public static void gasMassIsMolesTimesMolarMass(GameTestHelper h) {
        for (var gas : new Fluid[] {CEFluids.NITROGEN_GAS.get(), CEFluids.HYDROGEN_GAS.get(), CEFluids.AIR_GAS.get()}) {
            var stack = new FluidStack(gas, 1000);
            double expected = 1000 * Moles.PER_GAS_MILLIBUCKET * FluidMaterials.molarMass(gas) / 1000;
            h.assertTrue(near(FluidMaterials.mass(stack), expected), BuiltInRegistries.FLUID.getKey(gas) + " " + FluidMaterials.mass(stack) + " t vs " + expected);
        }
        h.assertTrue(near(FluidMaterials.mass(new FluidStack(CEFluids.NITROGEN_GAS.get(), 1000)), 1000 * Moles.PER_GAS_MILLIBUCKET * 28.014 / 1e6), "N2 uses M = 28.014 g/mol");
        h.assertTrue(Math.abs(FluidMaterials.mass(new FluidStack(CEFluids.AIR_GAS.get(), 1000)) - 1.20e-3) < 2e-5, "Dry air is about 1.20e-3 t per m3 at 20 degrees C");
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void mixtureMassIsTheSumOfItsParts(GameTestHelper h) {
        var nitrogen = CEFluids.NITROGEN_GAS.get();
        var oxygen = CEFluids.OXYGEN_GAS.get();
        double parts = FluidMaterials.mass(new FluidStack(nitrogen, 780)) + FluidMaterials.mass(new FluidStack(oxygen, 220));
        h.assertTrue(near(FluidMaterials.mass(mixture(nitrogen, 780, oxygen, 220)), parts), "N2/O2 mixture mass " + parts);
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void partialPressuresFollowMoleFractions(GameTestHelper h) {
        var parts = TankPressure.partialPascals(mixture(CEFluids.NITROGEN_GAS.get(), 3000, CEFluids.HYDROGEN_GAS.get(), 1000), 4e5);
        h.assertTrue(parts.size() == 2 && parts.get(0).part().is(CEFluids.NITROGEN_GAS.get()) && near(parts.get(0).pascal(), 3e5) && near(parts.get(1).pascal(), 1e5)
            && near(parts.get(0).fraction(), .75), "N2 3 : H2 1 at 4 bar gives 3 bar and 1 bar: " + parts);
        h.succeed();
    }
}
