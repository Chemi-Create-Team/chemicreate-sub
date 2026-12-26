package net.createkombinat.gametest;

import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.createkombinat.CreateKombinat;
import net.createkombinat.registry.CECreativeModeTabs;
import net.createkombinat.registry.CEItems;
import net.createkombinat.thermal.FluidState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluids;
import net.createkombinat.registry.CEWorldFluids;
import net.minecraft.world.item.BucketItem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class CreativeCatalogGameTests {
    @GameTest(template="test_reactor")
    public static void everyCurrentItemHasExactlyOneAppropriateTab(GameTestHelper h) throws java.io.IOException {
        var parameters=new CreativeModeTab.ItemDisplayParameters(h.getLevel().enabledFeatures(),true,h.getLevel().registryAccess());
        var base=CECreativeModeTabs.BASE.get();
        base.buildContents(parameters);
        Set<Item> catalogue=new HashSet<>();
        base.getDisplayItems().forEach(stack->catalogue.add(stack.getItem()));
        h.assertTrue(base.getDisplayItems().stream().anyMatch(stack->stack.is(BuiltInRegistries.ITEM.get(CreateKombinat.location("facility_constructor")))),"Core tab holds the facility constructor");
        var own=BuiltInRegistries.ITEM.stream().filter(item->BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(CreateKombinat.MOD_ID)).toList();
        for (String path : List.of("ceramic_pipe", "unfired_ceramic_pipe", "high_voltage_cable", "fire_resistant_cable", "reagent_bottle", "water_gas_bucket")) {
            var id = CreateKombinat.location(path);
            h.assertTrue(own.stream().noneMatch(item -> BuiltInRegistries.ITEM.getKey(item).equals(id)), "Retired item in registry: " + id);
        }
        var unfinished = net.createkombinat.registry.CEBattery.EMPTY_LEAD_ACID_BATTERY.get();
        for(var item:own) h.assertTrue(catalogue.contains(item) == !(item == unfinished || item instanceof BucketItem bucket && bucket.content != Fluids.EMPTY),
            "Only unfinished batteries and filled buckets are hidden: "+BuiltInRegistries.ITEM.getKey(item));
        var order=base.getDisplayItems().stream().map(stack->BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath()).toList();
        h.assertTrue(before(order,"salt","lead_ingot")
            &&before(order,"lead_ingot","gas_mask"),"Materials run from ores, powders and metals to wearables: "+order);
        var sequence=List.of("corrosion_resistant_pipe","corrosion_resistant_tank","iron_spout","reciprocating_compressor","stainless_boiler",
            "fractionating_column","stirred_tank","stainless_steel_basin","instrument_link","facility_constructor","gas_mask");
        for(int i=1;i<sequence.size();i++)
            h.assertTrue(before(order,sequence.get(i-1),sequence.get(i)),"Equipment order: "+order);
        var sections=((net.createkombinat.registry.SectionedCreativeTab)base).sections().stream().map(section->section.key()).toList();
        h.assertTrue(sections.equals(List.of("equipment","materials","reagent_bottles","splash_bottles")),"Separate bottle sections: "+sections);
                check(h,catalogue,List.of("stirred_tank","stainless_steel_basin","centrifugal_compressor","gas_holder","tank_casing","large_flywheel"));
        check(h,catalogue,List.of("iron_catalyst","asbestos_wrapped_electrode","fluid_bottle","empty_waste_canister","vitrified_waste_canister","gas_mask","serpentinite"));
        for(String id:List.of("ammonia_oxidizer","catalytic_cracker","distillation_tower","asbestos_mesh","electrolyzer","gas_holder_anchor","gas_holder_guide_rail"))
            h.assertTrue(!BuiltInRegistries.ITEM.containsKey(CreateKombinat.location(id)),"Retired equipment stays unregistered: "+id);
        for(String id:List.of("gas_holder_shell","gas_holder_anchor","gas_holder_guide_rail"))
            h.assertTrue(!BuiltInRegistries.BLOCK.containsKey(CreateKombinat.location(id)) && !BuiltInRegistries.BLOCK_ENTITY_TYPE.containsKey(CreateKombinat.location(id)),"Retired gas holder blocks and entities stay unregistered: "+id);
        h.assertTrue(BuiltInRegistries.BLOCK.containsKey(CreateKombinat.location("gas_holder"))
            && BuiltInRegistries.BLOCK_ENTITY_TYPE.containsKey(CreateKombinat.location("gas_holder"))
            && BuiltInRegistries.ENTITY_TYPE.containsKey(CreateKombinat.location("gas_holder_sleeve"))
            && BuiltInRegistries.FLUID.containsKey(CreateKombinat.location("contaminated_gas")),"The telescopic holder, its moving sleeves and waste stream remain registered");
        var items=own.stream().sorted(java.util.Comparator.comparing(item->BuiltInRegistries.ITEM.getKey(item).toString())).map(item->Map.of(
            "id",BuiltInRegistries.ITEM.getKey(item).toString(),"translation",item.getDescriptionId(),"tab",catalogue.contains(item)?"base":"hidden")).toList();
        var blocks=BuiltInRegistries.BLOCK.keySet().stream().filter(id->id.getNamespace().equals(CreateKombinat.MOD_ID)).map(Object::toString).sorted().toList();
        var fluids=BuiltInRegistries.FLUID.keySet().stream().filter(id->id.getNamespace().equals(CreateKombinat.MOD_ID)&&!id.getPath().startsWith("flowing_")).map(Object::toString).sorted().toList();
        Files.writeString(Path.of(System.getProperty("kombinat.inventoryReport","maintenance-inventory.json")),new GsonBuilder().setPrettyPrinting().create().toJson(Map.of("items",items,"blocks",blocks,"fluids",fluids))+"\n");
        h.succeed();
    }
    /** Order of two ids; an id from an addon that is not installed imposes none. */
    private static boolean before(List<String> order,String first,String second) {
        int a=order.indexOf(first),b=order.indexOf(second);
        if(a>=0&&b>=0) return a<b;
        return (a>=0||!BuiltInRegistries.ITEM.containsKey(CreateKombinat.location(first)))&&(b>=0||!BuiltInRegistries.ITEM.containsKey(CreateKombinat.location(second)));
    }
    private static void check(GameTestHelper h,Set<Item> tab,List<String> ids) {
        for(String id:ids) if(BuiltInRegistries.ITEM.containsKey(CreateKombinat.location(id))) h.assertTrue(tab.contains(BuiltInRegistries.ITEM.get(CreateKombinat.location(id))),"Correct creative tab for "+id);
    }

    @GameTest(template="test_reactor")
    public static void creativeCatalogUsesBottlesAndKeepsEmptyStainlessBucket(GameTestHelper h) {
        var tab = CECreativeModeTabs.BASE.get();
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(h.getLevel().enabledFeatures(), true, h.getLevel().registryAccess()));
        for (var catalogue : List.of(tab.getDisplayItems(), tab.getSearchTabDisplayItems())) {
            h.assertTrue(catalogue.stream().noneMatch(stack -> stack.getItem() instanceof BucketItem bucket && bucket.content != Fluids.EMPTY),
                "Filled buckets must stay out of the creative catalogue");
            h.assertTrue(catalogue.stream().anyMatch(stack -> stack.is(CEWorldFluids.STAINLESS_BUCKET.get())), "Empty stainless bucket remains available");
        }
        h.succeed();
    }

    @GameTest(template="test_reactor")
    public static void pickedFluidStateSurvivesTheBucket(GameTestHelper h) {
        var bucket=new net.minecraft.world.item.ItemStack(net.createkombinat.registry.CEItems.NITROGEN_GAS_BUCKET.get());
        var nominal=net.createkombinat.item.StatefulBuckets.contents(bucket,((net.minecraft.world.item.BucketItem)bucket.getItem()).content);
        var picked=FluidState.with(nominal,70,60e5);
        net.createkombinat.item.StatefulBuckets.write(picked,bucket);
        var read=net.createkombinat.item.StatefulBuckets.contents(bucket,((net.minecraft.world.item.BucketItem)bucket.getItem()).content);
        h.assertTrue(Math.abs(FluidState.kelvin(read)-70)<.5 && Math.abs(FluidState.pascal(read)-60e5)<1 && !FluidState.gas(read),"The same nitrogen bucket holds liquid and keeps both chosen values");
        h.succeed();
    }
}
