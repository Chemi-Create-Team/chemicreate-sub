package net.createplant.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import java.util.List;
import net.createplant.CreatePlant;
import net.createplant.block.CentrifugalTurbomachineBlock;
import net.createplant.block.PressureValveBlock;
import net.createplant.block.entity.CentrifugalTurbomachineBlockEntity;
import net.createplant.block.entity.GasHolderBlockEntity;
import net.createplant.block.entity.PressureValveBlockEntity;
import net.createplant.registry.CEPressure;
import net.createplant.mixture.GasMixturePort;
import net.createplant.mixture.MixtureContents;
import net.createplant.mixture.MixtureHelper;
import net.createplant.recipe.EntrainedGasificationRecipe;
import net.createplant.registry.CEFluids;
import net.createplant.registry.CEItems;
import net.createplant.registry.CEMixtures;
import net.createplant.registry.CEProcessFluids;
import net.createplant.thermal.Compression;
import net.createplant.thermal.FluidState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** Syngas is a gas mixture: the gasifier's composition, the old fixed syngas fluids as mixtures, the burner and the compressors. */
@GameTestHolder(CreatePlant.MOD_ID) @PrefixGameTestTemplate(false)
public final class SyngasMixtureGameTests {
    private static int amountOf(FluidStack stack, Fluid fluid) {
        return MixtureHelper.extractContents(stack).amounts().getOrDefault(BuiltInRegistries.FLUID.getKey(fluid), 0);
    }

    private static FluidStack mixture(Object... parts) {
        var amounts = new java.util.HashMap<net.minecraft.resources.ResourceLocation, Integer>();
        for (int i = 0; i < parts.length; i += 2) amounts.put(BuiltInRegistries.FLUID.getKey((Fluid) parts[i]), (Integer) parts[i + 1]);
        return MixtureHelper.createStack(new MixtureContents(amounts), false);
    }

    private static EntrainedGasificationRecipe batch(int steam) {
        return new EntrainedGasificationRecipe(Ingredient.of(Items.COAL, Items.CHARCOAL), SizedFluidIngredient.of(Fluids.WATER, steam), 40, 250,
            List.of(new EntrainedGasificationRecipe.Sulfur(Ingredient.of(Items.COAL), 10)), steam);
    }

    private static int co2(FluidStack gas) { return amountOf(gas, CEProcessFluids.CARBON_DIOXIDE.get()); }

