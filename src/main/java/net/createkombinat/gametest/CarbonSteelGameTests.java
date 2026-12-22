package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.mixer.MixingRecipe;
import com.simibubi.create.content.processing.basin.*;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.recipe.StandardProcessingRecipe;
import net.createkombinat.CreateKombinat;
import net.createkombinat.registry.CEItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class CarbonSteelGameTests {
    @GameTest(template = "test_empty")
    public static void coalAndCharcoalHaveOneUnambiguousPowderRecipePerMachine(GameTestHelper h) {
        for (var fuel : new Item[]{Items.COAL, Items.CHARCOAL}) for (var type : new AllRecipeTypes[]{AllRecipeTypes.MILLING, AllRecipeTypes.CRUSHING}) {
            var recipes = h.getLevel().getRecipeManager().getRecipes().stream()
                .filter(holder -> holder.value().getType() == type.getType() && holder.value().getIngredients().size() == 1 && holder.value().getIngredients().getFirst().test(fuel.getDefaultInstance())).toList();
            h.assertTrue(recipes.size() == 1, "Coal and charcoal select exactly one recipe per machine: " + type + " / " + fuel + " / " + recipes);
            var recipe = (StandardProcessingRecipe<?>) recipes.getFirst().value();var output = recipe.rollResults(h.getLevel().random);
            h.assertTrue(output.size() == 1 && output.getFirst().is(CEItems.CARBON_POWDER.get()) && output.getFirst().getCount() == 1, "One fuel makes one carbon powder, without the replaced dye output");
        }
        h.assertTrue(!BuiltInRegistries.ITEM.containsKey(CreateKombinat.location("puddled_iron")) && !BuiltInRegistries.ITEM.containsKey(CreateKombinat.location("incomplete_puddled_iron")), "Both obsolete puddled-iron items are unregistered");h.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 60)
    public static void pentlanditeAndChromiteBecomeStainlessSteelInTheBasinAlone(GameTestHelper h) {
        var pos = new BlockPos(4, 2, 4);h.setBlock(pos, AllBlocks.BASIN.get());h.setBlock(pos.above(2), AllBlocks.MECHANICAL_MIXER.get());
        h.runAfterDelay(5, () -> {
            var basin = (BasinBlockEntity) h.getBlockEntity(pos);
            // Each step: the recipe, its burner heat, its charge and the one product it must pay.
            record Step(String recipe, BlazeBurnerBlock.HeatLevel heat, ItemStack[] charge, Item product, int count) { }
            Item iron = Items.IRON_INGOT, carbon = CEItems.CARBON_POWDER.get(), crushedNickel = com.simibubi.create.AllItems.CRUSHED_NICKEL.get(), oxide = item("nickel_oxide"),
                nickel = item("nickel_ingot"), chromite = item("chromite"), ferrochrome = item("ferrochrome"), stainless = CEItems.STAINLESS_STEEL_INGOT.get();
            var steps = new Step[]{
                new Step("mixing/nickel_oxide_roasted_in_air", BlazeBurnerBlock.HeatLevel.KINDLED, new ItemStack[]{new ItemStack(crushedNickel)}, oxide, 1),
                new Step("mixing/nickel_ingot_reduced_with_carbon", BlazeBurnerBlock.HeatLevel.SEETHING, new ItemStack[]{new ItemStack(oxide), new ItemStack(carbon)}, nickel, 1),
                new Step("mixing/ferrochrome", BlazeBurnerBlock.HeatLevel.SEETHING, new ItemStack[]{new ItemStack(chromite, 2), new ItemStack(carbon, 2)}, ferrochrome, 2)};
            for (var step : steps) {
                h.setBlock(pos.below(), AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL, step.heat()));basin.tick();
                var input = basin.getInputInventory();var output = basin.getOutputInventory();
                for (int slot = 0; slot < input.getSlots(); slot++) input.extractItem(slot, 64, false);
                for (int slot = 0; slot < output.getSlots(); slot++) output.extractItem(slot, 64, false);
                for (int slot = 0; slot < step.charge().length; slot++) input.insertItem(slot, step.charge()[slot].copy(), false);
                var recipe = (MixingRecipe) h.getLevel().getRecipeManager().byKey(CreateKombinat.location(step.recipe())).orElseThrow().value();
                h.assertTrue(BasinRecipe.apply(basin, recipe), "The basin runs " + step.recipe());
                int made = 0;for (int slot = 0; slot < output.getSlots(); slot++) if (output.getStackInSlot(slot).is(step.product())) made += output.getStackInSlot(slot).getCount();
                if (step.product() == oxide) {
                    int nuggets = 0;
                    for (int slot = 0; slot < output.getSlots(); slot++)
                        if (output.getStackInSlot(slot).is(Items.IRON_NUGGET)) nuggets += output.getStackInSlot(slot).getCount();
                    h.assertTrue(nuggets == 1, "Roasting crushed nickel also yields one iron nugget");
                }
                boolean spent = true;for (int slot = 0; slot < input.getSlots(); slot++) spent &= input.getStackInSlot(slot).isEmpty();
                h.assertTrue(made == step.count() && spent, step.recipe() + " spends its whole charge for " + step.count() + " " + step.product());
            }
            var input = basin.getInputInventory();
            for (int slot = 0; slot < input.getSlots(); slot++) input.extractItem(slot, 64, false);
            ItemStack[] charge = {new ItemStack(iron, 6), new ItemStack(ferrochrome, 2), new ItemStack(nickel)};
            for (int slot = 0; slot < charge.length; slot++) input.insertItem(slot, charge[slot], false);
            var alloy = (MixingRecipe) h.getLevel().getRecipeManager().byKey(CreateKombinat.location("mixing/stainless_steel_from_ferrochrome")).orElseThrow().value();
            h.assertTrue(BasinRecipe.apply(basin, alloy), "The basin melts stainless steel");
            var output = basin.getOutputInventory();int made = 0;
            for (int slot = 0; slot < output.getSlots(); slot++) if (output.getStackInSlot(slot).is(stainless)) made += output.getStackInSlot(slot).getCount();
            h.assertTrue(made == 6, "Nine ingots of charge make six stainless steel ingots: " + made);
            h.succeed();
        });
    }

    private static Item item(String id) { return BuiltInRegistries.ITEM.get(CreateKombinat.location(id)); }
}
