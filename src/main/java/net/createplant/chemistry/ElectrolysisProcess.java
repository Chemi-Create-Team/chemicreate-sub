package net.createplant.chemistry;

import java.util.ArrayList;
import java.util.List;
import net.createplant.registry.CEChlorAlkali;
import net.createplant.registry.CEIsotopeGases;
import net.createplant.registry.CEMetals;
import net.createplant.registry.CEProcessFluids;
import net.createplant.registry.CEFluids;
import net.createplant.registry.CESharedChemicals;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

/** The existing electrolysis batches, driven by electrical work in the filter press. */
public record ElectrolysisProcess(Fluid feed, int input, Fluid cathode, int cathodeAmount, Fluid anode, int soda,
    Item metal, int metalAmount, Fluid recovered, int recoveredAmount, double cycleWork) {
    /** Caustic soda and recovered acid share the anolyte bank, which the controller checks for one product at a time. */
    public ElectrolysisProcess {
        if (soda > 0 && recoveredAmount > 0) throw new IllegalArgumentException("soda and recovered acid share one bank");
    }
    public ElectrolysisProcess(Fluid feed, int input, Fluid cathode, int cathodeAmount, Fluid anode, int soda) {
        this(feed, input, cathode, cathodeAmount, anode, soda, Items.AIR, 0, Fluids.EMPTY, 0, JOULES_PER_PLATE);
    }
    public boolean electrowinning() { return metal != Items.AIR; }
    /** Whether the anode gives off a gas; it gives none where the anode reaction stays in the solution, as in the sulfurous acid cell. */
    public boolean anodeGas() { return anode != Fluids.EMPTY; }
    public static final int PLATES_PER_HEAD = 16, WATER_PER_PLATE = 3, FLUORIDE_PER_PLATE = 2,
        BRINE_PER_PLATE = 2, SODA_PER_PLATE = 2, SULFUROUS_PER_PLATE = 2;
    /** The hybrid sulfur cell oxidises sulfur dioxide at the anode instead of water, at about 0.6 V instead of 1.8 V. */
    public static final double SULFUROUS_JOULES_PER_PLATE = 20;
    public static final double JOULES_PER_PLATE = 50, NICKEL_JOULES_PER_PLATE = 35, OHMS_PER_PLATE = 160,
        BUFFER_JOULES = 40000;

    private static final class Recipes {
        private static final List<ElectrolysisProcess> VALUES = List.of(new ElectrolysisProcess(Fluids.WATER, 3, CEFluids.HYDROGEN_GAS.get(), 2, CEFluids.OXYGEN_GAS.get(), 0),
            new ElectrolysisProcess(CEIsotopeGases.HEAVY_WATER.get(), 3, CEIsotopeGases.DEUTERIUM_GAS.get(), 2, CEFluids.OXYGEN_GAS.get(), 0),
            new ElectrolysisProcess(CEChlorAlkali.BRINE.get(), 2, CEFluids.HYDROGEN_GAS.get(), 1, CEChlorAlkali.CHLORINE.get(), 2),
            new ElectrolysisProcess(CESharedChemicals.HYDROGEN_FLUORIDE.get(), 2, CEFluids.HYDROGEN_GAS.get(), 1, CESharedChemicals.FLUORINE.get(), 0),
            new ElectrolysisProcess(CEProcessFluids.MOLTEN_SALT.get(), 2, CEProcessFluids.MOLTEN_SODIUM.get(), 1, CEChlorAlkali.CHLORINE.get(), 0),
            // SO2 + 2 H2O -> H2SO4 + H2: hydrogen at the cathode, the acid stays in the anolyte and leaves with the spent liquor.
            new ElectrolysisProcess(CESharedChemicals.SULFUROUS_ACID.get(), SULFUROUS_PER_PLATE, CEFluids.HYDROGEN_GAS.get(), 1, Fluids.EMPTY, 0,
                Items.AIR, 0, CESharedChemicals.SULFURIC_ACID.get(), 1, SULFUROUS_JOULES_PER_PLATE));
    }

    /** The built-in cells plus the electrowinning feeds of the data map, which follows the datapacks on server and client. */
    public static List<ElectrolysisProcess> all() {
        var all = new ArrayList<>(Recipes.VALUES);
        for (var fluid : BuiltInRegistries.FLUID) {
            var process = electrowinning(fluid);
            if (process != null) all.add(process);
        }
        return all;
    }

    public static ElectrolysisProcess of(FluidStack fluid) {
        if (fluid.isEmpty()) return null;
        for (var recipe : Recipes.VALUES) if (fluid.is(recipe.feed())) return recipe;
        return electrowinning(fluid.getFluid());
    }

    private static ElectrolysisProcess electrowinning(Fluid fluid) {
        var data = fluid.builtInRegistryHolder().getData(Electrowinning.TYPE);
        if (data == null) return null;
        var recovered = data.recovered().orElseGet(() -> new FluidStack(CEMetals.DILUTE_SULFURIC_ACID.get(), 250));
        return new ElectrolysisProcess(fluid, data.feedAmount(), Fluids.EMPTY, 0, Fluids.EMPTY, 0, data.result().getItem(), data.result().getCount(), recovered.getFluid(), recovered.getAmount(), data.work());
    }

    public static double work(ElectrolysisProcess process, double cycles, int nickel) {
        return process == null ? 0 : work(cycles, nickel) * process.cycleWork() / JOULES_PER_PLATE;
    }
    public static double work(double cycles, int nickel) {
        double efficient = Math.min(cycles, nickel);
        return efficient * NICKEL_JOULES_PER_PLATE + (cycles - efficient) * JOULES_PER_PLATE;
    }
}
