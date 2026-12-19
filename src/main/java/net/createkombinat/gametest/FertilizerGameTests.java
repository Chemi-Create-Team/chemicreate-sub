package net.createkombinat.gametest;

import java.util.ArrayList;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.foundation.utility.BlockHelper;
import net.createkombinat.CreateKombinat;
import net.createkombinat.agriculture.FertilizedCrops;
import net.createkombinat.agriculture.FertilizerNutrients;
import net.createkombinat.registry.CEItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class FertilizerGameTests {
    private static final BlockPos CENTRE = new BlockPos(2, 2, 2);
    private static final String DATA_KEY = "kombinat_fertilized_crops";
    private static final SavedData.Factory<FertilizedCrops> DATA = new SavedData.Factory<>(FertilizedCrops::new, FertilizedCrops::load);

    private static FertilizerNutrients npk() { return FertilizerNutrients.of(CEItems.NPK_FERTILIZER.get()); }

    private static void field(GameTestHelper h) {
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) {
            h.setBlock(new BlockPos(x, 1, z), Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7));
            h.setBlock(new BlockPos(x, 2, z), Blocks.WHEAT.defaultBlockState());
            for (int y = 3; y < 6; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
        }
    }

    private static int grownAround(GameTestHelper h) {
        int grown = 0;
        for (int x = 1; x <= 3; x++) for (int z = 1; z <= 3; z++) if (h.getBlockState(new BlockPos(x, 2, z)).getValue(CropBlock.AGE) > 0) grown++;
        return grown;
    }

    @GameTest(template = "test_reactor")
    public static void oneFertilizerGrowsTheThreeByThreeCropsAroundTheClickedOne(GameTestHelper h) {
        field(h);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CEItems.AMMONIUM_SULFATE.get(), 2));
        var hit = new BlockHitResult(Vec3.atCenterOf(h.absolutePos(CENTRE)), Direction.UP, h.absolutePos(CENTRE), false);
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        h.assertTrue(grownAround(h) == 9 && player.getMainHandItem().getCount() == 1, "All nine crops grow for one item");
        h.assertTrue(h.getBlockState(new BlockPos(0, 2, 2)).getValue(CropBlock.AGE) == 0, "Crops outside the 3 x 3 stay as they were");
        h.succeed();
    }

    @GameTest(template = "test_reactor", timeoutTicks = 160)
    public static void aCreateDeployerSpreadsFertilizerTheSameWay(GameTestHelper h) {
        field(h);
        BlockPos deployer = CENTRE.above(2);
        var state = AllBlocks.DEPLOYER.getDefaultState().setValue(BlockStateProperties.FACING, Direction.DOWN);
        h.setBlock(deployer, state);
        Direction drive = Direction.get(Direction.AxisDirection.POSITIVE, AllBlocks.DEPLOYER.get().getRotationAxis(state));
        BlockPos motor = deployer.relative(drive);
        h.setBlock(motor, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, drive.getOpposite()));
        h.runAfterDelay(5, () -> {
            var items = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(deployer), drive);
            h.assertTrue(items != null && items.insertItem(0, new ItemStack(CEItems.AMMONIUM_NITRATE.get()), false).isEmpty(), "The deployer takes the fertilizer");
            ((CreativeMotorBlockEntity) h.getBlockEntity(motor)).generatedSpeed.setValue(128);
        });
        h.runAfterDelay(120, () -> {
            h.assertTrue(grownAround(h) == 9, "The deployer's use grows all nine crops: " + grownAround(h));
            h.succeed();
        });
    }

    @GameTest(template = "test_reactor")
    public static void naturalGrowthGetsABonusAndBoneMealWorksAsUsual(GameTestHelper h) {
        field(h);
        var level = h.getLevel();
        var pos = h.absolutePos(CENTRE);
        h.assertTrue(FertilizedCrops.apply(level, pos, npk()), "A fresh seedling accepts NPK");
        var magnesium = FertilizerNutrients.of(CEItems.MAGNESIUM_SULFATE.get());
        h.assertTrue(FertilizedCrops.apply(level, pos, magnesium) && FertilizedCrops.apply(level, pos, magnesium)
            && !FertilizedCrops.apply(level, pos, magnesium) && h.getBlockState(CENTRE).getValue(CropBlock.AGE) == 1,
            "Magnesium stacks to its cap without growing the crop");

        var wheat = (CropBlock) Blocks.WHEAT;
        var random = RandomSource.create(15);
        for (int i = 0; i < 160 && wheat.getAge(level.getBlockState(pos)) == 1; i++)
            level.getBlockState(pos).randomTick(level, pos, random);
        h.assertTrue(wheat.getAge(level.getBlockState(pos)) == 4, "One vanilla growth tick adds the normal stage and two NPK stages");

        var data = level.getDataStorage().get(DATA, DATA_KEY);
        var beforeBoneMeal = data.save(new CompoundTag(), level.registryAccess());
        wheat.performBonemeal(level, RandomSource.create(6), pos, level.getBlockState(pos));
        h.assertTrue(wheat.getAge(level.getBlockState(pos)) >= 6
                && beforeBoneMeal.equals(data.save(new CompoundTag(), level.registryAccess())),
            "Bone meal advances wheat normally and leaves the stored treatment untouched");
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void matureVanillaHarvestAddsProduceOnlyOnce(GameTestHelper h) {
        field(h);
        var level = h.getLevel();
        var pos = h.absolutePos(CENTRE);
        h.assertTrue(FertilizedCrops.apply(level, pos, npk()), "The crop receives NPK");
        BlockState mature = ((CropBlock) Blocks.WHEAT).getStateForAge(7);
        level.setBlockAndUpdate(pos, mature);
        h.assertTrue(level.destroyBlock(pos, true), "The crop breaks through the vanilla drop path");
        int first = wheatDrops(h, pos);
        h.assertTrue(first >= 3 && first <= 4, "The original wheat and exactly 2–3 bonus wheat drop, found " + first);

        level.setBlockAndUpdate(pos, mature);
        level.destroyBlock(pos, true);
        h.assertTrue(wheatDrops(h, pos) == first + 1, "A new crop at the same position pays only its ordinary drop");
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void createHarvesterCollectsTheBonusAfterSavedDataReload(GameTestHelper h) {
        field(h);
        var level = h.getLevel();
        var pos = h.absolutePos(CENTRE);
        var expired = pos.east();
        h.assertTrue(FertilizedCrops.apply(level, pos, npk())
            && FertilizedCrops.apply(level, expired, npk()), "Both plots can be treated independently");
        var storage = level.getDataStorage();
        var snapshot = storage.get(DATA, DATA_KEY).save(new CompoundTag(), level.registryAccess());
        snapshot.getList("Crops", Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast)
            .filter(row -> row.getLong("Pos") == expired.asLong())
            .forEach(row -> row.putLong("Expires", level.getGameTime()));
        storage.set(DATA_KEY, FertilizedCrops.load(snapshot, level.registryAccess()));

        var mature = ((CropBlock) Blocks.WHEAT).getStateForAge(7);
        level.setBlockAndUpdate(pos, mature);
        level.setBlockAndUpdate(expired, mature);
        int collected = collectWithHarvester(h, pos);
        h.assertTrue(collected >= 3 && collected <= 4, "The contraption collects normal and bonus wheat from the saved crop, found " + collected);
        h.assertTrue(collectWithHarvester(h, expired) == 1, "An expired treatment cannot add drops after being restored");
        level.setBlockAndUpdate(pos, mature);
        h.assertTrue(collectWithHarvester(h, pos) == 1, "The automated harvest spends the treatment");
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void ureaAloneSpeedsGrowthButGivesNoBonusDrops(GameTestHelper h) {
        field(h);
        var level = h.getLevel();
        var pos = h.absolutePos(CENTRE);
        h.assertTrue(FertilizedCrops.apply(level, pos, FertilizerNutrients.of(CEItems.UREA.get()))
            && h.getBlockState(CENTRE).getValue(CropBlock.AGE) == 1, "Nitrogen advances the crop at once");
        var wheat = (CropBlock) Blocks.WHEAT;
        var random = RandomSource.create(15);
        for (int i = 0; i < 160 && wheat.getAge(level.getBlockState(pos)) == 1; i++) level.getBlockState(pos).randomTick(level, pos, random);
        h.assertTrue(wheat.getAge(level.getBlockState(pos)) == 3, "A natural growth step adds one nitrogen stage");
        level.setBlockAndUpdate(pos, wheat.getStateForAge(7));
        level.destroyBlock(pos, true);
        h.assertTrue(wheatDrops(h, pos) == 1, "Urea alone gives no bonus produce, found " + wheatDrops(h, pos));
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void phosphateAloneRaisesTheBonusChanceWithoutSpeedingGrowth(GameTestHelper h) {
        field(h);
        var level = h.getLevel();
        var pos = h.absolutePos(CENTRE);
        var phosphate = FertilizerNutrients.of(CEItems.PHOSPHATE_FERTILIZER.get());
        h.assertTrue(FertilizedCrops.apply(level, pos, phosphate) && h.getBlockState(CENTRE).getValue(CropBlock.AGE) == 0,
            "Phosphate does not advance the crop");
        var wheat = (CropBlock) Blocks.WHEAT;
        var random = RandomSource.create(15);
        for (int i = 0; i < 160 && wheat.getAge(level.getBlockState(pos)) == 0; i++) level.getBlockState(pos).randomTick(level, pos, random);
        h.assertTrue(wheat.getAge(level.getBlockState(pos)) == 1, "A natural growth step stays at the vanilla one stage");
        h.assertTrue(phosphate.growthStages() == 0 && phosphate.harvestChance() == 75 && phosphate.maximumHarvest() == 1,
            "Phosphate gives a 75% chance of one bonus item");
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void potashAloneRaisesTheBonusAmount(GameTestHelper h) {
        var potash = FertilizerNutrients.of(CEItems.POTASH.get());
        var phosphate = FertilizerNutrients.of(CEItems.PHOSPHATE_FERTILIZER.get());
        var random = RandomSource.create(3);
        int most = 0, potashFound = 0;
        for (int i = 0; i < 200; i++) {
            most = Math.max(most, potash.rollHarvest(random));
            potashFound += potash.rollHarvest(random);
            h.assertTrue(phosphate.rollHarvest(random) <= 1, "Phosphate never gives more than one");
        }
        h.assertTrue(potash.growthStages() == 0 && potash.maximumHarvest() > phosphate.maximumHarvest() && most == 3 && potashFound > 0,
            "Potash alone gives a larger bonus amount and no growth");
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void npkSynergyReachesTheOldProfileAndMagnesiumExtendsIt(GameTestHelper h) {
        var npk = npk();
        h.assertTrue(npk.balanced() && npk.growthStages() == 2 && npk.growthUses(npk.n()) == 4 && npk.harvestChance() == 100
            && npk.minimumHarvest() == 2 && npk.maximumHarvest() == 3 && npk.duration() >= 48_000, "NPK keeps the former profile");
        var split = FertilizerNutrients.NONE;
        for (var item : new Item[] {CEItems.UREA.get(), CEItems.PHOSPHATE_FERTILIZER.get(), CEItems.POTASH.get()})
            split = split.plus(FertilizerNutrients.of(item));
        h.assertTrue(split.balanced() && split.growthStages() == 2 && split.maximumHarvest() >= 3, "Single fertilizers combine the same way");
        h.assertTrue(npk.plus(FertilizerNutrients.of(CEItems.MAGNESIUM_SULFATE.get())).duration() > npk.duration(), "Magnesium lengthens the effect");
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void nutrientDataMapIsReadFromTheDatapack(GameTestHelper h) {
        h.assertTrue(CEItems.UREA.get().builtInRegistryHolder().getData(FertilizerNutrients.TYPE).equals(new FertilizerNutrients(4, 0, 0, 0, 1))
            && FertilizerNutrients.of(CEItems.POTASH.get()).k() == 3 && FertilizerNutrients.of(CEItems.MAGNESIUM_SULFATE.get()).mg() == 2
            && FertilizerNutrients.of(Items.BONE_MEAL).isEmpty(), "The bundled data map gives each item its nutrients");
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void treatmentsSavedBeforeNutrientsStillLoad(GameTestHelper h) {
        var level = h.getLevel();
        var old = new CompoundTag();
        var rows = new net.minecraft.nbt.ListTag();
        for (var name : new String[] {"npk", "unknown"}) {
            var row = new CompoundTag();
            row.putLong("Pos", name.length());
            row.putString("Crop", "minecraft:wheat");
            row.putString("Fertilizer", name);
            row.putLong("Expires", 1_000_000);
            row.putInt("Uses", 3);
            rows.add(row);
        }
        old.put("Crops", rows);
        var saved = FertilizedCrops.load(old, level.registryAccess()).save(new CompoundTag(), level.registryAccess()).getList("Crops", Tag.TAG_COMPOUND);
        h.assertTrue(saved.size() == 1 && saved.getCompound(0).getInt("N") == 2 && saved.getCompound(0).getInt("K") == 2
            && saved.getCompound(0).getInt("Uses") == 3, "The old NPK row becomes N2 P2 K2 and the unknown row is dropped");
        h.succeed();
    }

    private static int wheatDrops(GameTestHelper h, BlockPos absolute) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(absolute).inflate(1)).stream()
            .map(ItemEntity::getItem).filter(stack -> stack.is(Items.WHEAT)).mapToInt(ItemStack::getCount).sum();
    }

    private static int collectWithHarvester(GameTestHelper h, BlockPos absolute) {
        var items = new ArrayList<ItemStack>();
        BlockHelper.destroyBlockAs(h.getLevel(), absolute, null, ItemStack.EMPTY, 0, items::add);
        return items.stream().filter(stack -> stack.is(Items.WHEAT)).mapToInt(ItemStack::getCount).sum();
    }
}
