package net.createplant.atomics.gametest;


import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.basin.BasinRecipe;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import net.createplant.CreatePlant;
import net.createplant.atomics.recipe.ContinuousFactoryRecipe;
import net.createplant.atomics.registry.CEContinuousFactory;
import net.createplant.atomics.registry.CEConverter;
import net.createplant.registry.CEItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;

@GameTestHolder(CreatePlant.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SteelworksGameTests {
    @GameTest(template = "test_fractionation", timeoutTicks = 120)
    public static void basinCompactingMixingAndCastingUseRealRecipes(GameTestHelper helper) {
        var ordinary = basin(helper, new BlockPos(3, 4, 5), HeatLevel.KINDLED);
        insert(ordinary, new ItemStack(Items.SAND, 2));
        insert(ordinary, CEItems.QUICKLIME.toStack());
        var bricks = recipe(helper, "compacting/silica_refractory_bricks");
        helper.assertTrue(!BasinRecipe.apply(ordinary, bricks), "Ordinary heat cannot make refractory bricks");
        var brickBasin = basin(helper, new BlockPos(5, 4, 5), HeatLevel.SEETHING);
        insert(brickBasin, new ItemStack(Items.SAND, 2));
        insert(brickBasin, CEItems.QUICKLIME.toStack());
        helper.assertTrue(BasinRecipe.apply(brickBasin, bricks)
            && brickBasin.getOutputInventory().getStackInSlot(0).is(CEConverter.SILICA_BRICKS_ITEM.get())
            && brickBasin.getOutputInventory().getStackInSlot(0).getCount() == 4,
            "The superheated press recipe consumes sand and lime and yields four bricks");

        var casting = basin(helper, new BlockPos(14, 4, 5), HeatLevel.NONE);
        insert(casting, new ItemStack(CEItems.STAINLESS_STEEL_INGOT.get(), 8));
        helper.assertTrue(BasinRecipe.apply(casting, recipe(helper, "compacting/cast_stainless_steel_slab")),
            "The existing mechanical press can compact stainless steel ingots into a slab with no extra heat");
        var cast = casting.getOutputInventory().getStackInSlot(0);
        var rolling = (ContinuousFactoryRecipe) recipe(helper, "continuous_processing/thick_stainless_plate");
        helper.assertTrue(cast.is(CEConverter.CAST_STAINLESS_STEEL_SLAB.get())
            && rolling.matches(new SingleRecipeInput(cast), helper.getLevel())
            && rolling.result().is(CEContinuousFactory.THICK_STAINLESS_PLATE.get()), "The slab goes directly into the tandem mill");
        helper.succeed();
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 40)
    public static void stainlessIsCompactedThenRolledIntoIngots(GameTestHelper helper) {
        var casting = basin(helper, new BlockPos(14, 4, 5), HeatLevel.NONE);
        insert(casting, new ItemStack(CEItems.STAINLESS_STEEL_INGOT.get(), 8));
        helper.assertTrue(BasinRecipe.apply(casting, recipe(helper, "compacting/cast_stainless_steel_slab")), "Stainless ingots compact in a basin");
        var slab = casting.getOutputInventory().getStackInSlot(0);
        helper.assertTrue(slab.is(CEConverter.CAST_STAINLESS_STEEL_SLAB.get()), "The result is a stainless slab");
        var rolling = (ContinuousFactoryRecipe) recipe(helper, "continuous_processing/stainless_steel_bar");
        helper.assertTrue(rolling.matches(new SingleRecipeInput(slab), helper.getLevel()) && rolling.result().is(CEItems.STAINLESS_STEEL_INGOT.get())
            && rolling.result().getCount() == 8, "The mill rolls the slab into eight stainless ingots");
        helper.succeed();
    }

    private static BasinBlockEntity basin(GameTestHelper helper, BlockPos pos, HeatLevel heat) {
        if (heat != HeatLevel.NONE) burner(helper, pos.below(), heat);
        helper.setBlock(pos, AllBlocks.BASIN.getDefaultState());
        return (BasinBlockEntity) helper.getBlockEntity(pos);
    }

    private static void burner(GameTestHelper helper, BlockPos pos, HeatLevel heat) {
        helper.setBlock(pos, AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL, heat));
    }

    private static void insert(BasinBlockEntity basin, ItemStack stack) {
        ItemHandlerHelper.insertItemStacked(basin.getInputInventory(), stack, false);
    }

    private static net.minecraft.world.item.crafting.Recipe<?> recipe(GameTestHelper helper, String path) {
        return helper.getLevel().getRecipeManager().byKey(CreatePlant.location(path)).orElseThrow().value();
    }
}
