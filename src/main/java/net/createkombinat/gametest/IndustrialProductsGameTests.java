package net.createkombinat.gametest;

import com.simibubi.create.content.fluids.spout.FillingBySpout;
import net.createkombinat.CreateKombinat;
import net.createkombinat.chemistry.DistillationProfile;
import net.createkombinat.registry.CEChlorAlkali;
import net.createkombinat.registry.CEItems;
import net.createkombinat.registry.CEProcessFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static net.createkombinat.gametest.DownstreamMaterialsGameTests.fill;
import static net.createkombinat.gametest.DownstreamMaterialsGameTests.insert;
import static net.createkombinat.gametest.DownstreamMaterialsGameTests.stack;
import static net.createkombinat.gametest.DownstreamMaterialsGameTests.take;
import static net.createkombinat.gametest.DownstreamMaterialsGameTests.tick;
import static net.createkombinat.gametest.DownstreamMaterialsGameTests.vessel;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public final class IndustrialProductsGameTests {
    private static final List<String> KELP_ALTERNATIVES = List.of("andesite_funnel", "andesite_tunnel", "belt_connector", "brass_funnel",
        "brass_tunnel", "elevator_pulley", "hose_pulley", "spout");

    @GameTest(template = "test_fractionation")
    public static void syntheticLatexBecomesRubberSheetAndReplacesKelp(GameTestHelper h) {
        var vessel = vessel(h, new BlockPos(4, 3, 4));
        var port = vessel.port(Direction.NORTH);
        fill(h, port, stack(CEProcessFluids.BUTADIENE.get(), 300));
        fill(h, port, stack(CEProcessFluids.STYRENE.get(), 100));
        fill(h, port, stack(Fluids.WATER, 500));
        tick(vessel);
        take(h, port, CEProcessFluids.SYNTHETIC_LATEX.get(), 900);

        fill(h, port, stack(CEProcessFluids.SYNTHETIC_LATEX.get(), 900));
        fill(h, port, stack(CEChlorAlkali.BRINE.get(), 100));
        tick(vessel);
        take(h, vessel.itemPort(), CEItems.SYNTHETIC_RUBBER.get(), 4);
        take(h, port, Fluids.WATER, 600);

        var sheet = recipe(h, "compacting/synthetic_rubber_sheet");
        var result = sheet.getResultItem(h.getLevel().registryAccess());
        h.assertTrue(result.is(CEItems.SYNTHETIC_RUBBER_SHEET.get()) && result.getCount() == 8
            && sheet.getIngredients().size() == 3, "Two raw rubber and sulfur compact into eight sheets");

        for (String name : KELP_ALTERNATIVES) {
            var alternative = recipe(h, "kelp_alternatives/" + name).getResultItem(h.getLevel().registryAccess());
            var mirrored = create(h, name).getResultItem(h.getLevel().registryAccess());
            h.assertTrue(ItemStack.isSameItemSameComponents(alternative, mirrored) && alternative.getCount() == mirrored.getCount(),
                "The sheet recipe for " + name + " gives " + mirrored + "; got " + alternative);
        }
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void swiftnessExtractSplitsIntoPotionsAndBottles(GameTestHelper h) {
        var ethanol = BuiltInRegistries.FLUID.get(ResourceLocation.parse("createdieselgenerators:ethanol"));
        var vessel = vessel(h, new BlockPos(4, 3, 4));
        var port = vessel.port(Direction.NORTH);
        insert(h, vessel.itemPort(), new ItemStack(Items.NETHER_WART));
        insert(h, vessel.itemPort(), new ItemStack(Items.SUGAR));
        fill(h, port, stack(ethanol, 250));
        fill(h, port, stack(Fluids.WATER, 750));
        tick(vessel);
        take(h, port, CEProcessFluids.SWIFTNESS_EXTRACT.get(), 1000);

        var profile = DistillationProfile.fraction("distill_swiftness_extract");
        int height = DistillationProfile.requiredHeight("distill_swiftness_extract");
        var column = DistillationGameTests.build(h.getLevel(), h.absolutePos(new BlockPos(10, 3, 4)), 1, height);
        fill(h, DistillationGameTests.inlet(column, DistillationProfile.feedLayer(height)), stack(CEProcessFluids.SWIFTNESS_EXTRACT.get(), 1000));
        DistillationGameTests.run(column, profile.ticks() + 10);
        var expected = List.of(Potions.SWIFTNESS, Potions.STRONG_SWIFTNESS);
        var amounts = List.of(600, 200);
        h.assertTrue(profile.outputs().size() == 3, "The column row has three cuts");
        drain(h, DistillationGameTests.outlet(column, DistillationProfile.fractionLayer(1, height, 3)), profile.outputs().get(0), 200);
        for (int i = 0; i < 2; i++) {
            var cut = profile.outputs().get(i + 1);
            var made = drain(h, DistillationGameTests.outlet(column, DistillationProfile.fractionLayer(i + 2, height, 3)), cut, amounts.get(i));
            h.assertTrue(potion(made, expected.get(i)), "Cut " + (i + 1) + " keeps its potion components; got " + made);
        }

        var stabilizer = vessel(h, new BlockPos(16, 3, 4));
        var stabilizerPort = stabilizer.port(Direction.NORTH);
        fill(h, stabilizerPort, potion(Potions.SWIFTNESS, 1000));
        insert(h, stabilizer.itemPort(), new ItemStack(Items.REDSTONE));
        tick(stabilizer);
        var long_ = drain(h, stabilizerPort, potion(Potions.LONG_SWIFTNESS, 1000), 1000);
        h.assertTrue(potion(long_, Potions.LONG_SWIFTNESS), "Redstone stabilizes the potion; got " + long_);

        var swiftness = potion(Potions.SWIFTNESS, 1000);
        var bottle = new ItemStack(Items.GLASS_BOTTLE);
        int required = FillingBySpout.getRequiredAmountForItem(h.getLevel(), bottle, swiftness);
        h.assertTrue(required > 0 && required <= 1000, "The spout fills a glass bottle from the potion fluid; needs " + required);
        var filled = FillingBySpout.fillItem(h.getLevel(), required, bottle, swiftness.copy());
        var contents = filled.get(DataComponents.POTION_CONTENTS);
        h.assertTrue(filled.is(Items.POTION) && contents != null && contents.is(Potions.SWIFTNESS), "The bottle holds swiftness; got " + filled);
        h.succeed();
    }

    private static Recipe<?> recipe(GameTestHelper h, String name) {
        return DownstreamMaterialsGameTests.recipe(h, name);
    }

    private static Recipe<?> create(GameTestHelper h, String name) {
        for (String folder : List.of("kinetics", "logistics")) {
            var found = h.getLevel().getRecipeManager().byKey(ResourceLocation.parse("create:crafting/" + folder + "/" + name));
            if (found.isPresent()) return found.get().value();
        }
        throw new AssertionError("Missing Create recipe " + name);
    }

    private static FluidStack potion(Holder<Potion> potion, int amount) {
        var fluid = new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse("create:potion")), amount);
        fluid.set(DataComponents.POTION_CONTENTS, new PotionContents(potion));
        return fluid;
    }

    private static boolean potion(FluidStack fluid, Holder<Potion> potion) {
        var contents = fluid.get(DataComponents.POTION_CONTENTS);
        return contents != null && contents.is(potion);
    }

    /** Drains exactly the given fluid with its data components; the request fluid's own amount is replaced. */
    private static FluidStack drain(GameTestHelper h, IFluidHandler port, FluidStack fluid, int amount) {
        var request = fluid.copyWithAmount(amount + 1);
        var made = port.drain(request, SIMULATE);
        h.assertTrue(!made.isEmpty() && made.getAmount() == amount, "Expected " + amount + " of " + fluid + "; got " + made);
        return port.drain(made, EXECUTE);
    }
}
