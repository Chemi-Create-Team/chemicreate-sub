package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.basin.BasinRecipe;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.recipe.HeatCondition;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.ReactionTowerBlockEntity;
import net.createkombinat.chemistry.DistillationProfile;
import net.createkombinat.chemistry.ReactorModule;
import net.createkombinat.registry.CEChlorAlkali;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CEItems;
import net.createkombinat.registry.CEPetroFluids;
import net.createkombinat.registry.CEProcessFluids;
import net.createkombinat.registry.CEWaterTreatment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SyntheticFuelsGameTests {
    private static final BlockPos CO_COMPRESSOR = new BlockPos(6, 3, 12);
    private static final BlockPos H2_COMPRESSOR = new BlockPos(11, 3, 12);


    @GameTest(template = "test_fractionation")
    public static void ironFtAndMethanolRunInTheSameTowerArchitecture(GameTestHelper h) {
        var ft = tower(h, new BlockPos(5, 3, 5), CEItems.IRON_FT_CATALYST_CORE.toStack());
        ReactionTowerGameTests.heat(ft);
        var ftPort = ReactionTowerGameTests.port(ft);
        fill(h, ftPort, stack(net.createkombinat.thermal.FluidForm.PRESSURISED_CARBON_MONOXIDE, 250));
        fill(h, ftPort, stack(net.createkombinat.thermal.FluidForm.PRESSURISED_HYDROGEN, 500));
        ft.process(5);
        h.assertTrue(ft.tank(0).getAmount() < 250 && ft.tank(0).getAmount() > 0, "Iron FT converts its feed over the cycle: " + ft.tank(0).getAmount());
        ft.process(135);
        ft.process(1);
        drain(h, ftPort, CEProcessFluids.SYNTHETIC_CRUDE_OIL.get(), 500);
        drain(h, ftPort, Fluids.WATER, 125);

        var mtg = tower(h, new BlockPos(15, 3, 5), CEItems.ZSM5_CATALYST_CORE.toStack());
        ReactionTowerGameTests.heat(mtg);
        var mtgPort = ReactionTowerGameTests.port(mtg);
        fill(h, mtgPort, net.createkombinat.thermal.FluidState.with(stack(CEProcessFluids.METHANOL.get(), 250), 698.15, net.createkombinat.thermal.FluidState.ATMOSPHERIC_PA));
        mtg.process(120);
        drain(h, mtgPort, CEProcessFluids.SYNTHETIC_GASOLINE.get(), 110);
        drain(h, mtgPort, Fluids.WATER, 140);
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void waxHydrocrackingSplitsByTemperature(GameTestHelper h) {
        var wax = net.createkombinat.thermal.FluidState.with(stack(CEProcessFluids.MOLTEN_PARAFFIN.get(), 150), 698.15, net.createkombinat.thermal.FluidState.ATMOSPHERIC_PA);
        var hot = net.createkombinat.thermal.FluidState.with(wax, 823.15, net.createkombinat.thermal.FluidState.ATMOSPHERIC_PA);
        var hydrogen = stack(CEFluids.HYDROGEN_GAS.get(), 100);
        h.assertTrue(accepts("hydrocrack_ft_wax", wax, hydrogen) && !accepts("overcrack_ft_wax", wax, hydrogen), "Wax at 698.15 K hydrocracks");
        h.assertTrue(accepts("overcrack_ft_wax", hot, hydrogen) && !accepts("hydrocrack_ft_wax", hot, hydrogen), "Wax at 823.15 K overcracks");
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void hotMethanolMakesGasolineAndAmbientMethanolStillReforms(GameTestHelper h) {
        var methanol = stack(CEProcessFluids.METHANOL.get(), 250);
        var hot = net.createkombinat.thermal.FluidState.with(methanol, 698.15, net.createkombinat.thermal.FluidState.ATMOSPHERIC_PA);
        h.assertTrue(accepts("methanol_to_gasoline", hot) && !accepts("methanol_to_gasoline", methanol), "Methanol at 698.15 K makes gasoline");
        h.assertTrue(accepts("reform_methanol", methanol), "Ambient methanol still reforms");
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void moltenSaltIsADownsCell(GameTestHelper h) {
        var recipe = net.createkombinat.chemistry.ElectrolysisProcess.of(stack(CEProcessFluids.MOLTEN_SALT.get(), 1000));
        h.assertTrue(recipe != null && recipe.cathode() == CEProcessFluids.MOLTEN_SODIUM.get() && recipe.anode() == CEChlorAlkali.CHLORINE.get(),
            "Molten salt electrolyses to molten sodium and chlorine");
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void tetraethylLeadRecipesExist(GameTestHelper h) {
        var manager = h.getLevel().getRecipeManager();
        h.assertTrue(manager.byKey(CreateKombinat.location("mixing/leaded_gasoline")).isPresent(), "Leaded gasoline mixes in a basin");
        var tel = (com.simibubi.create.content.processing.recipe.ProcessingRecipe<?, ?>) manager.byKey(CreateKombinat.location("pressure_reaction/tetraethyl_lead")).orElseThrow().value();
        int lead = 0, salt = 0;
        for (var out : tel.getRollableResults()) {
            if (out.getStack().is(net.createkombinat.registry.CEMetals.LEAD_INGOT.get())) lead += out.getStack().getCount();
            if (out.getStack().is(CEChlorAlkali.SALT.get())) salt += out.getStack().getCount();
        }
        h.assertTrue(lead == 3 && salt == 4, "Tetraethyl lead returns 3 lead ingots and 4 salt: " + lead + " " + salt);
        h.succeed();
    }

    private static boolean accepts(String id, FluidStack... inputs) {
        var recipe = net.createkombinat.chemistry.ProcessRecipe.all().stream().filter(r -> r.id().equals(id)).findFirst().orElseThrow();
        for (int i = 0; i < inputs.length; i++) if (!recipe.accepts(i, inputs[i])) return false;
        return true;
    }

    private static java.util.List<FluidStack> cuts(GameTestHelper h, BlockPos pos, FluidStack feed, String id) {
        var fraction = DistillationProfile.fraction(id);
        int height = DistillationProfile.requiredHeight(id);
        var column = DistillationGameTests.build(h.getLevel(), h.absolutePos(pos), 1, height);
        fill(h, DistillationGameTests.inlet(column, DistillationProfile.feedLayer(height)), feed);
        DistillationGameTests.run(column, fraction.ticks() + 10);
        var products = new java.util.ArrayList<FluidStack>();
        for (int i = 0; i < fraction.outputs().size(); i++) {
            var cut = fraction.outputs().get(i);
            // A continuous column converts the part of a batch left over too, rounding the products down.
            int amount = (int) Math.floor(cut.getAmount() * (double) feed.getAmount() / fraction.input().getAmount() + 1e-9);
            products.add(drain(h, DistillationGameTests.outlet(column, DistillationProfile.fractionLayer(i + 1, height,
                fraction.outputs().size())), cut.getFluid(), amount));
        }
        return products;
    }

    private static ReactionTowerBlockEntity tower(GameTestHelper h, BlockPos pos, ItemStack core) {
        var tower = ReactionTowerGameTests.tower(h.getLevel(), h.absolutePos(pos), 3, ItemStack.EMPTY);
        tower.insert(core);
        return tower;
    }

    private static void burner(GameTestHelper h, BlockPos corner, BlazeBurnerBlock.HeatLevel heat) {
        h.setBlock(corner.below(), AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL, heat));
    }

    private static IFluidHandler port(GameTestHelper h, BlockPos pos, Direction side) {
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), side);
    }

    private static FluidStack stack(net.createkombinat.thermal.FluidForm form, int amount) {
        return form.stack(amount);
    }

    private static FluidStack drain(GameTestHelper h, IFluidHandler port, net.createkombinat.thermal.FluidForm form, int amount) {
        h.assertTrue(port != null, "No port for " + form.id());
        var output = port.drain(amount + 1, SIMULATE);
        if (!form.matches(output)) output = port.drain(form.stack(amount + 1), SIMULATE);
        h.assertTrue(form.matches(output) && output.getAmount() == amount, "Expected " + amount + " of " + form.id() + ", got " + output);
        return port.drain(output, EXECUTE);
    }

    private static FluidStack stack(Fluid fluid, int amount) {
        return new FluidStack(fluid, amount);
    }

    private static void fill(GameTestHelper h, IFluidHandler port, FluidStack fluid) {
        h.assertTrue(port != null && port.fill(fluid, EXECUTE) == fluid.getAmount(), "Failed to insert " + fluid);
    }

    private static FluidStack drain(GameTestHelper h, IFluidHandler port, Fluid fluid, int amount) {
        h.assertTrue(port != null, "No port for " + fluid);
        var output = port.drain(amount + 1, SIMULATE);
        if (!output.is(fluid)) output = port.drain(stack(fluid, amount + 1), SIMULATE);
        h.assertTrue(output.is(fluid) && output.getAmount() == amount, "Expected " + amount + " of " + fluid + ", got " + output);
        return port.drain(output, EXECUTE);
    }
}
