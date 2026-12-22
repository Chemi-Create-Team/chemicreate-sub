package net.createkombinat.gametest;

import java.util.HashSet;
import java.util.List;
import net.createkombinat.CreateKombinat;
import net.createkombinat.item.FluidBottleHandler;
import net.createkombinat.registry.CECreativeModeTabs;
import net.createkombinat.registry.CEFluidBottles;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
        var layout = ((net.createkombinat.registry.SectionedCreativeTab) tab).layoutItems();
        var normal = layout.stream().filter(s -> s.is(CEFluidBottles.FLUID_BOTTLE.get())).toList();
        var splash = layout.stream().filter(s -> s.is(CEFluidBottles.SPLASH_FLUID_BOTTLE.get())).toList();
        h.assertTrue(!normal.isEmpty() && normal.size() == splash.size()
            && layout.indexOf(normal.getLast()) < layout.indexOf(splash.getFirst()), "Bottle groups are contiguous and separate");
        for (int i = 0; i < normal.size(); i++)
            h.assertTrue(FluidBottleHandler.contents(normal.get(i)).is(FluidBottleHandler.contents(splash.get(i)).getFluid()),
                "Bottle groups use the same fluid order at index " + i);
        var upright = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
            net.minecraft.resources.ResourceLocation.parse("create:upright_on_belt"));
        for (var item : List.of(Items.GLASS_BOTTLE, CEFluidBottles.FLUID_BOTTLE.get(), CEFluidBottles.SPLASH_FLUID_BOTTLE.get()))
            h.assertTrue(item.getDefaultInstance().is(upright), "Upright on Create belts: " + item);
        var expected = new HashSet<Fluid>();
        for (var fluid : BuiltInRegistries.FLUID) {
            var stack = new FluidStack(fluid, FluidBottleHandler.CAPACITY);
            if (fluid.isSource(fluid.defaultFluidState()) && BuiltInRegistries.FLUID.getKey(fluid).getNamespace().equals(CreateKombinat.MOD_ID))
                expected.add(fluid);
        }
        for (var catalogue : List.of(tab.getDisplayItems(), tab.getSearchTabDisplayItems())) {
            h.assertTrue(catalogue.stream().noneMatch(stack -> stack.is(Items.GLASS_BOTTLE)), "The Kombinat catalogue only displays filled bottles");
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
    public static void oldEmptyReagentBottlesDeserializeAsGlassBottles(GameTestHelper h) {
        for (String namespace : List.of(CreateKombinat.MOD_ID, "create_heavy_indusstry", "create_refinery_n_reactors")) {
            var tag = new CompoundTag();
            tag.putString("id", namespace + ":reagent_bottle");
            tag.putInt("count", 3);
            var stack = ItemStack.parseOptional(h.getLevel().registryAccess(), tag);
            h.assertTrue(stack.is(Items.GLASS_BOTTLE) && stack.getCount() == 3, "Saved empty bottles become glass bottles: " + namespace);
        }
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void outsideFluidsCannotFillKombinatBottles(GameTestHelper h) {
        var handler = new FluidBottleHandler(new ItemStack(Items.GLASS_BOTTLE));
        for (var fluid : BuiltInRegistries.FLUID) {
            if (BuiltInRegistries.FLUID.getKey(fluid).getNamespace().equals(CreateKombinat.MOD_ID)) continue;
            h.assertTrue(handler.fill(new FluidStack(fluid, 250), FluidAction.EXECUTE) == 0, "Rejected external fluid " + fluid);
        }
        h.succeed();
    }
}
