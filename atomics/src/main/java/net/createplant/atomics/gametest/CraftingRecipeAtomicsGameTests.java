package net.createplant.atomics.gametest;

import net.createplant.gametest.CraftingRecipeGameTests;
import net.createplant.gametest.SurvivalReachabilityGameTests;
import java.util.*;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllRecipeTypes;
import net.createplant.CreatePlant;
import net.createplant.registry.CEItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.neoforged.neoforge.gametest.*;
import static net.createplant.gametest.CraftingRecipeGameTests.*;
import com.simibubi.create.content.kinetics.mixer.MixingRecipe;
import com.simibubi.create.content.processing.recipe.HeatCondition;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.createplant.gametest.SurvivalReachabilityGameTests.has;

@GameTestHolder(CreatePlant.MOD_ID) @PrefixGameTestTemplate(false)
public class CraftingRecipeAtomicsGameTests {
    @GameTest(template = "test_reactor")
    public static void puddlingIsRemovedWhileIndustrialIronKeepsItsStandardRecipe(GameTestHelper h) {
        var manager = h.getLevel().getRecipeManager();
        var access = h.getLevel().registryAccess();
        var industrialIron = AllBlocks.INDUSTRIAL_IRON_BLOCK.asItem();
        var standard = manager.byKey(ResourceLocation.parse("create:industrial_iron_block_from_ingots_iron_stonecutting")).orElseThrow().value();
        h.assertTrue(standard.getType() == RecipeType.STONECUTTING && contains(standard, Items.IRON_INGOT)
            && standard.getResultItem(access).is(industrialIron) && standard.getResultItem(access).getCount() == 2,
            "Create's original one-iron-ingot to two-industrial-iron recipe is restored");
        h.assertTrue(manager.byKey(ResourceLocation.parse("create:weathered_iron_block_from_ingots_iron_stonecutting")).isPresent()
            && manager.byKey(CreatePlant.location("sequenced_assembly/industrial_iron_block")).isEmpty(),
            "Create's weathered recipe is restored and the replaced industrial-iron assembly is removed");
        for (String suffix : List.of("", "_with_flux")) for (String feed : List.of("iron_ore", "raw_iron"))
            h.assertTrue(manager.byKey(CreatePlant.location("mixing/puddled_iron_from_" + feed + suffix)).isEmpty(), "Puddling recipes are removed");

        var removed = CreatePlant.location("industrial_steel_stock");
        h.assertTrue(!BuiltInRegistries.ITEM.containsKey(removed), "The obsolete industrial steel stock is not registered");
        for (var holder : manager.getRecipes()) {
            var result = holder.value().getResultItem(access);
            h.assertTrue(result.isEmpty() || !BuiltInRegistries.ITEM.getKey(result.getItem()).equals(removed),
                holder.id() + " must not produce industrial_steel_stock");
            for (var ingredient : holder.value().getIngredients())
                for (var stack : ingredient.getItems())
                    h.assertTrue(!BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(removed),
                        holder.id() + " must not consume industrial_steel_stock");
        }
        h.succeed();
    }

}