    @GameTest(template = "test_fractionation")
    public static void gasifierGasIsAMixtureWhoseShiftFollowsTemperatureAndSteam(GameTestHelper h) {
        var coal = new ItemStack(Items.COAL);
        var lean = batch(500);
        var cooler = lean.product(coal, 1000);
        var hotter = lean.product(coal, 1300);
        h.assertTrue(cooler.is(CEMixtures.GAS_MIXTURE.get()) && MixtureHelper.gas(cooler), "The gasifier makes a gas mixture");
        h.assertTrue(co2(cooler) == 130 && co2(hotter) == 80, "The water-gas shift sits further towards CO2 at 1000 K than at 1300 K: " + co2(cooler) + " and " + co2(hotter));
        h.assertTrue(amountOf(cooler, CEProcessFluids.CARBON_MONOXIDE.get()) == 250 - 130 && amountOf(cooler, CEFluids.HYDROGEN_GAS.get()) == 250 + 130
            && amountOf(cooler, Fluids.WATER) == 500 - 130, "CO + H2O gives CO2 + H2 one for one: " + MixtureHelper.extractContents(cooler).amounts());
        h.assertTrue(co2(batch(2000).product(coal, 1000)) == 204 && co2(batch(100).product(coal, 1000)) == 44, "More steam shifts more CO to CO2");
        h.assertTrue(cooler.getAmount() == 250 + 250 + 500 + 3 && Math.abs(FluidState.kelvin(cooler) - 573.15) < .05, "The shift keeps the gas volume: 500 mB of CO and H2, 500 mB of steam and 3 mB of hydrogen sulfide, leaving hot");
        h.assertTrue(amountOf(cooler, CEProcessFluids.HYDROGEN_SULFIDE.get()) == 3 && amountOf(lean.product(new ItemStack(Items.CHARCOAL), 1000), CEProcessFluids.HYDROGEN_SULFIDE.get()) == 0
            && amountOf(lean.product(net.createplant.registry.CEItems.CARBON_POWDER.toStack(), 1000), CEProcessFluids.HYDROGEN_SULFIDE.get()) == 0, "Hydrogen sulfide comes only with coal");
        var standard = h.getLevel().getRecipeManager().byKey(CreatePlant.location("entrained_gasification/carbon_steam")).orElseThrow().value();
        h.assertTrue(standard instanceof EntrainedGasificationRecipe && co2(((EntrainedGasificationRecipe) standard).product(coal, 1000)) == 52
            && co2(((EntrainedGasificationRecipe) standard).product(coal, 1300)) == 28, "The recipe's own batch, 375 mB of steam to 250 mB of carbon, keeps most of its CO: " + co2(((EntrainedGasificationRecipe) standard).product(coal, 1000)));
        var recipe = (EntrainedGasificationRecipe) standard;
        h.assertTrue(recipe.steam().amount() == 375 && recipe.steamCarryover() == 125 && recipe.carbon() == 250, "Steam is 1.5 mol per mol of carbon: 250 reacts and 125 rides on");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void theOldFixedSyngasFluidsAreMixturesThroughAGasMixturePort(GameTestHelper h) {
        var waterGas = new FluidStack(CEProcessFluids.WATER_GAS.get(), 1000);
        var synthesis = new FluidStack(CEProcessFluids.SYNTHESIS_GAS.get(), 1000);
        var cold = new FluidStack(CEProcessFluids.COLD_SYNTHESIS_MIXTURE.get(), 900);
        h.assertTrue(MixtureHelper.composite(waterGas) && amountOf(waterGas, CEProcessFluids.CARBON_MONOXIDE.get()) == 500 && amountOf(waterGas, CEFluids.HYDROGEN_GAS.get()) == 500,
            "Water gas is carbon monoxide and hydrogen 1 : 1");
        h.assertTrue(amountOf(new FluidStack(CEProcessFluids.PURIFIED_SYNGAS.get(), 1001), CEFluids.HYDROGEN_GAS.get()) + amountOf(new FluidStack(CEProcessFluids.PURIFIED_SYNGAS.get(), 1001), CEProcessFluids.CARBON_MONOXIDE.get()) == 1001,
            "Purified syngas rounds to the whole stack");
        h.assertTrue(amountOf(synthesis, CEFluids.NITROGEN_GAS.get()) == 250 && amountOf(synthesis, CEFluids.HYDROGEN_GAS.get()) == 750, "Synthesis gas is nitrogen and hydrogen 1 : 3");
        h.assertTrue(amountOf(cold, CEFluids.AMMONIA_GAS.get()) == 100 && amountOf(cold, CEFluids.NITROGEN_GAS.get()) == 200 && amountOf(cold, CEFluids.HYDROGEN_GAS.get()) == 600,
            "The cold synthesis mixture is ammonia, nitrogen and hydrogen 1 : 2 : 6");
        var taken = new java.util.HashMap<Fluid, Integer>();
        IFluidHandler everything = new IFluidHandler() {
            @Override public int getTanks() { return 0; }
            @Override public FluidStack getFluidInTank(int tank) { return FluidStack.EMPTY; }
            @Override public int getTankCapacity(int tank) { return 0; }
            @Override public boolean isFluidValid(int tank, FluidStack stack) { return true; }
            @Override public int fill(FluidStack resource, FluidAction action) {
                if (MixtureHelper.composite(resource)) return 0;
                if (action.execute()) taken.merge(resource.getFluid(), resource.getAmount(), Integer::sum);
                return resource.getAmount();
            }
            @Override public FluidStack drain(FluidStack resource, FluidAction action) { return FluidStack.EMPTY; }
            @Override public FluidStack drain(int maxDrain, FluidAction action) { return FluidStack.EMPTY; }
        };
        h.assertTrue(GasMixturePort.inlet(everything, null).fill(synthesis, EXECUTE) == 1000
            && taken.get(CEFluids.NITROGEN_GAS.get()) == 250 && taken.get(CEFluids.HYDROGEN_GAS.get()) == 750, "A machine takes old synthesis gas by its nitrogen and hydrogen: " + taken);
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void theWaterGasBurnerBurnsAnyMixtureByItsCombustibleGases(GameTestHelper h) {
        var pos = new BlockPos(5, 2, 5);
        h.setBlock(pos, AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.SMOULDERING));
        var burner = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), Direction.DOWN);
        h.assertTrue(burner != null && !burner.isFluidValid(0, mixture(CEFluids.NITROGEN_GAS.get(), 500, CEProcessFluids.CARBON_DIOXIDE.get(), 500))
            && burner.fill(mixture(CEFluids.NITROGEN_GAS.get(), 500, CEProcessFluids.CARBON_DIOXIDE.get(), 500), EXECUTE) == 0, "A mixture with nothing combustible is not burned");
        var syngas = mixture(CEProcessFluids.CARBON_MONOXIDE.get(), 400, CEFluids.HYDROGEN_GAS.get(), 400, CEFluids.NITROGEN_GAS.get(), 200);
        h.assertTrue(burner.isFluidValid(0, syngas) && burner.fill(syngas, EXECUTE) == 1000
            && burner.getFluidInTank(0).getAmount() == 800, "The burner takes the CO and H2 of a mixture and swallows its nitrogen: " + burner.getFluidInTank(0).getAmount());
        var hot = batch(125).product(new ItemStack(Items.COAL), 1073.15);
        var slice = MixtureHelper.portion(hot, 100);
        h.assertTrue(burner.isFluidValid(0, slice) && burner.fill(slice, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE) == 100,
            "A thin slice of steam-laden syngas is taken whole: " + MixtureHelper.extractContents(slice).amounts() + " valid " + burner.isFluidValid(0, slice) + " fill " + burner.fill(slice, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE));
        h.assertTrue(burner.fill(mixture(CEProcessFluids.CARBON_MONOXIDE.get(), 100, CEFluids.HYDROGEN_GAS.get(), 100), EXECUTE) == 200
            && h.getBlockState(pos).getValue(BlazeBurnerBlock.HEAT_LEVEL) == BlazeBurnerBlock.HeatLevel.SEETHING, "A full litre of combustible gas superheats the burner");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void compressionKeepsAMixtureWhole(GameTestHelper h) {
        var feed = FluidState.with(mixture(CEFluids.NITROGEN_GAS.get(), 1000, CEFluids.HYDROGEN_GAS.get(), 3000), 300, FluidState.ATMOSPHERIC_PA);
        var transfer = Compression.change(feed, true);
        var compressed = transfer.output(transfer.batches(feed.getAmount()));
        h.assertTrue(compressed.is(CEMixtures.GAS_MIXTURE.get()) && compressed.getAmount() == 4000 && amountOf(compressed, CEFluids.NITROGEN_GAS.get()) == 1000
            && amountOf(compressed, CEFluids.HYDROGEN_GAS.get()) == 3000, "Compression keeps the 1 : 3 nitrogen and hydrogen: " + MixtureHelper.extractContents(compressed).amounts());
        double eight = 8 * FluidState.ATMOSPHERIC_PA;
        h.assertTrue(Math.abs(FluidState.pascal(compressed) - eight) < 1, "The mixture is at eight times its pressure: " + FluidState.pascal(compressed));
        for (var part : MixtureHelper.components(compressed))
            h.assertTrue(Math.abs(FluidState.pascal(part) - eight) < 1, "Each component is at the mixture's pressure, so a machine that asks for it sees it: " + part.getFluid() + " " + FluidState.pascal(part));
        var released = Compression.convert(compressed, false);
        h.assertTrue(released.getAmount() == 4000 && amountOf(released, CEFluids.HYDROGEN_GAS.get()) == 3000 && Math.abs(FluidState.pascal(released) - FluidState.ATMOSPHERIC_PA) < 1,
            "The valve takes it back to one atmosphere with the same composition");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void aHydrogenRichFeedIsTakenOneToThreeAndTheSurplusLeavesWithTheAmmonia(GameTestHelper h) {
        var owner = ReactionTowerGameTests.tower(h.getLevel(), h.absolutePos(new BlockPos(5, 3, 5)), 3, new ItemStack(net.createplant.registry.CEItems.IRON_CATALYST.get()));
        h.runAfterDelay(5, () -> {
            ReactionTowerGameTests.heat(owner, BlazeBurnerBlock.HeatLevel.SEETHING);
            var port = ReactionTowerGameTests.port(owner);
            int taken = port.fill(ReactionTowerGameTests.nitrogenHydrogen(5000, 4), EXECUTE);
            h.assertTrue(taken == 5000 && owner.tank(0).getAmount() == 1000 && owner.tank(1).getAmount() == 3000,
                "Of 1000 mB nitrogen and 4000 mB hydrogen the tower takes 3000 of the hydrogen: " + taken + " " + owner.tank(0).getAmount() + " " + owner.tank(1).getAmount());
            h.assertTrue(port.fill(ReactionTowerGameTests.nitrogenHydrogen(1000, 1), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE) == 1000,
                "A leaner feed is still taken whole beside the surplus");
            ReactionTowerGameTests.pressurise(owner, net.createplant.thermal.FluidForm.HOT_AMMONIA.stack(1), 3);
            for (int i = 0; i < 20; i++) owner.process(10);
            var saved = owner.saveWithoutMetadata(h.getLevel().registryAccess());
            saved.remove("TowerTank3");
            owner.loadWithComponents(saved, h.getLevel().registryAccess());
            var out = port.drain(Integer.MAX_VALUE, EXECUTE);
            var parts = MixtureHelper.extractContents(out).amounts();
            h.assertTrue(owner.tank(0).isEmpty() && owner.tank(1).isEmpty() && out.is(CEMixtures.GAS_MIXTURE.get())
                && parts.getOrDefault(BuiltInRegistries.FLUID.getKey(CEFluids.AMMONIA_GAS.get()), 0) == 2000
                && parts.getOrDefault(BuiltInRegistries.FLUID.getKey(CEFluids.HYDROGEN_GAS.get()), 0) == 1000 && parts.size() == 2,
                "Nitrogen and hydrogen react 1 : 3 to 2000 mB of ammonia and the 1000 mB of surplus hydrogen leaves with it as one mixture: " + parts);
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation")
    public static void aWarmLoopGasPassesTheDrumWhileAChilledOneCondensesItsAmmonia(GameTestHelper h) {
        var at = h.absolutePos(new BlockPos(4, 2, 4));
        var drum = HaberBoschGameTests.separator(h.getLevel(), at);
        var inlet = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, at.above(), Direction.NORTH);
        var gas = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, at.above(), Direction.UP);
        h.assertTrue(inlet.fill(HaberBoschGameTests.loop(900, 300), EXECUTE) == 0 && drum.liquid().isEmpty() && drum.feed().isEmpty(), "A loop gas too warm for its ammonia to condense is not taken");
        var nitrogenOnly = mixture(CEFluids.NITROGEN_GAS.get(), 500, CEFluids.HYDROGEN_GAS.get(), 500);
        h.assertTrue(inlet.fill(nitrogenOnly, EXECUTE) == 0 && gas.drain(1000, EXECUTE).isEmpty(), "Neither is a gas mixture with nothing to condense");
        inlet.fill(HaberBoschGameTests.coldLoop(9000), EXECUTE);
        drum.process(.25);
        h.assertTrue(net.createplant.thermal.FluidForm.LIQUID_AMMONIA.matches(drum.liquid()) && drum.liquid().getAmount() == 1000 / HaberBoschGameTests.ammoniaRatio(), "Chilled, the ammonia condenses: " + drum.liquid());
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void theColumnSplitsAMixtureOfCarbonMonoxideHydrogenAndNitrogenIntoThreeCuts(GameTestHelper h) {
        var column = DistillationGameTests.build(h.getLevel(), h.absolutePos(new BlockPos(4, 3, 4)), 1, 3);
        var feed = mixture(CEProcessFluids.CARBON_MONOXIDE.get(), 400, CEFluids.HYDROGEN_GAS.get(), 400, CEFluids.NITROGEN_GAS.get(), 200);
        h.assertTrue(net.createplant.chemistry.DistillationProfile.mixture(feed) != null && net.createplant.chemistry.DistillationProfile.mixture(feed).outputs().size() == 3,
            "A gas mixture of three known gases is a three-cut fractionation");
        h.assertTrue(DistillationGameTests.inlet(column, 2).fill(feed, EXECUTE) == 1000, "The column takes the whole mixture");
        DistillationGameTests.run(column, 160);
        var cuts = java.util.List.of(CEFluids.HYDROGEN_GAS.get(), CEFluids.NITROGEN_GAS.get(), CEProcessFluids.CARBON_MONOXIDE.get());
        var expected = java.util.List.of(400, 200, 400);
        for (int slot = 1; slot <= 3; slot++) {
            var cut = DistillationGameTests.outlet(column, net.createplant.chemistry.DistillationProfile.fractionLayer(slot, 3, 3)).drain(10000, EXECUTE);
            h.assertTrue(cut.is(cuts.get(slot - 1)) && cut.getAmount() == expected.get(slot - 1), "Cut " + slot + " is " + cuts.get(slot - 1) + " " + expected.get(slot - 1) + " mB: " + cut);
        }
        h.assertTrue(DistillationGameTests.inlet(column, 2).fill(mixture(CEProcessFluids.CARBON_MONOXIDE.get(), 500, CEFluids.HYDROGEN_GAS.get(), 500), EXECUTE) == 1000
            && net.createplant.chemistry.DistillationProfile.fraction(column.recipeId()) != null, "An emptied column takes a mixture of another composition");
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void methanolAndOxoTakeCarbonMonoxideAndHydrogenAtTheirStoichiometry(GameTestHelper h) {
        var methanol = net.createplant.chemistry.ProcessRecipe.all().stream().filter(r -> r.id().equals("synthesize_methanol")).findFirst().orElseThrow();
        h.assertTrue(methanol.inputs().get(0).is(CEProcessFluids.CARBON_MONOXIDE.get()) && methanol.inputs().get(0).getAmount() == 250
            && methanol.inputs().get(1).is(CEFluids.HYDROGEN_GAS.get()) && methanol.inputs().get(1).getAmount() == 500
            && methanol.outputs().getFirst().is(CEProcessFluids.METHANOL.get()) && methanol.outputs().getFirst().getAmount() == 250, "CO + 2 H2 -> CH3OH");
        var cobalt = net.createplant.chemistry.ProcessRecipe.all().stream().filter(r -> r.id().equals("cobalt_ft_synthesis")).findFirst().orElseThrow();
        h.assertTrue(cobalt.inputs().get(0).getAmount() == 250 && cobalt.inputs().get(1).getAmount() == 500, "Cobalt Fischer-Tropsch takes CO and H2 1 : 2 like the iron one");
        var oxo = h.getLevel().getRecipeManager().byKey(CreatePlant.location("pressure_reaction/butyraldehyde_oxo_synthesis")).orElseThrow().value();
        var inputs = ((net.createplant.recipe.PressureReactionRecipe) oxo).getFluidIngredients();
        var fluids = inputs.stream().map(i -> i.getFluids()[0]).toList();
        h.assertTrue(inputs.size() == 3 && fluids.stream().allMatch(f -> f.getAmount() == 1000)
            && fluids.stream().anyMatch(f -> f.is(CEProcessFluids.CARBON_MONOXIDE.get())) && fluids.stream().anyMatch(f -> f.is(CEFluids.HYDROGEN_GAS.get()))
            && fluids.stream().noneMatch(f -> f.getFluid() == CEProcessFluids.PURIFIED_SYNGAS.get()), "Oxo: propylene + CO + H2 1000 each");
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void tailGasMixtureThrottlesThroughTheReducingValveIntoTheBurner(GameTestHelper h) {
        var at = new BlockPos(2, 2, 2);
        h.setBlock(at, CEPressure.REDUCER.get().defaultBlockState().setValue(PressureValveBlock.FACING, Direction.EAST).setValue(PressureValveBlock.AXIS, Direction.Axis.X));
        var valve = (PressureValveBlockEntity) h.getBlockEntity(at);
        var feed = FluidState.with(mixture(CEProcessFluids.CARBON_MONOXIDE.get(), 500, CEFluids.HYDROGEN_GAS.get(), 300, CEProcessFluids.CARBON_DIOXIDE.get(), 200), 300, 8e5);
        h.assertTrue(valve.port(Direction.WEST).fill(feed, EXECUTE) == 1000, "The valve takes the tail gas");
        valve.tick();
        var out = valve.port(Direction.EAST).drain(4000, IFluidHandler.FluidAction.SIMULATE);
        h.assertTrue(MixtureHelper.isMixture(out) && out.getAmount() == 1000, "The whole mixture leaves: " + out);
        h.assertTrue(FluidState.pascal(out) <= GasHolderBlockEntity.PRESSURE && FluidState.kelvin(out) < 300 && FluidState.kelvin(out) > 280,
            "Outlet " + FluidState.pascal(out) + " Pa " + FluidState.kelvin(out) + " K");
        h.assertTrue(MixtureHelper.extractContents(out).amounts().equals(MixtureHelper.extractContents(feed).amounts()), "Composition kept: " + MixtureHelper.extractContents(out).amounts());
        var burnerAt = new BlockPos(5, 2, 5);
        h.setBlock(burnerAt, AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.SMOULDERING));
        var burner = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(burnerAt), Direction.DOWN);
        var drained = valve.port(Direction.EAST).drain(4000, EXECUTE);
        h.assertTrue(burner.fill(drained, EXECUTE) == 1000 && burner.getFluidInTank(0).getAmount() == 800,
            "The burner takes the throttled tail gas whole, burns its CO and H2 and lets the CO2 ride: " + burner.getFluidInTank(0).getAmount());
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void theIronFtTowerRunsOnAWashedCarbonMonoxideHydrogenMixtureAndTheSurplusLeavesTheTop(GameTestHelper h) {
        var ft = ReactionTowerGameTests.tower(h.getLevel(), h.absolutePos(new BlockPos(5, 3, 5)), 3, CEItems.IRON_FT_CATALYST_CORE.toStack());
        h.runAfterDelay(5, () -> {
            ReactionTowerGameTests.heat(ft);
            var feed = FluidState.with(mixture(CEProcessFluids.CARBON_MONOXIDE.get(), 600, CEFluids.HYDROGEN_GAS.get(), 1000, CEProcessFluids.CARBON_DIOXIDE.get(), 200), 293.15, 2e6);
            var port = ReactionTowerGameTests.port(ft);
            int taken = port.fill(feed, EXECUTE);
            h.assertTrue(taken == 1800, "The tower takes the whole washed mixture: " + taken + " " + ft.tank(0) + " " + ft.tank(1));
            h.assertTrue(ft.tank(0).getAmount() == 500 && ft.tank(1).getAmount() == 1000,
                "It takes carbon monoxide and hydrogen 1 : 2, two batches: " + ft.tank(0).getAmount() + " CO " + ft.tank(1).getAmount() + " H2");
            for (int i = 0; i < 40; i++) ft.process(10);
            int crude = 0;
            for (int i = 0; i < 4; i++) if (ft.tank(i).is(CEProcessFluids.SYNTHETIC_CRUDE_OIL.get())) crude += ft.tank(i).getAmount();
            h.assertTrue(ft.tank(0).isEmpty() && ft.tank(1).isEmpty() && crude == 1000, "The feed is spent into synthetic crude: " + crude + " " + ft.status() + " " + ft.tank(0) + " " + ft.tank(1) + " " + ft.tank(2) + " " + ft.tank(3));
            var top = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, ft.getBlockPos().offset(-1, 2, 0), Direction.WEST);
            var surplus = MixtureHelper.extractContents(top.drain(Integer.MAX_VALUE, EXECUTE)).amounts();
            h.assertTrue(surplus.getOrDefault(BuiltInRegistries.FLUID.getKey(CEProcessFluids.CARBON_MONOXIDE.get()), 0) == 100
                && surplus.getOrDefault(BuiltInRegistries.FLUID.getKey(CEProcessFluids.CARBON_DIOXIDE.get()), 0) == 200 && surplus.size() == 2,
                "The surplus carbon monoxide and the carbon dioxide leave by the top: " + surplus);
            h.succeed();
        });
    }

    @GameTest(template = "test_rbmk", timeoutTicks = 100)
    public static void aGasHolderTakesASecondGasAndGivesTheMixture(GameTestHelper h) {
        var holder = GasBellGameTests.build(h.getLevel(), h.absolutePos(GasBellGameTests.BASE), 3, 3);
        var port = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, holder.getBlockPos(), Direction.DOWN);
        var nitrogen = FluidState.with(new FluidStack(CEFluids.NITROGEN_GAS.get(), 1000), 293.15, GasHolderBlockEntity.PRESSURE);
        var hydrogen = FluidState.with(new FluidStack(CEFluids.HYDROGEN_GAS.get(), 3000), 293.15, GasHolderBlockEntity.PRESSURE);
        h.assertTrue(port.fill(nitrogen, EXECUTE) == 1000 && port.fill(hydrogen, EXECUTE) == 3000, "The holder takes nitrogen, then hydrogen: " + holder.gas().getFluid());
        var stored = holder.gas().getFluid();
        h.assertTrue(MixtureHelper.isMixture(stored) && stored.getAmount() == 4000 && amountOf(stored, CEFluids.NITROGEN_GAS.get()) == 1000 && amountOf(stored, CEFluids.HYDROGEN_GAS.get()) == 3000,
            "One mixture of 1 : 3 is held: " + MixtureHelper.extractContents(stored).amounts());
        var out = port.drain(4000, EXECUTE);
        h.assertTrue(MixtureHelper.isMixture(out) && out.getAmount() == 4000 && amountOf(out, CEFluids.HYDROGEN_GAS.get()) == 3000 && holder.gas().isEmpty(),
            "It gives the 1 : 3 mixture: " + out);
        h.succeed();
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void theCompressorSuctionJoinsNitrogenAndHydrogenFromTwoPortsAndCompressesTheMixture(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos centre = h.absolutePos(new BlockPos(10, 3, 10));
        Direction facing = Direction.NORTH;
        CentrifugalTurbomachineBlock.place(level, centre, facing);
        var machine = (CentrifugalTurbomachineBlockEntity) level.getBlockEntity(centre);
        var eye = level.getCapability(Capabilities.FluidHandler.BLOCK, CentrifugalTurbomachineBlock.cell(centre, facing, 0, 0, -1), facing);
        var nozzle = level.getCapability(Capabilities.FluidHandler.BLOCK, CentrifugalTurbomachineBlock.cell(centre, facing, -1, 1, -1), Direction.UP);
        var backNozzle = level.getCapability(Capabilities.FluidHandler.BLOCK, CentrifugalTurbomachineBlock.cell(centre, facing, -1, 1, 1), Direction.UP);
        var nitrogen = FluidState.with(new FluidStack(CEFluids.NITROGEN_GAS.get(), 200), 300, FluidState.ATMOSPHERIC_PA);
        var hydrogen = FluidState.with(new FluidStack(CEFluids.HYDROGEN_GAS.get(), 600), 300, FluidState.ATMOSPHERIC_PA);
        h.assertTrue(eye != null && nozzle != null && eye.fill(nitrogen, EXECUTE) == 200 && nozzle.fill(hydrogen, EXECUTE) == 600, "The eye takes the nitrogen and the nozzle beside it the hydrogen");
        var suction = machine.inlet().getFluid();
        h.assertTrue(MixtureHelper.isMixture(suction) && amountOf(suction, CEFluids.NITROGEN_GAS.get()) == 200 && amountOf(suction, CEFluids.HYDROGEN_GAS.get()) == 600,
            "The suction holds one 1 : 3 mixture: " + suction);
        BlockPos shaft = CentrifugalTurbomachineBlock.cell(centre, facing, 0, 0, 2), motor = CentrifugalTurbomachineBlock.cell(centre, facing, 0, 0, 3);
        level.setBlock(shaft, AllBlocks.SHAFT.getDefaultState().setValue(RotatedPillarKineticBlock.AXIS, facing.getAxis()), 3);
        level.setBlock(motor, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(DirectionalKineticBlock.FACING, facing), 3);
        ((CreativeMotorBlockEntity) level.getBlockEntity(motor)).generatedSpeed.setValue(256);
        h.runAfterDelay(30, () -> {
            var outlet = machine.outlet().getFluid();
            double ratio = FluidState.pascal(outlet) / FluidState.ATMOSPHERIC_PA;
            int n2 = amountOf(outlet, CEFluids.NITROGEN_GAS.get()), h2 = amountOf(outlet, CEFluids.HYDROGEN_GAS.get());
            h.assertTrue(MixtureHelper.isMixture(outlet) && n2 > 0 && Math.abs(h2 - 3 * n2) <= 3, "The outlet is a mixture in the fed 1 : 3 ratio: " + n2 + " N2, " + h2 + " H2");
            h.assertTrue(n2 + h2 + machine.inlet().getFluidAmount() == 800, "No gas is lost: " + n2 + " + " + h2 + " + " + machine.inlet().getFluidAmount());
            h.assertTrue(ratio > 10, "The mixture, not hydrogen alone, sets the pressure ratio: " + ratio);
            h.assertTrue(backNozzle.fill(nitrogen, FluidAction.SIMULATE) == 0, "The nozzle on the driven side stays shut");
            h.succeed();
        });
    }
}
