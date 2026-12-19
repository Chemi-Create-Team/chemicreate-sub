package net.createkombinat.agriculture;

import java.util.List;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.createkombinat.registry.LegacyIdMigration;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

/** Sparse treatment data for one crop life at a position. */
public final class FertilizedCrops extends SavedData {
    private static final String FILE = "kombinat_fertilized_crops";
    private static final Factory<FertilizedCrops> FACTORY = new Factory<>(FertilizedCrops::new, FertilizedCrops::load);
    private static final int CLEANUP_INTERVAL = 1200;
    private static final int PROTECTION_DURATION = 24_000;

    private record Treatment(Block crop, FertilizerNutrients levels, long expires, int uses, long removed) {
        boolean expired(long now) {
            return expires <= now || expires - now > FertilizerNutrients.MAX_DURATION || removed >= 0 && removed != now;
        }
    }

    private record Protection(Block crop, long expires, long removed) {
        boolean expired(long now) {
            return expires <= now || expires - now > PROTECTION_DURATION || removed >= 0 && removed != now;
        }
    }

    private final Long2ObjectOpenHashMap<Protection> protection = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<Treatment> crops = new Long2ObjectOpenHashMap<>();

    private static FertilizedCrops existing(ServerLevel level) { LegacyIdMigration.moveLegacyData(level, FILE); return level.getDataStorage().get(FACTORY, FILE); }

    public static boolean growable(BlockState state) {
        return state.getBlock() instanceof CropBlock crop && !crop.isMaxAge(state);
    }

    public static boolean apply(ServerLevel level, BlockPos pos, FertilizerNutrients added) {
        return apply(level, pos, added, true);
    }

    /** Sprayed liquid treats a crop once; a fertilizer item with {@code stack} adds levels to an existing treatment. */
    public static boolean apply(ServerLevel level, BlockPos pos, FertilizerNutrients added, boolean stack) {
        if (added.isEmpty() || !level.hasChunkAt(pos)) return false;
        var state = level.getBlockState(pos);
        if (!growable(state) || !state.canSurvive(level, pos)) return false;
        LegacyIdMigration.moveLegacyData(level, FILE);
        var data = level.getDataStorage().computeIfAbsent(FACTORY, FILE);
        long key = pos.asLong(), now = level.getGameTime();
        var active = data.crops.get(key);
        var crop = (CropBlock) state.getBlock();
        if (active != null && (active.expired(now) || active.removed >= 0 || active.crop != crop)) active = null;
        if (active != null && !stack) return false;
        var before = active == null ? FertilizerNutrients.NONE : active.levels;
        var levels = before.plus(added);
        if (active != null && levels.sameLevels(before)) return false;
        int addedNitrogen = levels.n() - before.n();
        if (addedNitrogen > 0 && !level.setBlock(pos, crop.getStateForAge(crop.getAge(state) + 1), Block.UPDATE_CLIENTS)) return false;
        int uses = Math.min(FertilizerNutrients.MAX_USES, (active == null ? 0 : active.uses) + levels.growthUses(addedNitrogen));
        data.crops.put(key, new Treatment(crop, levels, now + levels.duration(), uses, -1));
        data.setDirty();
        return true;
    }

