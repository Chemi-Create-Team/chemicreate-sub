package net.createkombinat.gametest;

import com.google.gson.Gson;
import com.simibubi.create.AllItems;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.crusher.CrushingRecipe;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.createkombinat.CreateKombinat;
import net.createkombinat.ponder.ManufacturingRecipe;
import net.createkombinat.ponder.PlantTutorialCatalog;
import net.createkombinat.registry.CEItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ManufacturingPonderGameTests {
    private static List<PlantTutorialCatalog.Tutorial> tutorials() {
        return PlantTutorialCatalog.all().stream().filter(tutorial -> tutorial.family() != null).toList();
    }

    @GameTest(template = "test_petrochemical")
    public static void materialsAndEquipmentUseRegisteredItemsAndValidStates(GameTestHelper helper) throws Exception {
        var missing = new ArrayList<String>();
        var chapters = tutorials().stream().map(PlantTutorialCatalog.Tutorial::id).toList();
        helper.assertTrue(chapters.containsAll(List.of("manufacturing_petrochemical_feedstocks", "manufacturing_polymers")),
            "Both chapters in the polymer family must ship");
        for (var tutorial : tutorials()) {
            var names = new ArrayList<>(tutorial.components());
            for (var step : tutorial.steps()) {
                if (step.item() != null) names.add(step.item());
                if (step.process().feed() != null) names.add(step.process().feed());
                var process = step.process();
                for (var point : List.of(process.machine(), process.input(), process.output())) {
                    helper.assertTrue(point.length == 3 && point[0] >= 0 && point[0] < process.width()
                        && point[1] >= 0 && point[1] < process.height() && point[2] >= 0 && point[2] < process.width(),
                        "Equipment target lies inside its scene " + tutorial.id());
                }
            }
            for (String name : names) {
                var id = name.contains(":") ? ResourceLocation.parse(name) : CreateKombinat.location(name);
                if (BuiltInRegistries.ITEM.get(id) == Items.AIR) missing.add(tutorial.id() + "=" + name);
            }
            try (var stream = net.createkombinat.ResourceStack.open(PlantTutorialCatalog.class, 
                "/assets/" + CreateKombinat.MOD_ID + "/ponder/" + tutorial.storyboard() + ".nbt")) {
                helper.assertTrue(stream != null, "Missing manufacturing structure " + tutorial.id());
                PlantTutorialGameTests.validateStructure(helper, stream);
            }
        }
        helper.assertTrue(missing.isEmpty(), "Unknown manufacturing materials " + missing);
        helper.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void chaptersResolveLiveRecipesAndShareFamilyEntrypoints(GameTestHelper helper) {
        var families = new HashMap<String, List<String>>();
        for (var tutorial : tutorials()) {
            var previous = families.putIfAbsent(tutorial.family(), tutorial.components());
            helper.assertTrue(previous == null || previous.equals(tutorial.components()),
                "Every intermediate must open the complete family " + tutorial.family());
            for (var step : tutorial.steps()) {
                var recipe = ManufacturingRecipe.resolve(helper.getLevel(), step.process().recipe());
                if (recipe == null) continue;
                helper.assertTrue(!recipe.items().isEmpty() || !recipe.fluids().isEmpty(), "Recipe has feed " + step.process().recipe());
                helper.assertTrue(!recipe.products().isEmpty() || !recipe.fluidProducts().isEmpty(), "Recipe has products " + step.process().recipe());
            }
        }
        var required = new ArrayList<>(List.of("air", "hydrogen", "ammonia", "nitric_fertilizer", "sulfuric_acid",
            "chlor_alkali", "polymers", "rubber", "pvc", "fuel_refining", "coolants", "nickel", "chromium", "steel",
            "pigments", "construction", "water", "catalysts", "carbon_oxides", "rock_minerals", "potions", "lead"));
        required.removeAll(families.keySet());
        helper.assertTrue(required.isEmpty(), "Missing manufacturing families " + required);
        helper.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void everyChapterHasCompleteThreeLanguageRuntimeCaptions(GameTestHelper helper) throws Exception {
        for (String language : List.of("en_us", "ja_jp", "zh_cn")) {
            {
                Map<String, String> strings = new java.util.HashMap<>();
                net.createkombinat.ResourceStack.object(PlantTutorialCatalog.class, "/assets/" + CreateKombinat.MOD_ID + "/lang/" + language + ".json")
                    .asMap().forEach((key, value) -> strings.put(key, value.getAsString()));
                for (var tutorial : tutorials()) {
                    String prefix = CreateKombinat.MOD_ID + ".ponder.shared.guide." + tutorial.id() + ".";
                    String header = CreateKombinat.MOD_ID + ".ponder.plant_" + tutorial.id() + ".header";
                    helper.assertTrue(strings.containsKey(prefix + "title") && strings.get(prefix + "title").equals(strings.get(header)),
                        "Native Ponder header is translated " + language + " " + tutorial.id());
                    for (var step : tutorial.steps()) {
                        String text = strings.get(prefix + step.key());
                        helper.assertTrue(text != null && !text.isBlank(), "Missing caption " + language + " " + tutorial.id());
                        helper.assertTrue(step.process().recipe() == null ? !text.contains("%") : text.endsWith("%s → %s")
                            && text.substring(0, text.length() - "%s → %s".length()).indexOf('%') < 0,
                            "Live recipe caption has exactly two formatting arguments " + language + " " + tutorial.id());
                    }
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void quantitiesChancesAndAssemblyRepetitionsMatchTheLiveRecipes(GameTestHelper helper) {
        var level = helper.getLevel();
        var recipes = level.getRecipeManager().getRecipes().stream().filter(holder -> holder.value().getType() == AllRecipeTypes.CRUSHING.getType()
            && holder.value().getIngredients().getFirst().test(Items.NETHERRACK.getDefaultInstance())).toList();
        helper.assertTrue(recipes.size() == 1, "Netherrack has exactly one matching crushing recipe");
        var selected = (CrushingRecipe) recipes.getFirst().value();
        var lesson = ManufacturingRecipe.resolve(level, "create:crushing/netherrack");
        helper.assertTrue(lesson.products().getFirst().is(CEItems.SULFUR_DUST.get()) && lesson.chances().getFirst() == .3f,
            "Ponder shows the actual 30% sulfur yield");
        var outputs = selected.getRollableResults();
        if (recipes.getFirst().id().getPath().equals("crushing/netherrack")) {
            helper.assertTrue(selected.getProcessingDuration() == 250 && outputs.size() == 3
                && outputs.get(1).getStack().is(AllItems.CINDER_FLOUR.get()) && outputs.get(1).getStack().getCount() == 1
                && outputs.get(1).getChance() == 1 && outputs.get(2).getStack().is(AllItems.CINDER_FLOUR.get())
                && outputs.get(2).getStack().getCount() == 1 && outputs.get(2).getChance() == .5f,
                "The combined recipe preserves Create's processing time and both cinder flour rolls");
        } else {
            helper.assertTrue(selected.getProcessingDuration() == 350 && outputs.size() == 2
                && BuiltInRegistries.ITEM.getKey(outputs.get(1).getStack().getItem()).toString().equals("exnihilosequentia:crushed_netherrack"),
                "The compatibility recipe preserves crushed netherrack");
        }
        var alloy = ManufacturingRecipe.resolve(level, CreateKombinat.MOD_ID + ":mixing/stainless_steel_from_ferrochrome");
        helper.assertTrue(alloy.items().stream().mapToInt(net.minecraft.world.item.ItemStack::getCount).sum() == 8
            && alloy.products().getFirst().is(CEItems.STAINLESS_STEEL_INGOT.get()) && alloy.products().getFirst().getCount() == 6, "Repeated ingredients retain alloy batch quantities");
        helper.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void fractionationLessonsUseMinimumHeightAndRealPorts(GameTestHelper helper) throws Exception {
        for (var tutorial : tutorials()) {
            try (var stream = net.createkombinat.ResourceStack.open(PlantTutorialCatalog.class, 
                "/assets/" + CreateKombinat.MOD_ID + "/ponder/" + tutorial.storyboard() + ".nbt")) {
                var structure = PlantTutorialGameTests.validateStructure(helper, stream);
                var palette = structure.getList("palette", net.minecraft.nbt.Tag.TAG_COMPOUND);
                var blocks = new HashMap<net.minecraft.core.BlockPos, net.minecraft.nbt.CompoundTag>();
                for (var value : structure.getList("blocks", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                    var block = (net.minecraft.nbt.CompoundTag) value;
                    var position = block.getList("pos", net.minecraft.nbt.Tag.TAG_INT);
                    blocks.put(new net.minecraft.core.BlockPos(position.getInt(0), position.getInt(1), position.getInt(2)),
                        palette.getCompound(block.getInt("state")));
                }
                for (var step : tutorial.steps()) {
                    var process = step.process();
                    if (!process.kind().equals("column")) continue;
                    boolean air = process.recipe().equals("operation:air_separation");
                    String id = air ? "air" : process.recipe().substring("process:".length());
                    int required = net.createkombinat.chemistry.DistillationProfile.requiredHeight(id), height = process.height() - 2;
                    helper.assertTrue(height == required, "A lesson column draws exactly the minimum height: " + id + " " + height + " / " + required);
                    var machine = process.machine();
                    var origin = new net.minecraft.core.BlockPos(process.offset() + machine[0], machine[1], machine[2]);
                    long cells = blocks.entrySet().stream().filter(entry -> entry.getValue().getString("Name").equals(CreateKombinat.MOD_ID + ":fractionating_column")
                        && entry.getKey().getX() >= process.offset() && entry.getKey().getX() < process.offset() + process.width()).count();
                    helper.assertTrue(cells == height, "Every column layer is exactly one block: " + id);
                    int inlet = net.createkombinat.chemistry.DistillationProfile.feedLayer(height);
                    helper.assertTrue(blocks.get(origin.above(inlet)).getCompound("Properties").getString("inlet").equals("1"), "Feed uses the real east port: " + id);
                    int cuts = air ? 3 : net.createkombinat.chemistry.DistillationProfile.fraction(id).outputs().size();
                    int pipes = 0;
                    for (int layer = 0; layer < height; layer++) {
                        var port = blocks.get(origin.above(layer).north());
                        if (port != null && port.getString("Name").equals("create_kombinat:stainless_steel_straight_pipe")) pipes++;
                    }
                    helper.assertTrue(pipes == cuts, "Only the real cuts have an outlet pipe: " + id);
                    for (int slot = 1; slot <= cuts; slot++) {
                        final int number = slot, tall = height;
                        int layer = air ? java.util.stream.IntStream.range(0, height).filter(l -> net.createkombinat.chemistry.DistillationProfile.outlet(l, tall) == number).findFirst().orElse(-1)
                            : net.createkombinat.chemistry.DistillationProfile.fractionLayer(slot, height, cuts);
                        helper.assertTrue(layer >= 0 && blocks.get(origin.above(layer).north()).getString("Name").equals("create_kombinat:stainless_steel_straight_pipe"), "Each cut has a separate north pipe: " + id);
                    }
                }
            }
        }
        helper.succeed();
    }

}
