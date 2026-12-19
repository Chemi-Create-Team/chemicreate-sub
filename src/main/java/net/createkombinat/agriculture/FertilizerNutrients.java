package net.createkombinat.agriculture;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.createkombinat.CreateKombinat;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

/**
 * Item data map of the nutrient levels one fertilizer adds to a crop, and the crop effects they give.
 * Durations are measured in server ticks.
 */
@EventBusSubscriber(modid = CreateKombinat.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public record FertilizerNutrients(int n, int p, int k, int mg, int radius) {
    public static final int MAX_LEVEL = 4;
    public static final int MAX_USES = 8;
    public static final int MAX_DURATION = 30_000 + 3_000 * 3 * MAX_LEVEL + 6_000 * MAX_LEVEL;
    public static final FertilizerNutrients NONE = new FertilizerNutrients(0, 0, 0, 0, 1);
    public static final Codec<FertilizerNutrients> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.intRange(0, MAX_LEVEL).optionalFieldOf("n", 0).forGetter(FertilizerNutrients::n),
        Codec.intRange(0, MAX_LEVEL).optionalFieldOf("p", 0).forGetter(FertilizerNutrients::p),
        Codec.intRange(0, MAX_LEVEL).optionalFieldOf("k", 0).forGetter(FertilizerNutrients::k),
        Codec.intRange(0, MAX_LEVEL).optionalFieldOf("mg", 0).forGetter(FertilizerNutrients::mg),
        Codec.intRange(0, 3).optionalFieldOf("radius", 1).forGetter(FertilizerNutrients::radius)).apply(instance, FertilizerNutrients::new));
    public static final DataMapType<Item, FertilizerNutrients> TYPE = DataMapType.builder(CreateKombinat.location("fertilizer_nutrients"), Registries.ITEM, CODEC).synced(CODEC, true).build();

    @SubscribeEvent
    public static void register(RegisterDataMapTypesEvent event) { event.register(TYPE); }

    public static FertilizerNutrients of(Item item) {
        var data = item.builtInRegistryHolder().getData(TYPE);
        return data == null ? NONE : data;
    }

    public boolean isEmpty() { return n + p + k + mg == 0; }

    /** Levels after applying more fertilizer; each nutrient is capped. */
    public FertilizerNutrients plus(FertilizerNutrients other) {
        return new FertilizerNutrients(Math.min(MAX_LEVEL, n + other.n), Math.min(MAX_LEVEL, p + other.p),
            Math.min(MAX_LEVEL, k + other.k), Math.min(MAX_LEVEL, mg + other.mg), radius);
    }

    public boolean sameLevels(FertilizerNutrients other) {
        return n == other.n && p == other.p && k == other.k && mg == other.mg;
    }

    /** N, P and K together make every effect stronger. */
    public boolean balanced() { return n > 0 && p > 0 && k > 0; }

    /** N: stages added to each natural growth step. */
    public int growthStages() { return n == 0 ? 0 : balanced() ? 2 : 1; }

    /** N: natural growth steps granted by this many nitrogen levels. */
    public int growthUses(int addedLevels) { return addedLevels * (balanced() ? 2 : 1); }

    /** P: chance of bonus produce at harvest. Potassium alone gives a half chance. */
    public int harvestChance() { return p > 0 ? Math.min(100, p * 25 + (balanced() ? 50 : 0)) : k > 0 ? 50 : 0; }

    public int minimumHarvest() { return balanced() ? 2 : 1; }

    /** K: largest bonus amount. */
    public int maximumHarvest() { return 1 + (k + 1) / 2 + (balanced() ? 1 : 0); }

    /** Mg: adds a long time to the treatment. */
    public int duration() { return 30_000 + 3_000 * (n + p + k) + 6_000 * mg; }

    public int rollHarvest(RandomSource random) {
        int chance = harvestChance();
        return chance > 0 && random.nextInt(100) < chance ? minimumHarvest() + random.nextInt(maximumHarvest() - minimumHarvest() + 1) : 0;
    }
}
