package net.createkombinat.gametest;

import java.util.ArrayList;
import java.util.List;
import net.createkombinat.CreateKombinat;
import net.createkombinat.registry.CECreativeModeTabs;
import net.createkombinat.registry.PlantFluid;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.material.FlowingFluid;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class ProcessRemovalGameTests {
    @GameTest(template = "test_empty")
    public static void plantBucketsStillWorkOutsideCreative(GameTestHelper h) throws Exception {
        var tab = CECreativeModeTabs.BASE.get();
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(h.getLevel().enabledFeatures(), true, h.getLevel().registryAccess()));
        var checked = new ArrayList<String>();var missing = new ArrayList<String>();
        for (var fluid : BuiltInRegistries.FLUID) {
            var id = BuiltInRegistries.FLUID.getKey(fluid);
            if (!id.getNamespace().equals(CreateKombinat.MOD_ID) || !(fluid instanceof FlowingFluid flowing) || flowing.getSource() != fluid) continue;
            // Carriers exist only as parts of a mixture, with no container of their own.
            if (fluid instanceof net.createkombinat.mixture.MixtureFluid) continue;
            if (PlantFluid.NO_BUCKET.contains(id.getPath())) { h.assertTrue(fluid.getBucket() == Items.AIR && FluidUtil.getFilledBucket(new FluidStack(fluid, 1000)).isEmpty(), "Internal stream has no bucket: " + id); continue; }
            // Retired state entries fill their substance's bucket with the matching state.
            var stack = FluidUtil.getFilledBucket(new FluidStack(fluid, 1000));
            boolean listed = tab.getDisplayItems().stream().anyMatch(entry -> entry.is(stack.getItem()));
            if (stack.isEmpty() || listed) { missing.add(id.toString());continue; }
            var contained = FluidUtil.getFluidContained(stack).orElse(FluidStack.EMPTY);
            h.assertTrue(contained.is(fluid) && contained.getAmount() == 1000, "Bucket contains its named source fluid: " + id);
            h.assertTrue(fluid.getBucket() == stack.getItem(), "Fluid and FluidType resolve to the same container: " + id);
            checked.add(id.toString());
        }
        java.nio.file.Files.writeString(java.nio.file.Path.of("creative-fluid-buckets.json"), new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(java.util.Map.of("checked", checked, "missing", missing)));
        h.assertTrue(missing.isEmpty(), "All plant fluids have a working bucket outside the creative tab: " + missing);
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void retiredBlocksAndIntermediatesAreUnregistered(GameTestHelper h) {
        var fluidPaths = BuiltInRegistries.FLUID.keySet();
        for (String path : List.of("chlorobenzene", "chlorotoluene", "flowing_chlorobenzene", "flowing_chlorotoluene", "water_gas", "flowing_water_gas", "other_gases", "flowing_other_gases"))
            h.assertTrue(!fluidPaths.contains(CreateKombinat.location(path)), "Retired fluid stays unregistered: " + path);
        for (String name : List.of("lead_sinter", "cement_clinker", "ground_clinker")) {
            var id = CreateKombinat.location(name);
            h.assertTrue(!BuiltInRegistries.ITEM.keySet().contains(id), "Retired material still registered: " + name);
            h.assertTrue(BuiltInRegistries.ITEM.getOptional(id).isEmpty(), "Retired material has no alias: " + name);
        }
        for (String namespace : List.of("createplant", "create_heavy_indusstry", "create_refinery_n_reactors")) {
            var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(namespace, "stirred_tank");
            h.assertTrue(BuiltInRegistries.BLOCK.getOptional(id).isEmpty() && BuiltInRegistries.ITEM.getOptional(id).isEmpty()
                && BuiltInRegistries.BLOCK_ENTITY_TYPE.getOptional(id).isEmpty(), "Obsolete namespace still resolves: " + namespace);
        }
        var names = new ArrayList<>(List.of("electric_heater", "tin_ingot", "iron_pipe", "cement_powder",
            "nickel_ingot", "nickel_sheet", "nickel_oxide", "raw_nickel", "nickel_alloy_pipe", "nickel_alloy_pump",
            "nickel_narrow_pipe", "nickel_electrode_plate", "hastelloy_ingot", "hastelloy_sheet", "hastelloy_pipe", "hastelloy_pump"));
        for (String ore : List.of("pentlandite", "zircon", "cassiterite")) {
            names.add(ore);
            names.add(ore + "_ore");
            names.add("deepslate_" + ore + "_ore");
        }
        names.addAll(List.of("zirconium_ingot", "zirconium_pipe", "zirconium_pump", "crushed_raw_tin",
            "electrolysis_furnace_shell", "electrolysis_furnace_anode", "electrolysis_furnace_busbar"));
        for (String name : List.of("resin_process_vapor", "synthesis_gas", "purified_syngas", "cold_synthesis_mixture",
                "titanyl_sulfate_solution", "zirconium_sulfate_solution", "tin_leach_slurry", "tin_sulfate_solution")) {
            h.assertTrue(!BuiltInRegistries.FLUID.containsKey(CreateKombinat.location(name)), "Retired fluid: " + name);
            names.add(name + "_bucket");
        }
        for (String kind : List.of("settling_tank", "crystallizer")) for (String part : List.of("controller", "wall", "weir", "outlet", "coil")) names.add(kind + "_" + part);
        for (String name : names) h.assertTrue(!BuiltInRegistries.BLOCK.containsKey(CreateKombinat.location(name)) && !BuiltInRegistries.ITEM.containsKey(CreateKombinat.location(name)), "Retired machine has no live registration: " + name);
        for (String metal : List.of("iron", "copper", "zinc", "tin")) {
            h.assertTrue(!BuiltInRegistries.FLUID.containsKey(CreateKombinat.location("impure_" + metal + "_sulfate_solution")), "Cloudy intermediate is retired");
            h.assertTrue(!BuiltInRegistries.ITEM.containsKey(CreateKombinat.location(metal + "_salt_crystals")), "Unused crystals are retired");
        }
        h.succeed();
    }
}