    public static boolean protect(ServerLevel level, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof CropBlock) || !state.canSurvive(level, pos)) return false;
        LegacyIdMigration.moveLegacyData(level, FILE);
        var data = level.getDataStorage().computeIfAbsent(FACTORY, FILE);
        long key = pos.asLong(), now = level.getGameTime();
        var active = data.protection.get(key);
        if (active != null && active.crop == state.getBlock() && !active.expired(now) && active.removed < 0) return false;
        data.protection.put(key, new Protection(state.getBlock(), now + PROTECTION_DURATION, -1));
        data.setDirty();
        return true;
    }

    public static void grew(ServerLevel level, BlockPos pos, BlockState before, BlockState reported) {
        if (!(reported.getBlock() instanceof CropBlock crop) || before.getBlock() != crop || crop.getAge(reported) <= crop.getAge(before)
                || crop.isMaxAge(reported)) return;
        var data = existing(level);
        if (data == null) return;
        long key = pos.asLong();
        var active = data.crops.get(key);
        if (active == null || active.crop != crop || active.expired(level.getGameTime()) || active.removed >= 0 || active.uses <= 0 || active.levels.growthStages() == 0) return;
        var state = level.getBlockState(pos);
        if (state.getBlock() != crop || crop.isMaxAge(state)) return;
        int age = Math.min(crop.getMaxAge(), crop.getAge(state) + active.levels.growthStages());
        if (level.setBlock(pos, crop.getStateForAge(age), Block.UPDATE_CLIENTS)) {
            data.crops.put(key, new Treatment(crop, active.levels, active.expires, active.uses - 1, -1));
            data.setDirty();
        }
    }

    public static void replaced(ServerLevel level, BlockPos pos, BlockState before, BlockState after) {
        boolean wasCrop = before.getBlock() instanceof CropBlock;
        boolean isCrop = after.getBlock() instanceof CropBlock;
        if (!wasCrop && !isCrop) return;
        if (wasCrop && before.getBlock() == after.getBlock()) {
            var crop = (CropBlock) before.getBlock();
            if (crop.getAge(after) >= crop.getAge(before)) return;
        }
        var data = existing(level);
        if (data == null) return;
        long key = pos.asLong();
        var active = data.crops.get(key);
        var protectedCrop = data.protection.get(key);
        long now = level.getGameTime();
        if (active == null && protectedCrop == null) return;
        boolean harvest = !isCrop && wasCrop && ((CropBlock) before.getBlock()).isMaxAge(before);
        if (active != null) {
            // The harvest hook may run after the crop has been removed.
            if (harvest && active.crop == before.getBlock() && active.removed < 0 && !active.expired(now))
                data.crops.put(key, new Treatment(active.crop, active.levels, active.expires, 0, now));
            else data.crops.remove(key);
        }
        if (protectedCrop != null) {
            if (harvest && protectedCrop.crop == before.getBlock() && protectedCrop.removed < 0 && !protectedCrop.expired(now))
                data.protection.put(key, new Protection(protectedCrop.crop, protectedCrop.expires, now));
            else data.protection.remove(key);
        }
        data.setDirty();
    }

    public static ItemStack harvest(ServerLevel level, BlockPos pos, BlockState state, List<ItemStack> normalDrops) {
        if (!(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state) || normalDrops.isEmpty()) return ItemStack.EMPTY;
        var data = existing(level);
        if (data == null) return ItemStack.EMPTY;
        long key = pos.asLong();
        var active = data.crops.get(key);
        var protectedCrop = data.protection.get(key);
        long now = level.getGameTime();
        boolean fertilized = active != null && active.crop == crop && !active.expired(now);
        boolean protectedHarvest = protectedCrop != null && protectedCrop.crop == crop && !protectedCrop.expired(now);
        if (!fertilized && !protectedHarvest) return ItemStack.EMPTY;
        if (fertilized) data.crops.remove(key);
        if (protectedHarvest) data.protection.remove(key);
        data.setDirty();
        Item produce = produce(crop, normalDrops);
        if (produce == Items.AIR) return ItemStack.EMPTY;
        int count = (fertilized ? active.levels.rollHarvest(level.random) : 0) + (protectedHarvest ? 1 : 0);
        return count == 0 ? ItemStack.EMPTY : new ItemStack(produce, count);
    }

    private static Item produce(CropBlock crop, List<ItemStack> drops) {
        Item cropItem = crop == Blocks.WHEAT ? Items.WHEAT : crop == Blocks.CARROTS ? Items.CARROT
            : crop == Blocks.POTATOES ? Items.POTATO : crop == Blocks.BEETROOTS ? Items.BEETROOT : Items.AIR;
        if (cropItem != Items.AIR) return drops.stream().anyMatch(stack -> stack.is(cropItem)) ? cropItem : Items.AIR;
        Item seed = crop.asItem();
        return drops.stream().filter(stack -> !stack.isEmpty() && !stack.is(seed)).findFirst()
            .map(ItemStack::getItem).orElse(Items.AIR);
    }

    public static void expire(ServerLevel level) {
        long now = level.getGameTime();
        if (now % CLEANUP_INTERVAL != 0) return;
        var data = existing(level);
        if (data == null) return;
        boolean changed = data.crops.values().removeIf(treatment -> treatment.expired(now));
        if (data.protection.values().removeIf(treatment -> treatment.expired(now)) || changed) data.setDirty();
    }

    public static FertilizedCrops load(CompoundTag tag, HolderLookup.Provider lookup) {
        var data = new FertilizedCrops();
        for (var raw : tag.getList("Crops", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) raw;
            var levels = row.contains("N") ? new FertilizerNutrients(nutrient(row, "N"), nutrient(row, "P"), nutrient(row, "K"), nutrient(row, "Mg"), 1)
                : legacy(row.getString("Fertilizer"));
            var id = ResourceLocation.tryParse(row.getString("Crop"));
            var crop = id == null ? Blocks.AIR : BuiltInRegistries.BLOCK.get(id);
            if (levels.isEmpty() || !(crop instanceof CropBlock) || row.getLong("Expires") <= 0) continue;
            data.crops.put(row.getLong("Pos"), new Treatment(crop, levels, row.getLong("Expires"),
                Math.clamp(row.getInt("Uses"), 0, FertilizerNutrients.MAX_USES), -1));
        }
        for (var raw : tag.getList("Protected", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) raw;
            var id = ResourceLocation.tryParse(row.getString("Crop"));
            var crop = id == null ? Blocks.AIR : BuiltInRegistries.BLOCK.get(id);
            if (crop instanceof CropBlock && row.getLong("Expires") > 0)
                data.protection.put(row.getLong("Pos"), new Protection(crop, row.getLong("Expires"), -1));
        }
        return data;
    }

    private static int nutrient(CompoundTag row, String key) {
        return Math.clamp(row.getInt(key), 0, FertilizerNutrients.MAX_LEVEL);
    }

    /** Treatments saved before nutrient levels were named by their fertilizer; an unknown name is dropped. */
    private static FertilizerNutrients legacy(String fertilizer) {
        return switch (fertilizer) {
            case "sulfate" -> new FertilizerNutrients(2, 0, 0, 0, 1);
            case "nitrate" -> new FertilizerNutrients(3, 0, 0, 0, 1);
            case "urea" -> new FertilizerNutrients(4, 0, 0, 0, 1);
            case "phosphate" -> new FertilizerNutrients(0, 3, 0, 0, 1);
            case "npk" -> new FertilizerNutrients(2, 2, 2, 0, 1);
            default -> FertilizerNutrients.NONE;
        };
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        var rows = new ListTag();
        for (var entry : crops.long2ObjectEntrySet()) {
            var active = entry.getValue();
            if (active.removed >= 0) continue;
            var row = new CompoundTag();
            row.putLong("Pos", entry.getLongKey());
            row.putString("Crop", BuiltInRegistries.BLOCK.getKey(active.crop).toString());
            row.putInt("N", active.levels.n());
            row.putInt("P", active.levels.p());
            row.putInt("K", active.levels.k());
            row.putInt("Mg", active.levels.mg());
            row.putLong("Expires", active.expires);
            row.putInt("Uses", active.uses);
            rows.add(row);
        }
        tag.put("Crops", rows);
        var protectedRows = new ListTag();
        for (var entry : protection.long2ObjectEntrySet()) {
            var active = entry.getValue();
            if (active.removed >= 0) continue;
            var row = new CompoundTag();
            row.putLong("Pos", entry.getLongKey());
            row.putString("Crop", BuiltInRegistries.BLOCK.getKey(active.crop).toString());
            row.putLong("Expires", active.expires);
            protectedRows.add(row);
        }
        tag.put("Protected", protectedRows);
        return tag;
    }
}
