package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.basin.BasinRecipe;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.createkombinat.CreateKombinat;
import net.createkombinat.registry.CEBuildingMaterials;
import net.createkombinat.registry.CESharedChemicals;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BuildingMaterialsGameTests {
    private BuildingMaterialsGameTests() { }

    private static BasinBlockEntity basin(GameTestHelper h, BlockPos at) {
        h.setBlock(at, AllBlocks.BASIN.get());
        return (BasinBlockEntity) h.getBlockEntity(at);
    }

    private static Recipe<?> recipe(GameTestHelper h, String name) {
        return h.getLevel().getRecipeManager().byKey(CreateKombinat.location(name)).orElseThrow().value();
    }

    private static void insert(GameTestHelper h, BasinBlockEntity basin, ItemStack stack) {
        h.assertTrue(ItemHandlerHelper.insertItemStacked(basin.getInputInventory(), stack, false).isEmpty(), "The real basin accepts " + stack);
    }

    private static int count(IItemHandler inventory) {
        int count = 0;
        for (int slot = 0; slot < inventory.getSlots(); slot++) count += inventory.getStackInSlot(slot).getCount();
        return count;
    }

    @GameTest(template = "test_reactor")
    public static void clinkerNeedsSuperheatAndTheBasinCommitsOnce(GameTestHelper h) {
        BlockPos pos = new BlockPos(2, 2, 2);
        var basin = basin(h, pos);
        var kiln = recipe(h, "mixing/cement_clinker");
        insert(h, basin, new ItemStack(Items.CALCITE, 4));insert(h, basin, new ItemStack(Items.CLAY_BALL));
        insert(h, basin, new ItemStack(Items.SAND));insert(h, basin, new ItemStack(Items.IRON_NUGGET));
        h.setBlock(pos.below(), AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.KINDLED));
        h.assertTrue(!BasinRecipe.apply(basin, kiln) && count(basin.getInputInventory()) == 7,
            "Ordinary heat cannot sinter clinker and does not consume the raw meal");
        h.setBlock(pos.below(), AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.SEETHING));
        basin.tick();
        h.assertTrue(BasinRecipe.match(basin, kiln) && count(basin.getInputInventory()) == 7 && count(basin.getOutputInventory()) == 0,
            "Matching the recipe simulates without producing or consuming clinker");
        h.assertTrue(BasinRecipe.apply(basin, kiln) && count(basin.getInputInventory()) == 0 && count(basin.getOutputInventory()) == 4,
            "Superheated Create processing converts one finite charge into four clinker nodules");
        h.assertTrue(!BasinRecipe.apply(basin, kiln) && count(basin.getOutputInventory()) == 4, "An exhausted charge cannot run twice");
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void cementUsesRealBasinPorts(GameTestHelper h) {
        var cementBasin = basin(h, new BlockPos(2, 2, 2));
        insert(h, cementBasin, new ItemStack(CEBuildingMaterials.GROUND_CLINKER.get(), 8));
        insert(h, cementBasin, new ItemStack(CESharedChemicals.GYPSUM.get()));
        h.assertTrue(BasinRecipe.apply(cementBasin, recipe(h, "mixing/cement_powder")) && count(cementBasin.getOutputInventory()) == 8,
            "Ground clinker and the existing gypsum become eight binder portions");
        h.succeed();
    }
}
