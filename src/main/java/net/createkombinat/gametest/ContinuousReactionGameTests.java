package net.createkombinat.gametest;

import java.util.ArrayList;
import java.util.Map;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.createkombinat.CreateKombinat;
import net.createkombinat.api.capability.ChemiCreateCapabilities;
import net.createkombinat.api.event.PhaseTransitionEvent;
import net.createkombinat.api.fluid.FluidMixture;
import net.createkombinat.api.fluid.PhaseState;
import net.createkombinat.chemistry.ChemicalSpeciesRegistry;
import net.createkombinat.chemistry.ContinuousReactions;
import net.createkombinat.registry.CEChlorAlkali;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CEOstwaldFluids;
import net.createkombinat.registry.CETransport;
import net.createkombinat.thermal.VesselNode;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** Datapack reactions in a gas tank: nothing runs cold, a hot mixture converts with its atoms kept and its heat of reaction, faster when hotter. */
@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class ContinuousReactionGameTests {
    private static final BlockPos AT = new BlockPos(3, 2, 3);
    private static final double HOT = 600;

    private static ResourceLocation id(Fluid fluid) { return ChemicalSpeciesRegistry.species(fluid).id(); }

    private static VesselNode vessel(GameTestHelper h, Object... fluidAndMillibuckets) {
        h.setBlock(AT, Blocks.AIR);
        h.setBlock(AT, CETransport.IRON_TANK.get());
        var tank = ((FluidTankBlockEntity) h.getBlockEntity(AT)).getTankInventory();
        for (int i = 0; i < fluidAndMillibuckets.length; i += 2) {
            int amount = (Integer) fluidAndMillibuckets[i + 1];
            h.assertTrue(tank.fill(new FluidStack((Fluid) fluidAndMillibuckets[i], amount), EXECUTE) == amount, "The receiver takes " + fluidAndMillibuckets[i]);
        }
        return VesselNode.of(h.getBlockEntity(AT));
    }

    private static void heatTo(VesselNode node, double kelvin) { node.transferHeat(node.getHeatCapacity() * (kelvin - node.getTemperatureKelvin()), false); }

    private static double n(VesselNode node, Fluid fluid) { return node.getMixture().molesBySpecies().getOrDefault(id(fluid), 0d); }

    @GameTest(template = "test_fractionation")
    public static void theDatapackReactionsAreLoadedAndIndexed(GameTestHelper h) {
        for (var name : new String[] {"hydrogen_chloride_synthesis", "nitrogen_dioxide_decomposition", "carbon_monoxide_combustion"}) {
            var found = ContinuousReactions.all().stream().filter(r -> r.id().equals(CreateKombinat.location(name))).findFirst();
            h.assertTrue(found.isPresent(), name + " is listed");
            h.assertTrue(found.get().rateConstant(293.15) == 0 && found.get().rateConstant(found.get().minOperatingTempK() + 100) > 0, name + " is dead at room temperature and alive hot");
        }
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void aColdMixtureDoesNotReactInADay(GameTestHelper h) {
        var node = vessel(h, CEFluids.HYDROGEN_GAS.get(), 4000, CEChlorAlkali.CHLORINE.get(), 4000);
        var before = node.getMixture();
        ContinuousReactions.step(node, 24000 / 20.0);
        var after = node.getMixture();
        h.assertTrue(after.molesBySpecies().equals(before.molesBySpecies()) && after.temperatureK() == before.temperatureK(), "Hydrogen and chlorine at room temperature stay as they were: " + after);
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void aHotMixtureConvertsKeepingItsAtomsAndHeatsUp(GameTestHelper h) {
        var node = vessel(h, CEFluids.HYDROGEN_GAS.get(), 6000, CEChlorAlkali.CHLORINE.get(), 4000);
        heatTo(node, HOT);
        double h2 = n(node, CEFluids.HYDROGEN_GAS.get()), cl2 = n(node, CEChlorAlkali.CHLORINE.get());
        ContinuousReactions.step(node, 120);
        double h2After = n(node, CEFluids.HYDROGEN_GAS.get()), cl2After = n(node, CEChlorAlkali.CHLORINE.get()), hcl = n(node, CEChlorAlkali.HYDROGEN_CHLORIDE.get());
        double unit = net.createkombinat.chemistry.Moles.PER_GAS_MILLIBUCKET;
        h.assertTrue(cl2After < cl2 * 0.1 && hcl > 0, "Chlorine is converted to hydrogen chloride: " + node.getMixture());
        h.assertTrue(Math.abs((2 * h2After + hcl) - 2 * h2) < 2 * unit && Math.abs((2 * cl2After + hcl) - 2 * cl2) < 2 * unit, "Hydrogen and chlorine atoms are kept within a millibucket");
        h.assertTrue(node.getTemperatureKelvin() > HOT + 50, "The exothermic reaction heats the vessel: " + node.getTemperatureKelvin());
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void theRateGrowsWithTemperature(GameTestHelper h) {
        double[] converted = new double[2];
        double[] kelvins = {600, 640};
        for (int i = 0; i < 2; i++) {
            var node = vessel(h, CEFluids.HYDROGEN_GAS.get(), 6000, CEChlorAlkali.CHLORINE.get(), 6000);
            heatTo(node, kelvins[i]);
            kelvins[i] = node.getTemperatureKelvin();
            ContinuousReactions.step(node, 0.2);
            converted[i] = n(node, CEChlorAlkali.HYDROGEN_CHLORIDE.get());
        }
        double expected = Math.exp(145000 / 8.314462618 * (1 / kelvins[0] - 1 / kelvins[1]));
        h.assertTrue(converted[0] > 0 && converted[1] / converted[0] > 0.7 * expected && converted[1] / converted[0] < 1.3 * expected, "The converted amount follows Arrhenius at " + kelvins[0] + "/" + kelvins[1] + " K (" + expected + "x): " + converted[0] + " -> " + converted[1]);
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void aReversibleReactionSettlesAtItsEquilibriumAndCoolsTheVessel(GameTestHelper h) {
        var no2 = CEOstwaldFluids.NITROGEN_DIOXIDE.get();
        var node = vessel(h, no2, 4000);
        heatTo(node, HOT);
        double total = n(node, no2);
        ContinuousReactions.step(node, 20);
        double cooled = node.getTemperatureKelvin();
        for (int i = 0; i < 60; i++) {
            heatTo(node, HOT);
            ContinuousReactions.step(node, 20);
        }
        var mixture = node.getMixture();
        double nNo2 = n(node, no2), nNo = n(node, CEOstwaldFluids.NITRIC_OXIDE.get()), nO2 = n(node, CEFluids.OXYGEN_GAS.get());
        double volume = node.getInternalVolumeM3(), kelvin = node.getTemperatureKelvin();
        var reaction = ContinuousReactions.all().stream().filter(r -> r.id().getPath().equals("nitrogen_dioxide_decomposition")).findFirst().orElseThrow();
        double q = Math.pow(nNo / volume, 2) * (nO2 / volume) / Math.pow(nNo2 / volume, 2);
        h.assertTrue(nNo > 0 && nNo2 > 0 && Math.abs(nNo2 + nNo - total) < 3 * net.createkombinat.chemistry.Moles.PER_GAS_MILLIBUCKET, "Part of the dioxide is split, the nitrogen is kept: " + mixture);
        h.assertTrue(Math.abs(q / reaction.equilibriumConstant(kelvin) - 1) < 0.1, "Q settles at K: " + q + " vs " + reaction.equilibriumConstant(kelvin));
        h.assertTrue(cooled < HOT - 5, "The endothermic split cools the vessel: " + HOT + " -> " + cooled);
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void aPhaseChangeOfMoreThanOneHundredMolesPostsAnEvent(GameTestHelper h) {
        var water = ResourceLocation.withDefaultNamespace("water");
        var seen = new ArrayList<PhaseTransitionEvent>();
        java.util.function.Consumer<PhaseTransitionEvent> listener = seen::add;
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.NORMAL, false, PhaseTransitionEvent.class, listener);
        try {
            var gas = new FluidMixture(Map.of(water, 500d), 400, 101325, 0, PhaseState.GAS);
            var liquid = new FluidMixture(Map.of(water, 480d), 360, 101325, 0, PhaseState.LIQUID);
            ContinuousReactions.detectTransition(h.getLevel(), h.absolutePos(AT), gas, liquid);
            ContinuousReactions.detectTransition(h.getLevel(), h.absolutePos(AT), gas, new FluidMixture(Map.of(water, 50d), 360, 101325, 0, PhaseState.LIQUID));
            ContinuousReactions.detectTransition(h.getLevel(), h.absolutePos(AT), gas, gas);
        } finally { NeoForge.EVENT_BUS.unregister(listener); }
        h.assertTrue(seen.size() == 1 && seen.get(0).getFrom() == PhaseState.GAS && seen.get(0).getTo() == PhaseState.LIQUID && seen.get(0).getMoles() == 480 && seen.get(0).getSpecies().equals(water), "One event for the 480 mol that condensed: " + seen.size());
        h.succeed();
    }
}
