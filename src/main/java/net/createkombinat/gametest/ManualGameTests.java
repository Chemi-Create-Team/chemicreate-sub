package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class ManualGameTests {
    private static final String[] GUIDE = {"root", "dispatch", "vessel", "electrolysis", "sulfuric_acid", "leaching", "titanium",
        "stainless_steel", "power", "plastic", "compressor", "fertilizer", "mining"};

    /** Guide steps an addon ships, with an item that shows the addon is installed. */
    private static final java.util.Map<String, String> ADDON_GUIDE = java.util.Map.of("dispatch", "industrial_arm", "mining", "industrial_arm");
    private static boolean installed(String marker) { return marker != null && net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(CreateKombinat.location(marker)); }

    @GameTest(template = "test_reactor")
    public static void theGuideTreeLoadsWithoutAManualBook(GameTestHelper h) {
        var server = h.getLevel().getServer();
        long challenges = server.getAdvancements().getAllAdvancements().stream()
            .filter(a -> a.id().getNamespace().equals(CreateKombinat.MOD_ID) && a.id().getPath().startsWith("challenges/")).count();
        h.assertTrue(challenges == 20, "All 20 challenges load: " + challenges);
        for (String step : GUIDE)
            h.assertTrue(server.getAdvancements().get(CreateKombinat.location("guide/" + step)) != null || !installed(ADDON_GUIDE.get(step)), "The guide advancement loads: " + step);
        h.assertTrue(server.getRecipeManager().byKey(CreateKombinat.location("manual")).isEmpty()
            && server.getAdvancements().get(CreateKombinat.location("guide/root")).value().rewards().loot().isEmpty(), "No manual book is crafted or handed out on joining");
        h.succeed();
    }
}
