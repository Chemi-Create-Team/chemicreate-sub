package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.StirredTankBlockEntity;
import net.createkombinat.chemistry.ReactorModule;
import net.createkombinat.guide.GuideSelector;
import net.createkombinat.guide.ReactorGuide;
import net.createkombinat.registry.CEBlocks;
import net.createkombinat.registry.CEMetals;
import net.createkombinat.registry.CEReactor;
import net.createkombinat.registry.CETransport;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public final class StructureGuideGameTests {
    private static final BlockPos BASE = new BlockPos(21, 2, 4);



    @GameTest(template = "test_empty")
    public static void reactorGuideOffersEverySectionCountTheScanAccepts(GameTestHelper helper) {
        BlockPos base = new BlockPos(1, 1, 1);
        var vessel = ReactorGuide.layouts(base, ReactorModule.STIRRED);
        helper.assertTrue(vessel.size() == 3 && vessel.get(0).cells().size() == 2 * 9 && vessel.get(2).cells().size() == 4 * 9, "Vessel: a 3x3 stirred vessel of two to four layers over its stirrer");
        helper.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void finishedStirredTanksNeverSuggestAnotherLayer(GameTestHelper helper) {
        var level = helper.getLevel();
        var layouts = ReactorGuide.layouts(helper.absolutePos(BASE), ReactorModule.STIRRED);
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
                if (y == 1 && x == 2 && z == 2) {
                    var plan = GuideSelector.choose(level, layouts);
                    helper.assertTrue(plan != null && plan.missing().size() == 1
                        && plan.missing().getFirst().pos().equals(helper.absolutePos(BASE.offset(x, y, z))),
                        "Only the missing corner should be suggested");
                }
                helper.setBlock(BASE.offset(x, y, z), CETransport.STIRRED_TANK.get());
            }
            if (y >= 1) helper.assertTrue(GuideSelector.choose(level, layouts) == null,
                "No expansion ghosts above a complete " + (y + 1) + "-layer vessel");
        }
        helper.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void storageVesselsDoNotShowProcessExpansionGhosts(GameTestHelper helper) {
        var guide = new ReactorGuide();var level = helper.getLevel();
        for (int width = 2; width <= 3; width++) {
            BlockPos origin = BASE.east((width - 2) * 8);
            for (int x = 0; x < width; x++) for (int z = 0; z < width; z++) helper.setBlock(origin.offset(x, 0, z), CETransport.COVERED_STIRRED_TANK.get());
            var owner = ((StirredTankBlockEntity) helper.getBlockEntity(origin)).getControllerBE();
            helper.assertTrue(guide.anchor(owner) == null && guide.layouts(level, owner.getBlockPos()).isEmpty(), "Plain storage has no process assembly preview at width " + width);
            if (width == 2) {
                helper.setBlock(origin.offset(1, 1, 1), com.simibubi.create.AllBlocks.SHAFT.get());
                helper.assertTrue(guide.anchor(owner) == null && guide.layouts(level, owner.getBlockPos()).isEmpty(), "A stirrer on a 2x2 tank cannot request a process preview");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void tankGuideStartsFromOneCasingAndReusesWhatIsBuilt(GameTestHelper helper) {
        var casing = CEBlocks.TANK_CASING.get().defaultBlockState();
        var level = helper.getLevel();
        var guide = new net.createkombinat.guide.TankGuide();
        BlockPos first = BASE.offset(0, 0, 1);
        helper.setBlock(first, casing);
        var layouts = guide.layouts(level, helper.absolutePos(first));
        helper.assertTrue(layouts.size() == (net.createkombinat.block.TankFootprint.MAX_DIAMETER - net.createkombinat.block.TankFootprint.MIN_DIAMETER + 1) * 1, "One casing offers every diameter at the minimum height");
        var plan = GuideSelector.choose(level, layouts);
        int ghosts = (int) plan.layout().cells().stream().filter(cell -> cell.ghost() != null).count();
        helper.assertTrue(plan.layout().name().equals("4 wide, 2 high") && plan.missing().size() == ghosts - 1, "The smallest tank is asked for, minus the casing already there: " + plan.layout().name());
        // A foreign block in the first candidate's wall rules it out; the guide moves on instead of drawing through it.
        var blocked = plan.missing().get(plan.missing().size() / 2).pos();
        level.setBlock(blocked, Blocks.STONE.defaultBlockState(), 3);
        var next = GuideSelector.choose(level, guide.layouts(level, helper.absolutePos(first)));
        helper.assertTrue(next == null || !next.layout().name().equals("4 wide, 2 high"), "A blocked candidate is not guided");
        level.setBlock(blocked, Blocks.AIR.defaultBlockState(), 3);
        helper.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void tankGuideLeavesAFormedTankAlone(GameTestHelper helper) {
        var casing = CEBlocks.TANK_CASING.get().defaultBlockState();
        int d = net.createkombinat.block.TankFootprint.MIN_DIAMETER;
        var casings = new java.util.ArrayList<net.minecraft.world.level.block.entity.BlockEntity>();
        for (int x = 0; x < d; x++) for (int z = 0; z < d; z++) {
            if (!net.createkombinat.block.TankFootprint.contains(x, z, d)) continue;
            for (int y = 0; y <= (net.createkombinat.block.TankFootprint.isWall(x, z, d) ? 2 : 0); y++) helper.setBlock(BASE.offset(x, y, z), casing);
        }
        helper.runAfterDelay(5, () -> {
            for (int x = 0; x < d; x++) for (int z = 0; z < d; z++) if (net.createkombinat.block.TankFootprint.contains(x, z, d)) casings.add(helper.getBlockEntity(BASE.offset(x, 0, z)));
            ((net.createkombinat.block.entity.TankCasingBlockEntity) casings.get(0)).refresh();
            var guide = new net.createkombinat.guide.TankGuide();
            helper.assertTrue(casings.stream().anyMatch(be -> be instanceof net.createkombinat.block.entity.TankCasingBlockEntity tank && tank.isFormed()), "The tank forms");
            helper.assertTrue(casings.stream().allMatch(be -> guide.anchor(be, casings) == null), "No casing of a formed tank starts a guide");
            helper.succeed();
        });
    }

    @GameTest(template = "test_fractionation")
    public static void aSteelSphereStaysOrdinaryBuildingBlocks(GameTestHelper helper) {
        int diameter = 6;
        java.util.function.Predicate<BlockPos> inside = pos -> {
            if (pos.getX() < 0 || pos.getY() < 0 || pos.getZ() < 0
                || pos.getX() >= diameter || pos.getY() >= diameter || pos.getZ() >= diameter) return false;
            int x = 2 * pos.getX() - diameter + 1, y = 2 * pos.getY() - diameter + 1, z = 2 * pos.getZ() - diameter + 1;
            return x * x + y * y + z * z <= diameter * diameter;
        };
        var positions = new java.util.ArrayList<BlockPos>();
        for (int x = 0; x < diameter; x++) for (int y = 0; y < diameter; y++) for (int z = 0; z < diameter; z++) {
            BlockPos pos = new BlockPos(x, y, z);
            if (!inside.test(pos) || java.util.Arrays.stream(net.minecraft.core.Direction.values()).allMatch(side -> inside.test(pos.relative(side)))) continue;
            positions.add(BASE.offset(pos));
            helper.setBlock(BASE.offset(pos), net.minecraft.world.level.block.Blocks.IRON_BLOCK);
        }
        helper.runAfterDelay(10, () -> {
            helper.assertTrue(!positions.isEmpty(), "The test builds a complete sphere");
            for (BlockPos pos : positions) helper.assertTrue(helper.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.IRON_BLOCK)
                && helper.getLevel().getBlockEntity(helper.absolutePos(pos)) == null, "Iron stays iron without forming a retired gas holder");
            helper.succeed();
        });
    }
}
