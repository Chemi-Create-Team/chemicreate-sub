package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.PlateFinHeatExchangerBlock;
import net.createkombinat.block.PlateFinHeatExchangerBlock.Section;
import net.createkombinat.block.entity.PlateFinHeatExchangerBlockEntity;
import net.createkombinat.registry.CEAirSeparation;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.thermal.AirImpurities;
import net.createkombinat.thermal.FluidMaterials;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.FluidThermal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PlateFinHeatExchangerGameTests {
    private static final BlockPos BASE = new BlockPos(2, 2, 2);
    private PlateFinHeatExchangerGameTests() { }

    private static void stack(GameTestHelper h, int height) {
        for (int i = 0; i < height; i++) h.setBlock(BASE.above(i), CEAirSeparation.PLATE_FIN_HEAT_EXCHANGER.get().defaultBlockState().setValue(PlateFinHeatExchangerBlock.FACING, Direction.NORTH));
    }
    private static IFluidHandler port(GameTestHelper h, int y, Direction side) { return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(BASE.above(y)), side); }
    private static FluidStack gas(Fluid fluid, int amount, double kelvin, double pascal) { return FluidState.with(new FluidStack(fluid, amount), kelvin, pascal); }
    private static double rate(FluidStack s) { return s.getAmount() * FluidMaterials.gasDensity(s.getFluid()) * FluidThermal.properties(s).joulesPerKilogramKelvin(); }
    private static void fill(IFluidHandler port, FluidStack s) { if (port.fill(s, EXECUTE) != s.getAmount()) throw new AssertionError("fill " + port.fill(s, IFluidHandler.FluidAction.SIMULATE)); }

    @GameTest(template = "test_fractionation")
    public static void sectionsFollowTheStack(GameTestHelper h) {
        stack(h, 4);
        Section[] want = {Section.BOTTOM, Section.MIDDLE, Section.MIDDLE, Section.TOP};
        for (int i = 0; i < 4; i++) h.assertTrue(h.getBlockState(BASE.above(i)).getValue(PlateFinHeatExchangerBlock.SECTION) == want[i], "section " + i);
        h.assertTrue(port(h, 3, Direction.NORTH) != null && port(h, 3, Direction.EAST) != null && port(h, 3, Direction.WEST) != null && port(h, 0, Direction.EAST) != null, "ports");
        h.assertTrue(port(h, 1, Direction.NORTH) == null && port(h, 3, Direction.SOUTH) == null, "middle and back closed");
        h.succeed();
    }

    /** Fills feed (100 mB per tick for ~1 tick), returns, waits and returns {feedOut, aOut, bOut} drained. */
    private static void exchange(GameTestHelper h, FluidStack feed, FluidStack a, FluidStack b, int delay, java.util.function.Consumer<FluidStack[]> check) {
        stack(h, 4);
        fill(port(h, 3, Direction.NORTH), feed);
        if (!a.isEmpty()) fill(port(h, 0, Direction.EAST), a);
        if (!b.isEmpty()) fill(port(h, 0, Direction.WEST), b);
        h.runAfterDelay(delay, () -> check.accept(new FluidStack[] {port(h, 0, Direction.NORTH).drain(100000, EXECUTE), port(h, 3, Direction.EAST).drain(100000, EXECUTE), port(h, 3, Direction.WEST).drain(100000, EXECUTE)}));
    }

    private static double within(double a, double b) { return Math.abs(a - b) / Math.max(Math.abs(a), Math.abs(b)); }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void coolsFeedToProductApproach(GameTestHelper h) {
        var air = gas(CEFluids.AIR_GAS.get(), 150, 300, 6e6);
        var n2 = gas(CEFluids.NITROGEN_GAS.get(), 117, 80, 130e3); var o2 = gas(CEFluids.OXYGEN_GAS.get(), 31, 95, 130e3);
        exchange(h, air, n2, o2, 8, out -> {
            double tf = FluidState.kelvin(out[0]), ta = FluidState.kelvin(out[1]), tb = FluidState.kelvin(out[2]);
            System.out.println("PFHX b: feed out " + tf + " K, N2 " + ta + " K, O2 " + tb + " K, amounts " + out[0].getAmount() + "/" + out[1].getAmount() + "/" + out[2].getAmount());
            h.assertTrue(out[0].getAmount() == 150 && tf <= 90, "feed out " + tf);
            h.assertTrue(ta >= 290 && tb >= 290, "returns out " + ta + " " + tb);
            double hotQ = rate(air) * (300 - tf), coldQ = rate(out[1]) * (ta - 80) + rate(out[2]) * (tb - 95);
            h.assertTrue(within(hotQ, coldQ) < .05, "energy " + hotQ + " vs " + coldQ);
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void condensesSubcriticalFeed(GameTestHelper h) {
        var air = gas(CEFluids.AIR_GAS.get(), 100, 300, 2e6);
        var n2 = gas(CEFluids.NITROGEN_GAS.get(), 100, 80, 130e3);
        exchange(h, air, n2, FluidStack.EMPTY, 8, out -> {
            var be = (PlateFinHeatExchangerBlockEntity) h.getBlockEntity(BASE.above(3));
            double boil = FluidState.boilingKelvin(air, 2e6), liquid = be.liquid(), ta = FluidState.kelvin(out[1]);
            double latent = FluidState.latentMolar(air) / FluidMaterials.molarMass(air);
            double sensible = rate(air) * (300 - boil), latentQ = liquid * 100 * FluidMaterials.gasDensity(air.getFluid()) * latent;
            double gain = rate(out[1]) * (ta - 80);
            System.out.println("PFHX c: Tb " + boil + " liquid " + liquid + " N2 out " + ta + " gain " + gain + " vs " + (sensible + latentQ));
            h.assertTrue(liquid > 0 && liquid < 1, "liquid share " + liquid);
            h.assertTrue(within(gain, sensible + latentQ) < .05, "heat " + gain + " vs " + (sensible + latentQ));
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void wetAirFrosts(GameTestHelper h) {
        var air = AirImpurities.with(gas(CEFluids.AIR_GAS.get(), 150, 300, 6e6), AirImpurities.AMBIENT);
        exchange(h, air, gas(CEFluids.NITROGEN_GAS.get(), 117, 80, 130e3), gas(CEFluids.OXYGEN_GAS.get(), 31, 95, 130e3), 2, out -> {
            var be = (PlateFinHeatExchangerBlockEntity) h.getBlockEntity(BASE.above(3));
            System.out.println("PFHX d: frost " + be.frost() + " out impurities " + AirImpurities.of(out[0]));
            h.assertTrue(be.frost() > 0 && AirImpurities.of(out[0]).waterPpm() < 100, "frost " + be.frost() + " " + AirImpurities.of(out[0]));
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void weakReturnCannotCoolFeed(GameTestHelper h) {
        var air = gas(CEFluids.AIR_GAS.get(), 150, 300, 6e6);
        exchange(h, air, gas(CEFluids.NITROGEN_GAS.get(), 74, 80, 130e3), FluidStack.EMPTY, 8, out -> {
            double tf = FluidState.kelvin(out[0]), ta = FluidState.kelvin(out[1]);
            System.out.println("PFHX e: feed out " + tf + " K, N2 out " + ta);
            h.assertTrue(tf > 150 && ta >= 290, "feed " + tf + " return " + ta);
            h.succeed();
        });
    }

    /** Start-up: with no cold return yet the feed still passes unchanged once its header is half full, so the plant downstream can begin to cool down. */
    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void feedPassesWithoutReturn(GameTestHelper h) {
        exchange(h, gas(CEFluids.AIR_GAS.get(), 9000, 300, 6e6), FluidStack.EMPTY, FluidStack.EMPTY, 8, out -> {
            h.assertTrue(out[0].getAmount() > 0 && Math.abs(FluidState.kelvin(out[0]) - 300) < 0.5 && FluidState.pascal(out[0]) == 6e6, "feed passes unchanged: " + out[0]);
            h.succeed();
        });
    }
}
