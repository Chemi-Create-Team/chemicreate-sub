package net.createkombinat.gametest;

import java.util.HashSet;
import java.util.List;
import com.simibubi.create.AllItems;
import net.createkombinat.CreateKombinat;
import net.createkombinat.item.FluidBottleHandler;
import net.createkombinat.registry.CECreativeModeTabs;
import net.createkombinat.registry.CEFluidBottles;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class BottleCatalogGameTests {
    @GameTest(template = "test_empty")
    public static void allSupportedFluidsHaveFilledNormalAndSplashBottles(GameTestHelper h) {
        var tab = CECreativeModeTabs.BASE.get();
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(h.getLevel().enabledFeatures(), true, h.getLevel().registryAccess()));
        var expected = new HashSet<Fluid>();
        for (var fluid : BuiltInRegistries.FLUID) {
            var stack = new FluidStack(fluid, FluidBottleHandler.CAPACITY);
            if (fluid.isSource(fluid.defaultFluidState()) && FluidBottleHandler.bottles(stack) && !FluidBottleHandler.honey(stack))
                expected.add(fluid);
        }
        for (var catalogue : List.of(tab.getDisplayItems(), tab.getSearchTabDisplayItems())) {
            for (var item : List.of(CEFluidBottles.FLUID_BOTTLE.get(), CEFluidBottles.SPLASH_FLUID_BOTTLE.get())) {
                var found = new HashSet<Fluid>();
                var subtypes = new HashSet<>();
                for (var bottle : catalogue) {
                    if (!bottle.is(item)) continue;
                    var fluid = FluidBottleHandler.contents(bottle);
                    h.assertTrue(fluid.getAmount() == FluidBottleHandler.CAPACITY && bottle.getCount() == 1,
                        "Each catalogue entry is a full single bottle: " + bottle);
                    h.assertTrue(found.add(fluid.getFluid()), "Duplicate bottle of " + fluid);
                    h.assertTrue(subtypes.add(bottle.get(CEFluidBottles.CONTENTS.get())), "Distinct JEI contents for " + fluid);
                    var handler = new FluidBottleHandler(new ItemStack(Items.GLASS_BOTTLE));
                    h.assertTrue(handler.fill(fluid, FluidAction.EXECUTE) == FluidBottleHandler.CAPACITY, "Bottle can actually be filled: " + fluid);
                    var filled = handler.getContainer();
                    if (item == CEFluidBottles.SPLASH_FLUID_BOTTLE.get())
                        filled = filled.transmuteCopy(item, 1);
                    h.assertTrue(ItemStack.isSameItemSameComponents(filled, bottle), "Catalogue matches the real filled item: " + fluid);
                }
                h.assertTrue(found.equals(expected), "All supported sources are included for " + item + ": " + found.size() + "/" + expected.size());
            }
        }
        System.out.println("Bottle catalogue: " + expected.size() + " custom fluids, " + 2 * expected.size() + " filled custom bottles");
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void dedicatedBottleTypesAndPotionVariantsArePresent(GameTestHelper h) {
        var tab = CECreativeModeTabs.BASE.get();
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(h.getLevel().enabledFeatures(), true, h.getLevel().registryAccess()));
        for (var catalogue : List.of(tab.getDisplayItems(), tab.getSearchTabDisplayItems())) {
            h.assertTrue(catalogue.stream().filter(stack -> stack.is(Items.HONEY_BOTTLE)).count() == 1, "Honey has its dedicated bottle");
            h.assertTrue(catalogue.stream().filter(stack -> stack.is(AllItems.BUILDERS_TEA.get())).count() == 1, "Tea has its dedicated bottle");
            for (var item : List.of(Items.POTION, Items.SPLASH_POTION)) {
                var contents = new HashSet<PotionContents>();
                for (var stack : catalogue) {
                    if (!stack.is(item)) continue;
                    var potion = stack.get(DataComponents.POTION_CONTENTS);
                    h.assertTrue(potion != null && potion.potion().isPresent() && contents.add(potion), "Unique filled potion: " + stack);
                }
                BuiltInRegistries.POTION.holders().forEach(potion ->
                    h.assertTrue(contents.contains(new PotionContents(potion)), "Missing potion " + potion));
                h.assertTrue(contents.size() == BuiltInRegistries.POTION.size(), "Exactly one variant per registered potion");
            }
        }
        System.out.println("Bottle catalogue: " + BuiltInRegistries.POTION.size() + " registered potions per form, honey and tea");
        h.succeed();
    }
}
