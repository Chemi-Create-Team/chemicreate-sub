package net.createkombinat.gametest;

import java.util.ArrayList;
import java.util.List;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.crusher.AbstractCrushingRecipe;
import com.simibubi.create.content.processing.recipe.StandardProcessingRecipe;
import net.createkombinat.CreateKombinat;
import net.createkombinat.registry.CEItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RockMineralGameTests {
    private static final int TRIALS = 20000;

    private static StandardProcessingRecipe<?> recipe(GameTestHelper h, String id) {
        return (StandardProcessingRecipe<?>) h.getLevel().getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.parse(id)).orElseThrow().value();
    }

    private static float chance(GameTestHelper h, String id, Item item) {
        for (var output : recipe(h, id).getRollableResults()) if (output.getStack().is(item)) return output.getChance();
        return -1;
    }

    private static void keeps(GameTestHelper h, String id, Item item, float chance) {
        h.assertTrue(chance(h, id, item) == chance, id + " keeps " + item + " at " + chance + ", found " + chance(h, id, item));
    }

    @GameTest(template = "test_fractionation")
    public static void overriddenRockRecipesKeepCreateOutputsAndAddByProducts(GameTestHelper h) {
        keeps(h, "create:milling/granite", Items.RED_SAND, 1);
        keeps(h, "create:milling/andesite", Items.COBBLESTONE, 1);
        for (var id : List.of("create:milling/granite", "create:milling/andesite")) {
            keeps(h, id, CEItems.POTASSIUM_MINERAL_POWDER.get(), .08f);
            keeps(h, id, CEItems.MAGNESIUM_MINERAL_POWDER.get(), .02f);
        }
        for (var id : List.of("create:crushing/diorite", "create:crushing/diorite_recycling")) {
            keeps(h, id, Items.QUARTZ, .25f);
            keeps(h, id, CEItems.PHOSPHATE_MINERAL_POWDER.get(), .08f);
            keeps(h, id, CEItems.CALCIUM_MINERAL_POWDER.get(), .02f);
            keeps(h, id, BuiltInRegistries.ITEM.get(CreateKombinat.location("asbestos")), .1f);
            h.assertTrue(recipe(h, id).getProcessingDuration() == 350, id + " keeps its 350 ticks");
        }
        for (var id : List.of("create:crushing/tuff", "create:crushing/tuff_recycling")) {
            keeps(h, id, Items.FLINT, .25f);
            keeps(h, id, Items.GOLD_NUGGET, .1f);
            keeps(h, id, Items.IRON_NUGGET, .1f);
            keeps(h, id, CEItems.PHOSPHATE_MINERAL_POWDER.get(), .08f);
            keeps(h, id, CEItems.CALCIUM_MINERAL_POWDER.get(), .02f);
            h.assertTrue(recipe(h, id).getProcessingDuration() == 350, id + " keeps its 350 ticks");
        }
        h.assertTrue(recipe(h, "create:milling/granite").getProcessingDuration() == 200, "Granite keeps its 200 ticks");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void millstoneAndCrushingWheelsYieldTheByProductsAtTheirRates(GameTestHelper h) {
        var cases = List.of(
            new Object[]{AllRecipeTypes.MILLING, Items.GRANITE, CEItems.POTASSIUM_MINERAL_POWDER.get(), CEItems.MAGNESIUM_MINERAL_POWDER.get()},
            new Object[]{AllRecipeTypes.MILLING, Items.ANDESITE, CEItems.POTASSIUM_MINERAL_POWDER.get(), CEItems.MAGNESIUM_MINERAL_POWDER.get()},
            new Object[]{AllRecipeTypes.CRUSHING, Items.TUFF, CEItems.PHOSPHATE_MINERAL_POWDER.get(), CEItems.CALCIUM_MINERAL_POWDER.get()},
            new Object[]{AllRecipeTypes.CRUSHING, Items.DIORITE, CEItems.PHOSPHATE_MINERAL_POWDER.get(), CEItems.CALCIUM_MINERAL_POWDER.get()});
        var random = RandomSource.create(20240611L);
        for (var c : cases) {
            var type = (AllRecipeTypes) c[0];
            RecipeInput input = new SingleRecipeInput(new ItemStack((Item) c[1]));
            var matches = h.getLevel().getRecipeManager().getRecipesFor(type.getType(), input, h.getLevel());
            h.assertTrue(!matches.isEmpty(), c[1] + " has a " + type + " recipe");
            var recipe = (AbstractCrushingRecipe) matches.getFirst().value();
            int major = 0, minor = 0;
            for (int i = 0; i < TRIALS; i++)
                for (var stack : recipe.rollResults(random)) {
                    if (stack.is((Item) c[2])) major += stack.getCount();
                    if (stack.is((Item) c[3])) minor += stack.getCount();
                }
            h.assertTrue(Math.abs(major / (double) TRIALS - .08) < .012, c[1] + " gives about 8% " + c[2] + ", got " + major / (double) TRIALS);
            h.assertTrue(Math.abs(minor / (double) TRIALS - .02) < .008, c[1] + " gives about 2% " + c[3] + ", got " + minor / (double) TRIALS);
        }
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void dioriteCrushingHasOneOutcomeAndTheAsbestosRecipeIsGone(GameTestHelper h) {
        var recipes = h.getLevel().getRecipeManager().getRecipesFor(AllRecipeTypes.CRUSHING.getType(), new SingleRecipeInput(new ItemStack(Items.DIORITE)), h.getLevel());
        var outcomes = new ArrayList<String>();
        for (var holder : recipes) {
            var crushing = (AbstractCrushingRecipe) (Object) holder.value();
            var outputs = new ArrayList<String>();
            for (var output : crushing.getRollableResults()) outputs.add(output.getStack().getItem() + "@" + output.getChance());
            outputs.sort(null);
            outcomes.add(outputs + "/" + crushing.getProcessingDuration());
        }
        h.assertTrue(!outcomes.isEmpty() && outcomes.stream().distinct().count() == 1, "Every diorite crushing recipe gives the same outcome: " + outcomes);
        h.assertTrue(h.getLevel().getRecipeManager().byKey(CreateKombinat.location("crushing/diorite_to_asbestos")).isEmpty(), "The separate asbestos recipe is removed");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void mineralPowdersHaveTagsAndEveryDownstreamRecipeOutputsAsSpecified(GameTestHelper h) {
        for (var name : List.of("potassium", "phosphate", "magnesium", "calcium")) {
            var item = BuiltInRegistries.ITEM.get(CreateKombinat.location(name + "_mineral_powder"));
            var stack = new ItemStack(item);
            h.assertTrue(stack.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, net.minecraft.resources.ResourceLocation.parse("c:dusts/" + name + "_mineral_powder")))
                && stack.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, CreateKombinat.location("fertilizer_minerals"))), name + " powder is tagged");
        }
        h.assertTrue(new ItemStack(Items.CALCITE).is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, CreateKombinat.location("calcium_sources")))
            && CEItems.CALCIUM_MINERAL_POWDER.toStack().is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, CreateKombinat.location("calcium_sources"))), "Calcite and calcium powder both feed phosphate fertilizer");

        var potash = recipe(h, CreateKombinat.MOD_ID + ":mixing/potash_from_potassium_powder");
        h.assertTrue(potash.getIngredients().size() == 2 && potash.getFluidIngredients().getFirst().amount() == 250
            && chance(h, CreateKombinat.MOD_ID + ":mixing/potash_from_potassium_powder", CEItems.POTASH.get()) == 1
            && chance(h, CreateKombinat.MOD_ID + ":mixing/potash_from_potassium_powder", BuiltInRegistries.ITEM.get(CreateKombinat.location("tailings_mud"))) == .5f, "Two potassium powders and 250 mB water give potash and some tailings mud");

        var acid = recipe(h, CreateKombinat.MOD_ID + ":pressure_reaction/phosphate_acidulation_mineral");
        h.assertTrue(acid.getIngredients().size() == 2 && acid.getFluidIngredients().size() == 2 && acid.getFluidResults().getFirst().getAmount() == 1000
            && acid.getRollableResults().getFirst().getStack().is(BuiltInRegistries.ITEM.get(CreateKombinat.location("gypsum"))) && acid.getRollableResults().getFirst().getStack().getCount() == 2,
            "Two phosphate powders, sulfuric acid and water give 1000 mB phosphoric acid and 2 gypsum");

        var magnesium = recipe(h, CreateKombinat.MOD_ID + ":pressure_reaction/magnesium_sulfate");
        h.assertTrue(magnesium.getIngredients().size() == 1 && magnesium.getFluidIngredients().getFirst().amount() == 250
            && magnesium.getRollableResults().getFirst().getStack().is(CEItems.MAGNESIUM_SULFATE.get()), "A magnesium powder and 250 mB sulfuric acid give magnesium sulfate");

        var premium = recipe(h, CreateKombinat.MOD_ID + ":mixing/npk_fertilizer_premium");
        h.assertTrue(premium.getIngredients().size() == 4 && premium.getRollableResults().getFirst().getStack().is(CEItems.NPK_FERTILIZER.get())
            && premium.getRollableResults().getFirst().getStack().getCount() == 3, "The premium blend makes three NPK fertilizers");
        h.assertTrue(recipe(h, CreateKombinat.MOD_ID + ":mixing/npk_fertilizer").getRollableResults().getFirst().getStack().getCount() == 2, "The ordinary NPK recipe still makes two");
        h.succeed();
    }
}
