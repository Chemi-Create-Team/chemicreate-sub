package net.createkombinat.gametest;

import com.google.gson.*;
import java.util.*;
import net.createkombinat.CreateKombinat;
import net.createkombinat.registry.CEBlocks;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.*;

/** Every registered block, item and fluid of the mod ships its blockstate, models, textures, translations and, if it has an item, loot (the turbine casing drops its casing item in code), and the creative tabs show bottles instead of filled buckets. */
@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class AuditGameTests {
    private static JsonObject json(String path) {
        try { return net.createkombinat.ResourceStack.object(AuditGameTests.class,path); }
        catch (Exception e) { return null; }
    }
    private static boolean exists(String path) { return net.createkombinat.ResourceStack.exists(AuditGameTests.class,path); }
    private static void model(String id,List<String> problems,Set<String> seen,String from) {
        if (!seen.add(id)) return;
        var loc=net.minecraft.resources.ResourceLocation.parse(id);
        if (!loc.getNamespace().equals(CreateKombinat.MOD_ID)) return;
        var m=json("/assets/"+loc.getNamespace()+"/models/"+loc.getPath()+".json");
        if (m==null) { problems.add("model "+id+" ("+from+")");return; }
        if (m.has("parent")) model(m.get("parent").getAsString().contains(":") ? m.get("parent").getAsString() : "minecraft:"+m.get("parent").getAsString(),problems,seen,id);
        if (m.has("textures")) for (var t:m.getAsJsonObject("textures").entrySet()) {
            String v=t.getValue().getAsString();if (v.startsWith("#")) continue;
            var tl=net.minecraft.resources.ResourceLocation.parse(v.contains(":") ? v : "minecraft:"+v);
            if (tl.getNamespace().equals(CreateKombinat.MOD_ID) && !exists("/assets/"+tl.getNamespace()+"/textures/"+tl.getPath()+".png")) problems.add("texture "+tl+" ("+id+")");
        }
    }
    private static void collect(JsonElement e,Set<String> models) {
        if (e.isJsonObject()) { var o=e.getAsJsonObject();if (o.has("model") && o.get("model").isJsonPrimitive()) models.add(o.get("model").getAsString());for (var c:o.entrySet()) collect(c.getValue(),models); }
        else if (e.isJsonArray()) for (var c:e.getAsJsonArray()) collect(c,models);
    }
    @GameTest(template="test_empty")
    public static void everyRegisteredEntryHasAssetsTranslationsAndLoot(GameTestHelper h) {
        var problems=new ArrayList<String>();var seen=new HashSet<String>();
        var en=json("/assets/"+CreateKombinat.MOD_ID+"/lang/en_us.json");var ja=json("/assets/"+CreateKombinat.MOD_ID+"/lang/ja_jp.json");
        for (var entry:BuiltInRegistries.BLOCK.entrySet()) {
            var id=entry.getKey().location();if (!id.getNamespace().equals(CreateKombinat.MOD_ID)) continue;var block=entry.getValue();
            var state=json("/assets/"+CreateKombinat.MOD_ID+"/blockstates/"+id.getPath()+".json");
            if (state==null) problems.add("blockstate "+id);
            else { var models=new TreeSet<String>();collect(state,models);for (var m:models) model(m.contains(":") ? m : "minecraft:"+m,problems,seen,"blockstate "+id); }
            if (!en.has(block.getDescriptionId())) problems.add("en "+block.getDescriptionId());
            if (!ja.has(block.getDescriptionId())) problems.add("ja "+block.getDescriptionId());
            if (block.asItem()!=net.minecraft.world.item.Items.AIR && !id.getPath().equals("high_pressure_turbine_part") && block.getLootTable()!=net.minecraft.world.level.storage.loot.BuiltInLootTables.EMPTY && h.getLevel().getServer().reloadableRegistries().getLootTable(block.getLootTable())==net.minecraft.world.level.storage.loot.LootTable.EMPTY) problems.add("loot "+id);
        }
        for (var entry:BuiltInRegistries.ITEM.entrySet()) {
            var id=entry.getKey().location();if (!id.getNamespace().equals(CreateKombinat.MOD_ID)) continue;var item=entry.getValue();
            var m=json("/assets/"+CreateKombinat.MOD_ID+"/models/item/"+id.getPath()+".json");
            if (m==null) problems.add("item model "+id);else model(id.getNamespace()+":item/"+id.getPath(),problems,seen,"item "+id);
            if (!(item instanceof BlockItem)) { if (!en.has(item.getDescriptionId())) problems.add("en "+item.getDescriptionId());if (!ja.has(item.getDescriptionId())) problems.add("ja "+item.getDescriptionId()); }
        }
        for (var entry:net.neoforged.neoforge.registries.NeoForgeRegistries.FLUID_TYPES.entrySet()) {
            var id=entry.getKey().location();if (!id.getNamespace().equals(CreateKombinat.MOD_ID)) continue;
            String key=entry.getValue().getDescriptionId();
            if (!en.has(key)) problems.add("en "+key);if (!ja.has(key)) problems.add("ja "+key);
        }
        var zh=json("/assets/"+CreateKombinat.MOD_ID+"/lang/zh_cn.json");
        var keys=new TreeSet<>(en.keySet());keys.addAll(ja.keySet());keys.addAll(zh.keySet());
        for (var entry:Map.of("en",en,"ja",ja,"zh",zh).entrySet()) {
            var lang=entry.getValue();
            for (var key:keys) {
                // Localized lessons wrap to different page counts.
                if (key.contains(".lesson_pages.") && !key.endsWith(".count")) continue;
                if (!lang.has(key)) problems.add(entry.getKey()+" missing "+key);
                else if (key.endsWith(".lesson_pages.count")) {
                    int count=lang.get(key).getAsInt();
                    if (count<1) problems.add(entry.getKey()+" invalid page count "+key);
                    for (int i=0;i<count;i++) {
                        String page=key.substring(0,key.lastIndexOf('.')+1)+i;
                        if (!lang.has(page) || lang.get(page).getAsString().isBlank()) problems.add(entry.getKey()+" missing "+page);
                    }
                }
            }
        }
        var shown=new HashSet<net.minecraft.world.item.Item>();
        for (var tab:BuiltInRegistries.CREATIVE_MODE_TAB) { tab.buildContents(new net.minecraft.world.item.CreativeModeTab.ItemDisplayParameters(h.getLevel().enabledFeatures(),true,h.getLevel().registryAccess()));for (var s:tab.getDisplayItems()) shown.add(s.getItem()); }
        var hidden=new TreeSet<String>();
        for (var entry:BuiltInRegistries.ITEM.entrySet()) {
            var id=entry.getKey().location();
            if (!id.getNamespace().equals(CreateKombinat.MOD_ID)) continue;
            var item=entry.getValue();
            if (item instanceof BucketItem bucket && bucket.content != Fluids.EMPTY) {
                if (shown.contains(item)) problems.add("Filled bucket in creative tab: "+id);
            } else if (!shown.contains(item)) hidden.add(id.getPath());
        }
        h.assertTrue(hidden.isEmpty(),"Items missing from the creative tab: "+hidden);
        h.assertTrue(problems.isEmpty(),"Missing assets, translations or loot: "+problems);
        h.succeed();
    }
}
