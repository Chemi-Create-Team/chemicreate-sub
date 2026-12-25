package net.createkombinat.gametest;

import java.util.*;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.decoration.encasing.CasingBlock;
import com.simibubi.create.content.kinetics.deployer.ManualApplicationRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import net.createkombinat.CreateKombinat;
import net.createkombinat.chemistry.ProcessRecipe;
import net.createkombinat.recipe.PressureReactionRecipe;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CEBlocks;
import net.createkombinat.registry.CEChlorAlkali;
import net.createkombinat.registry.CEItems;
import net.createkombinat.registry.CEMetals;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;

/** The reviewed equipment recipes (tools/generate_crafting_recipes.py): no clashing grids, the mechanical crafter for the big machines, and no refined metal in what the refining needs. */
@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class CraftingRecipeGameTests {
    private static final List<String> ADVANCED = List.of("large_flywheel", "high_pressure_turbine_blade",
        "low_pressure_turbine_blade", "cooling_fan", "cubic_press");
    /** Everything the metal refining needs: stirred tank, the oxidation catalyst, absorption tower and electrolyzer. */
    private static final List<String> REFINING = List.of("stirred_tank", "large_absorption_tower",
        "oxidation_catalyst", "iron_catalyst", "stainless_steel_basin", "electrolysis_electrode_head", "asbestos_wrapped_electrode", "stainless_electrode_plate",
        "sulfur_dust", "stainless_steel_pipe");

    private static boolean ours(RecipeHolder<?> holder) { return holder.id().getNamespace().equals(CreateKombinat.MOD_ID); }
    private static Item item(String id) { return BuiltInRegistries.ITEM.get(CreateKombinat.location(id)); }
    private static CraftingInput grid(CraftingRecipe recipe) {
        List<ItemStack> items = new ArrayList<>();
        for (Ingredient ingredient : recipe.getIngredients()) items.add(ingredient.isEmpty() ? ItemStack.EMPTY : ingredient.getItems()[0]);
        return recipe instanceof ShapedRecipe shaped ? CraftingInput.of(shaped.getWidth(), shaped.getHeight(), items) : CraftingInput.of(3, 3, pad(items));
    }
    private static List<ItemStack> pad(List<ItemStack> items) { while (items.size() < 9) items.add(ItemStack.EMPTY);return items; }
    public static boolean contains(Recipe<?> recipe, Item item) {
        ItemStack stack = new ItemStack(item);
        return recipe.getIngredients().stream().anyMatch(ingredient -> ingredient.test(stack));
    }

    /** The game leaves out a recipe file it cannot read (a bad field, more inputs than the type takes) with only a log line; every one of ours must load. */
    @GameTest(template = "test_reactor")
    public static void everyRecipeFileOfTheModLoads(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var missing = new ArrayList<String>();
        for (var entry : server.getResourceManager().listResources("recipe", path -> path.getNamespace().equals(CreateKombinat.MOD_ID) && path.getPath().endsWith(".json")).entrySet()) {
            var file = entry.getKey();
            try (var reader = entry.getValue().openAsReader()) {
                if (com.google.gson.JsonParser.parseReader(reader).getAsJsonObject().has("neoforge:conditions")) continue;
            } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
            var id = ResourceLocation.fromNamespaceAndPath(file.getNamespace(), file.getPath().substring("recipe/".length(), file.getPath().length() - ".json".length()));
            if (server.getRecipeManager().byKey(id).isEmpty()) missing.add(id.toString());
        }
        h.assertTrue(missing.isEmpty(), "Recipe files the game refused to load: " + missing);
        h.succeed();
    }
    /** A tag no installed mod fills loads without error but can never be supplied; every input of ours must name an existing item or fluid. */
    @GameTest(template = "test_reactor")
    public static void everyRecipeInputOfTheModCanBeSupplied(GameTestHelper h) {
        var unsupplied = new ArrayList<String>();
        for (var holder : h.getLevel().getRecipeManager().getRecipes()) {
            if (!ours(holder)) continue;
            for (Ingredient ingredient : holder.value().getIngredients()) if (!ingredient.isEmpty() && ingredient.hasNoItems()) unsupplied.add(holder.id().toString());
            if (holder.value() instanceof ProcessingRecipe<?, ?> processing)
                for (var fluid : processing.getFluidIngredients()) if (fluid.ingredient().hasNoFluids()) unsupplied.add(holder.id().toString());
        }
        h.assertTrue(unsupplied.isEmpty(), "Recipe inputs that resolve to nothing: " + unsupplied);
        h.succeed();
    }
    @GameTest(template = "test_reactor")
    public static void obsoleteElectrolysisDefinitionIsGone(GameTestHelper h) {
        h.assertTrue(h.getLevel().getRecipeManager().byKey(CreateKombinat.location("electrolysis/water")).isEmpty(),
            "The live Basin process has no disconnected legacy water recipe");
        h.assertTrue(!BuiltInRegistries.RECIPE_SERIALIZER.containsKey(CreateKombinat.location("electrolysis")),
            "The unused electrolysis recipe type is no longer registered");
        h.succeed();
    }
    @GameTest(template = "test_reactor")
    public static void standaloneReactorDrivesAreGoneButTheVesselAndItsInternalsRemain(GameTestHelper h) {
        var manager = h.getLevel().getRecipeManager();
        for (String name : List.of("reactor_stirred", "reactor_vessel", "reactor_separator", "reactor_centrifuge")) {
            var id = CreateKombinat.location(name);
            h.assertTrue(!BuiltInRegistries.BLOCK.containsKey(id) && !BuiltInRegistries.ITEM.containsKey(id) && manager.byKey(id).isEmpty(),
                "The retired drive has no registered block, item or recipe: " + id);
        }
        for (String name : List.of("stirred_tank", "large_absorption_tower"))
            h.assertTrue(BuiltInRegistries.ITEM.containsKey(CreateKombinat.location(name)), "The current vessel, internal, tower or heat exchanger remains registered: " + name);
        h.assertTrue(manager.byKey(CreateKombinat.location("iron_tank")).isPresent() && manager.byKey(CreateKombinat.location("stirred_tank")).isPresent()
            && manager.byKey(CreateKombinat.location("stirred_tank_from_stainless_tank")).isEmpty(), "Iron and stirred tanks have their own recipes");
        h.succeed();
    }
    @GameTest(template = "test_reactor")
    public static void everyCraftingGridGivesOnlyItsOwnRecipe(GameTestHelper h) {
        var manager = h.getLevel().getRecipeManager();
        for (var holder : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
            if (!ours(holder)) continue;
            var matches = manager.getRecipesFor(RecipeType.CRAFTING, grid(holder.value()), h.getLevel());
            h.assertTrue(matches.size() == 1 && matches.get(0).id().equals(holder.id()), holder.id() + " shares its grid with " + matches.stream().map(RecipeHolder::id).toList());
        }
        var steel = item("stainless_steel_sheet").getDefaultInstance();
        var iron = AllItems.IRON_SHEET.asStack();
        var tank = item("iron_tank").getDefaultInstance();
        var fan = AllBlocks.ENCASED_FAN.asStack();
        var empty = ItemStack.EMPTY;
        checkTankRecipe(h, "iron_tank", List.of(
            empty, steel, empty,
            iron, Items.BARREL.getDefaultInstance(), iron,
            empty, steel, empty));
        checkTankRecipe(h, "stirred_tank", List.of(
            tank, empty, tank,
            tank, fan, tank,
            tank, tank, tank));
        checkTankRecipe(h, "covered_stirred_tank", List.of(
            tank, tank, tank,
            tank, fan, tank,
            tank, tank, tank));
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void stainlessPipeConversionsHaveDistinctInputs(GameTestHelper h) {
        var pipe = item("stainless_steel_pipe");
        var level = h.getLevel();
        for (int count : List.of(1, 2)) {
            var input = CraftingInput.of(count, 1, java.util.stream.IntStream.range(0, count).mapToObj(i -> pipe.getDefaultInstance()).toList());
            var matches = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, input, level);
            h.assertTrue(matches.size() == 1, "Expected one conversion for " + count + " pipes");
            var result = matches.getFirst().value().assemble(input, level.registryAccess());
            h.assertTrue(count == 1 ? result.is(item("stainless_steel_straight_pipe")) && result.getCount() == 1
                : result.is(item("narrow_pipe")) && result.getCount() == 8, "Unexpected conversion result: " + result);
        }
        h.succeed();
    }

    private static void checkTankRecipe(GameTestHelper h, String name, List<ItemStack> grid) {
        var input = CraftingInput.of(3, 3, grid);
        var recipe = h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, h.getLevel());
        h.assertTrue(recipe.isPresent() && recipe.get().id().equals(CreateKombinat.location(name)), "Crafting pattern for " + name);
        var result = recipe.orElseThrow().value().assemble(input, h.getLevel().registryAccess());
        h.assertTrue(result.is(item(name)) && result.getCount() == 1, "One crafted " + name);
    }

    @GameTest(template = "test_reactor")
    public static void theBigMachinesNeedTheMechanicalCrafter(GameTestHelper h) {
        var manager = h.getLevel().getRecipeManager();var access = h.getLevel().registryAccess();
        Set<Item> crafted = new HashSet<>(), mechanical = new HashSet<>();
        for (var holder : manager.getAllRecipesFor(RecipeType.CRAFTING)) if (ours(holder)) crafted.add(holder.value().getResultItem(access).getItem());
        for (var holder : manager.getAllRecipesFor(AllRecipeTypes.MECHANICAL_CRAFTING.<CraftingInput, CraftingRecipe>getType())) mechanical.add(holder.value().getResultItem(access).getItem());
        for (String id : ADVANCED) if (BuiltInRegistries.ITEM.containsKey(CreateKombinat.location(id))) h.assertTrue(mechanical.contains(item(id)) && !crafted.contains(item(id)), id + " is made only on the mechanical crafter");
        h.succeed();
    }
    @GameTest(template = "test_petrochemical")
    public static void stainlessCompressionAndEquipmentRecipesStaySeparateFromIndustrialIron(GameTestHelper h) {
        var manager = h.getLevel().getRecipeManager();
        var access = h.getLevel().registryAccess();
        var ingotUses = Set.of("fuel_pool");
        var sheetUses = Set.of("high_pressure_turbine_casing",
            "large_flywheel", "centrifugal_compressor");
        for (var holder : manager.getRecipes()) {
            if (ours(holder)) h.assertTrue(!contains(holder.value(), AllBlocks.INDUSTRIAL_IRON_BLOCK.asItem()), "Plant recipes must use stainless steel instead of decorative industrial iron: " + holder.id());
            if (ingotUses.contains(holder.id().getPath())) h.assertTrue(contains(holder.value(), CEItems.STAINLESS_STEEL_INGOT.get()), "Small parts use stainless steel ingots: " + holder.id());
            if (sheetUses.contains(holder.id().getPath())) h.assertTrue(contains(holder.value(), item("stainless_steel_sheet")), "Frames and housings use stainless steel sheets: " + holder.id());
        }
        var magnet = manager.byKey(ResourceLocation.parse("electroenergetics:crafting/magnet_block")).orElseThrow().value();
        h.assertTrue(magnet.getIngredients().stream().filter(ingredient -> ingredient.test(AllBlocks.INDUSTRIAL_IRON_BLOCK.asStack())).count() == 4
            && contains(magnet, AllItems.ANDESITE_ALLOY.get()) && !contains(magnet, CEItems.STAINLESS_STEEL_INGOT.get())
            && BuiltInRegistries.ITEM.getKey(magnet.getResultItem(access).getItem()).toString().equals("electroenergetics:magnet")
            && magnet.getResultItem(access).getCount() == 4,
            "The CEE magnet retains its native four-industrial-iron-block recipe and four-magnet output");
        var window = manager.byKey(ResourceLocation.parse("create:industrial_iron_window")).orElseThrow().value();
        var washing = manager.byKey(ResourceLocation.parse("create:splashing/industrial_iron_block")).orElseThrow().value();
        h.assertTrue(contains(window, AllBlocks.INDUSTRIAL_IRON_BLOCK.asItem()) && contains(washing, AllBlocks.INDUSTRIAL_IRON_BLOCK.asItem()),
            "Create's decorative window and washing recipes retain their standard material");
        h.succeed();
    }
    @GameTest(template = "test_reactor")
    public static void theRefiningEquipmentNeedsOnlyBasinMadeStainlessSteel(GameTestHelper h) {
        Set<Item> refined = new HashSet<>();
        BuiltInRegistries.ITEM.getTagOrEmpty(ItemTags.create(ResourceLocation.parse("c:ingots/titanium"))).forEach(holder -> refined.add(holder.value()));
        refined.addAll(List.of(item("titanium_sheet"), item("titanium_block"), item("titanium_nugget"),
            item("titanium_alloy_pipe"), item("titanium_alloy_pump"), item("titanium_narrow_pipe")));
        h.assertTrue(refined.contains(item("titanium_ingot")), "Titanium is tagged for alloying");
        var recipes = h.getLevel().getRecipeManager();
        for (String retired : List.of("mixing/stainless_steel_ingot", "pressure_reaction/chromium_ingot", "corrosion_resistant_bucket"))
            h.assertTrue(recipes.byKey(CreateKombinat.location(retired)).isEmpty(), "Retired recipe " + retired);
        var access = h.getLevel().registryAccess();Set<Item> checked = new HashSet<>();
        for (var holder : h.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            var result = holder.value().getResultItem(access).getItem();
            // A worn catalyst's regeneration is not how the part is first made.
            if (!ours(holder) || holder.id().getPath().endsWith("_regeneration") || REFINING.stream().noneMatch(id -> item(id) == result)) continue;
            checked.add(result);
            for (Ingredient ingredient : holder.value().getIngredients())
                for (ItemStack stack : ingredient.getItems()) h.assertTrue(!refined.contains(stack.getItem()), holder.id() + " needs " + stack.getItem() + ", which the refining makes");
        }
        h.assertTrue(checked.size() == REFINING.size(), "Every refining part has a crafting recipe: " + checked);
        var plate = (CraftingRecipe) h.getLevel().getRecipeManager().byKey(CreateKombinat.location("asbestos_wrapped_electrode")).orElseThrow().value();
        var asbestos = item("asbestos");
        var input = grid(plate);
        h.assertTrue(input.items().stream().filter(stack -> stack.is(asbestos)).count() == 6
            && plate.matches(input, h.getLevel()) && plate.assemble(input, access).getCount() == 4, "Six asbestos make four electrode plates");
        var wool = input.items().stream().map(stack -> stack.is(asbestos) ? new ItemStack(net.minecraft.world.item.Items.GRAY_WOOL) : stack).toList();
        h.assertTrue(!plate.matches(CraftingInput.of(input.width(), input.height(), wool), h.getLevel()), "Gray wool no longer substitutes for asbestos");
        // The stainless steel the machines are made of comes from Create's basin alone.
        var mixing = h.getLevel().getRecipeManager().getAllRecipesFor(com.simibubi.create.AllRecipeTypes.MIXING.getType()).stream().map(holder -> holder.id().getPath()).toList();
        for (String step : List.of("mixing/ferrochrome", "mixing/stainless_steel_from_ferrochrome"))
            h.assertTrue(mixing.contains(step), "Basin step before stainless steel: " + step);
        h.succeed();
    }
    @GameTest(template = "test_reactor")
    public static void newMaterialUsesKeepTheRefiningBootstrapOpen(GameTestHelper h) {
        var manager = h.getLevel().getRecipeManager();
        Map<String, String> materialUses = Map.of(
            "polymerization_catalyst", "chromium_oxide");
        for (var use : materialUses.entrySet()) {
            var holder = manager.byKey(CreateKombinat.location(use.getKey()));
            h.assertTrue(holder.isPresent() && holder.orElseThrow().value() instanceof CraftingRecipe,
                "The component recipe exists: " + use.getKey());
            h.assertTrue(contains(holder.orElseThrow().value(), item(use.getValue())),
                use.getKey() + " uses " + use.getValue());
        }
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void theAbsorptionTowerHasANitricFreeBootstrapRoute(GameTestHelper h) {
        // The tower comes from iron, glass and bars, so sulfuric acid, and with it the chromium and stainless steel of
        // later equipment, never waits for nitric acid.
        List<String> bootstrap = List.of(
            "large_absorption_tower", "iron_tank", "stirred_tank", "pressing/stainless_steel_sheet", "mixing/stainless_steel_from_ferrochrome",
            "mixing/ferrochrome",
            "pressure_reaction/sulfur_dioxide");
        var manager = h.getLevel().getRecipeManager();
        FluidStack nitricAcid = new FluidStack(CEFluids.NITRIC_ACID.get(), 1);
        for (String id : bootstrap) {
            var holder = manager.byKey(CreateKombinat.location(id));
            h.assertTrue(holder.isPresent(), "Nitric-free bootstrap recipe exists: " + id);
            if (holder.orElseThrow().value() instanceof ProcessingRecipe<?, ?> processing)
                for (var ingredient : processing.getFluidIngredients())
                    h.assertTrue(!ingredient.ingredient().test(nitricAcid), id + " must not consume nitric acid");
        }
        for (String process : List.of("oxidize_sulfur_dioxide", "absorb_sulfuric_acid")) {
            var recipe = ProcessRecipe.all().stream().filter(candidate -> candidate.id().equals(process)).findFirst();
            h.assertTrue(recipe.isPresent() && recipe.get().inputs().stream().noneMatch(stack -> stack.is(CEFluids.NITRIC_ACID.get())),
                "Sulfur dioxide reaches sulfuric acid without nitric acid: " + process);
        }
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void crushingWashingAndMetalCompaction(GameTestHelper h) {
        var manager = h.getLevel().getRecipeManager();
        var items = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        var access = h.getLevel().registryAccess();
        for (String source : List.of("raw_lead", "galena_ore", "deepslate_galena_ore")) {
            var raw = items.get(CreateKombinat.location(source)).getDefaultInstance();
            String path = source.equals("raw_lead") ? "raw_lead" : "lead_ore";
            var recipe = manager.byKey(ResourceLocation.parse("create:crushing/" + path)).orElseThrow().value();
            h.assertTrue(!raw.isEmpty() && recipe.getIngredients().getFirst().test(raw)
                && recipe.getResultItem(access).is(AllItems.CRUSHED_LEAD.get()), "Create crushes " + source + " into lead");
        }
        for (String source : List.of("ilmenite", "ilmenite_ore", "deepslate_ilmenite_ore")) {
            var recipe = manager.byKey(CreateKombinat.location("crushing/" + source)).orElseThrow().value();
            h.assertTrue(recipe.getIngredients().getFirst().test(item(source).getDefaultInstance())
                && recipe.getResultItem(access).is(item("crushed_ilmenite")), "Crush " + source + " into crushed ilmenite");
        }
        var wash = (ProcessingRecipe<?, ?>) manager.byKey(CreateKombinat.location("splashing/crushed_ilmenite")).orElseThrow().value();
        h.assertTrue(wash.getIngredients().getFirst().test(item("crushed_ilmenite").getDefaultInstance())
            && wash.getRollableResults().getFirst().getStack().is(item("rutile_powder"))
            && wash.getRollableResults().getLast().getStack().is(Items.IRON_NUGGET), "Wash crushed ilmenite for rutile and iron");
        for (var type : List.of(RecipeType.SMELTING, RecipeType.BLASTING)) {
            for (var holder : manager.getAllRecipesFor(type))
                h.assertTrue(!holder.value().getResultItem(access).is(item("titanium_ingot")), "Titanium has no furnace shortcut");
        }
        var melt = (com.simibubi.create.content.processing.recipe.ProcessingRecipe<?, ?>)
            manager.byKey(CreateKombinat.location("mixing/molten_titanium")).orElseThrow().value();
        var compact = (com.simibubi.create.content.processing.recipe.ProcessingRecipe<?, ?>)
            manager.byKey(CreateKombinat.location("compacting/titanium_ingot")).orElseThrow().value();
        var metal = melt.getFluidResults().getFirst();
        h.assertTrue(melt.getIngredients().getFirst().test(item("sponge_titanium").getDefaultInstance())
            && metal.is(net.createkombinat.registry.CEProcessFluids.MOLTEN_TITANIUM.get()) && metal.getAmount() == 100
            && compact.getFluidIngredients().getFirst().test(metal)
            && compact.getResultItem(access).is(item("titanium_ingot")), "Melt sponge before pressing the ingot");
        var reaction = manager.byKey(CreateKombinat.location("pressure_reaction/galena_direct_smelting")).orElseThrow().value();
        var nuggets = reaction.getResultItem(access);
        h.assertTrue(reaction.getIngredients().getFirst().test(com.simibubi.create.AllItems.CRUSHED_LEAD.asStack())
            && nuggets.is(net.createkombinat.registry.CEMetals.LEAD_NUGGET.get()) && nuggets.getCount() == 9,
            "One crushed lead yields nine lead nuggets");
        for (String prefix : List.of("", "compacting/")) {
            var recipe = manager.byKey(CreateKombinat.location(prefix + "lead_ingot_from_nuggets")).orElseThrow().value();
            var ingot = recipe.getResultItem(access);
            h.assertTrue(recipe.getIngredients().size() == 9 && recipe.getIngredients().stream().allMatch(i -> i.test(nuggets))
                && ingot.is(net.createkombinat.registry.CEMetals.LEAD_INGOT.get()) && ingot.getCount() == 1,
                "Nine nuggets make one ingot via " + recipe.getType());
        }
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void rawMetalLessonsUseCurrentEquipment(GameTestHelper h) throws Exception {
        var catalog = net.createkombinat.ponder.PlantTutorialCatalog.class;
        for (String metal : List.of("lead", "titanium")) {
            var lesson = net.createkombinat.ponder.PlantTutorialCatalog.all().stream()
                .filter(t -> metal.equals(t.family())).findFirst().orElseThrow();
            try (var stream = net.createkombinat.ResourceStack.open(catalog,
                "/assets/" + CreateKombinat.MOD_ID + "/ponder/" + lesson.storyboard() + ".nbt")) {
                PlantTutorialGameTests.validateStructure(h, stream);
            }
            for (var step : lesson.steps()) {
                var recipe = step.process().recipe();
                h.assertTrue(h.getLevel().getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.parse(recipe)).isPresent(),
                    "Metal lesson has a live recipe: " + recipe);
            }
        }
        h.succeed();
    }
}
