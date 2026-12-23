package net.createkombinat.gametest;

import net.createkombinat.thermal.FluidForm;
import net.createkombinat.CreateKombinat;
import net.createkombinat.registry.CEBlockEntityTypes;
import net.createkombinat.registry.CEBlocks;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CEItems;
import net.createkombinat.registry.CETransport;
import net.createkombinat.registry.CEWetProcessing;
import net.createkombinat.registry.CEWorldFluids;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Saves from before the mod took its current id load with the same blocks, items, fluids and block entities. */
@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LegacyNamespaceGameTests {
    private static String old(String path) { return "create_heavy_indusstry:" + path; }

    @GameTest(template = "test_reactor")
    public static void renamedItemsResolve(GameTestHelper h) {
        var items = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        var blocks = net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        java.util.Map.of(
            "electrolysis_cell", "stainless_steel_basin",
            "lead_acid_battery_terminal", "lead_acid_battery",
            "pentlandite", "raw_nickel",
            "galena", "raw_lead",
            "ammonia_separator", "gas_liquid_separator",
            "cooler_radiator", "closed_cooling_tower_layer",
            "open_cooling_radiator", "open_cooling_tower_layer").forEach((old, current) -> {
            var from = CreateKombinat.location(old);
            var to = CreateKombinat.location(current);
            h.assertTrue(items.getKey(items.get(from)).equals(to), "Item alias " + old);
            if (!current.startsWith("raw_"))
                h.assertTrue(blocks.getKey(blocks.get(from)).equals(to), "Block alias " + old);
        });
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void oldIdsLoadAsTheCurrentObjects(GameTestHelper h) {
        h.assertTrue(BuiltInRegistries.BLOCK.get(ResourceLocation.parse(old("tank_casing"))) == CEBlocks.TANK_CASING.get()
            && BuiltInRegistries.ITEM.get(ResourceLocation.parse(old("stainless_steel_ingot"))) == CEItems.STAINLESS_STEEL_INGOT.get()
            && BuiltInRegistries.BLOCK_ENTITY_TYPE.get(ResourceLocation.parse(old("tank_casing"))) == CEBlockEntityTypes.TANK_CASING.get(),
            "Old block, item, fluid and block entity ids resolve to the current ones");
        var lookup = h.getLevel().registryAccess();
        var state = new CompoundTag();state.putString("Name", old("tank_casing"));
        h.assertTrue(NbtUtils.readBlockState(lookup.lookupOrThrow(Registries.BLOCK), state).is(CEBlocks.TANK_CASING.get()), "A chunk palette entry with the old id is the block");
        var item = new CompoundTag();item.putString("id", old("stainless_steel_ingot"));item.putInt("count", 5);
        var stack = ItemStack.parseOptional(lookup, item);
        h.assertTrue(stack.is(CEItems.STAINLESS_STEEL_INGOT.get()) && stack.getCount() == 5, "A saved stack with the old id keeps its item and count: " + stack);
        var plain = new CompoundTag();plain.putString("id", old("steel_ingot"));plain.putInt("count", 3);
        var plainStack = ItemStack.parseOptional(lookup, plain);
        plain.putString("id", "create_kombinat:chromium_ingot");
        var ferrochrome = ItemStack.parseOptional(lookup, plain);
        h.assertTrue(ferrochrome.is(CEItems.FERROCHROME.get()) && ferrochrome.getCount() == 3, "Retired chromium becomes ferrochrome");
        for (String target : java.util.List.of("benzene", "toluene")) {
            var old = net.createkombinat.CreateKombinat.location("chloro" + target);
            var fluid = net.minecraft.core.registries.BuiltInRegistries.FLUID.get(net.createkombinat.CreateKombinat.location(target));
            h.assertTrue(fluid != net.minecraft.world.level.material.Fluids.EMPTY && net.minecraft.core.registries.BuiltInRegistries.FLUID.get(old) == fluid,
                "Retired solvent resolves to " + target);
            plain.putString("id", old + "_bucket");
            var saved = ItemStack.parseOptional(lookup, plain);
            h.assertTrue(saved.is(fluid.getBucket()) && saved.getCount() == 3, "Retired solvent buckets retain count for " + target);
        }
        plain.putString("id", "create_kombinat:corrosion_resistant_bucket");
        var buckets = ItemStack.parseOptional(lookup, plain);
        h.assertTrue(buckets.is(CEWorldFluids.STAINLESS_BUCKET.get()) && buckets.getCount() == 3, "Retired buckets keep their count");
        h.assertTrue(plainStack.is(CEItems.STAINLESS_STEEL_INGOT.get()) && plainStack.getCount() == 3, "A saved stack of the removed plain steel ingot loads as stainless steel: " + plainStack);
        var fluid = new CompoundTag();fluid.putString("id", old("nitrogen_gas"));fluid.putInt("amount", 250);
        var saved = FluidStack.parseOptional(lookup, fluid);
        h.assertTrue(saved.is(net.createkombinat.registry.CEFluids.NITROGEN_GAS.get()) && saved.getAmount() == 250, "A saved fluid with the old id keeps its fluid and amount: " + saved);
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void retiredClarifierLiningLoadsAsTankCasing(GameTestHelper h) {
        var level = h.getLevel();
        var lookup = level.registryAccess();
        var casing = CEBlocks.TANK_CASING.get();
        var pos = h.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2));
        for (String id : new String[]{CreateKombinat.location("clarifier_basin_wall").toString(), old("clarifier_basin_wall")}) {
            var retired = ResourceLocation.parse(id);
            h.assertTrue(!BuiltInRegistries.BLOCK.keySet().contains(retired) && !BuiltInRegistries.ITEM.keySet().contains(retired),
                "The old lining is an alias, not a separate block or item");
            var palette = new CompoundTag();
            palette.putString("Name", id);
            palette.put("Properties", new CompoundTag());
            palette.getCompound("Properties").putString("facing", "down");
            var state = NbtUtils.readBlockState(lookup.lookupOrThrow(Registries.BLOCK), palette);
            h.assertTrue(state.is(casing), "A saved wall palette entry resolves to tank casing");

            var item = new CompoundTag();
            item.putString("id", id);
            item.putInt("count", 6);
            var stack = ItemStack.parseOptional(lookup, item);
            h.assertTrue(stack.is(casing.asItem()) && stack.getCount() == 6, "Stored linings keep their stack size as tank casings");

            var part = new CompoundTag();
            part.putString("id", ResourceLocation.fromNamespaceAndPath(retired.getNamespace(), "wet_process_part").toString());
            part.putLong("Controller", pos.above(2).asLong());
            var wall = BlockEntity.loadStatic(pos, state, part, lookup);
            h.assertTrue(wall != null && wall.getType() == CEBlockEntityTypes.TANK_CASING.get()
                && wall.saveWithId(lookup).getString("id").equals(CreateKombinat.location("tank_casing").toString()),
                "A saved wall entity loads and saves with the casing type");


        }
        h.assertTrue(level.getRecipeManager().byKey(CreateKombinat.location("clarifier_basin_wall")).isEmpty(), "The lining recipe is removed");
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void retiredDyedFlywheelsLoadAsTheLargeFlywheel(GameTestHelper h) {
        var lookup = h.getLevel().registryAccess().lookupOrThrow(Registries.BLOCK);
        for (var color : net.minecraft.world.item.DyeColor.values()) {
            if (color == net.minecraft.world.item.DyeColor.YELLOW) continue;
            for (var id : new String[]{CreateKombinat.location(color.getName() + "_large_flywheel").toString(), old(color.getName() + "_large_flywheel")}) {
                var saved = new CompoundTag();
                saved.putString("Name", id);
                var properties = new CompoundTag();
                properties.putString("axis", "x");
                saved.put("Properties", properties);
                var state = NbtUtils.readBlockState(lookup, saved);
                h.assertTrue(state.is(CEBlocks.LARGE_FLYWHEEL.get()) && state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS) == net.minecraft.core.Direction.Axis.X
                    && BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)) == CEItems.LARGE_FLYWHEEL.get(), "A saved " + id + " loads as the large flywheel");
            }
        }
        h.succeed();
    }
}
