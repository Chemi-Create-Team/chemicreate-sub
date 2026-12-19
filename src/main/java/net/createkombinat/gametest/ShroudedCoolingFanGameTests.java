package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.CoolingFanBlock;
import net.createkombinat.block.CoolingFanShroudBlock;
import net.createkombinat.registry.CEProcessBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class ShroudedCoolingFanGameTests {
    private static final BlockPos FLOOR = new BlockPos(5, 3, 5);

    private static ItemStack place(GameTestHelper h, ItemStack stack) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        h.setBlock(FLOOR, net.minecraft.world.level.block.Blocks.STONE); // the template is open air here
        var floor = h.absolutePos(FLOOR);
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(floor).add(0, .5, 0), Direction.UP, floor, false)));
        return stack;
    }
    /** What ServerPlayerGameMode does for a survival break. */
    private static void mine(GameTestHelper h, net.minecraft.world.entity.player.Player player, BlockPos rel) {
        var level = h.getLevel();
        var pos = h.absolutePos(rel);
        var state = level.getBlockState(pos);
        var be = level.getBlockEntity(pos);
        state.getBlock().playerWillDestroy(level, pos, state, player);
        if (level.removeBlock(pos, false)) state.getBlock().playerDestroy(level, player, pos, state, be, player.getMainHandItem());
    }
    private static int shrouds(GameTestHelper h, BlockPos hub) {
        int count = 0;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            if ((dx != 0 || dz != 0) && h.getBlockState(hub.offset(dx, 0, dz)).getBlock() instanceof CoolingFanShroudBlock) count++;
        return count;
    }
    private static int items(GameTestHelper h, net.minecraft.world.item.Item item) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(FLOOR)).inflate(6), e -> e.getItem().is(item)).stream().mapToInt(e -> e.getItem().getCount()).sum();
    }
    @GameTest(template = "test_fractionation")
    public static void itemPlacesTheFanAndEightOrientedShrouds(GameTestHelper h) {
        var hub = FLOOR.above();
        var stack = place(h, new ItemStack(CEProcessBlocks.SHROUDED_COOLING_FAN.get()));
        h.assertTrue(stack.isEmpty(), "The item is consumed");
        h.assertTrue(h.getBlockState(hub).getBlock() instanceof CoolingFanBlock && shrouds(h, hub) == 8, "Fan and eight shrouds are placed");
        var side = h.getBlockState(hub.north());
        var corner = h.getBlockState(hub.north().east());
        h.assertTrue(side.getValue(CoolingFanShroudBlock.PART) == CoolingFanShroudBlock.Part.SIDE && side.getValue(CoolingFanShroudBlock.FACING) == Direction.SOUTH
            && corner.getValue(CoolingFanShroudBlock.PART) == CoolingFanShroudBlock.Part.CORNER, "Shrouds face the hub");
        h.assertTrue(CoolingFanBlock.hasRing(h.getLevel(), h.absolutePos(hub)), "The ring is complete");
        h.succeed();
    }
    @GameTest(template = "test_fractionation")
    public static void obstructedPlacementKeepsTheItemAndPlacesNothing(GameTestHelper h) {
        var hub = FLOOR.above();
        h.setBlock(hub.east().south(), Blocks.STONE);
        var stack = place(h, new ItemStack(CEProcessBlocks.SHROUDED_COOLING_FAN.get()));
        h.assertTrue(stack.getCount() == 1 && shrouds(h, hub) == 0 && !(h.getBlockState(hub).getBlock() instanceof CoolingFanBlock), "Nothing is placed and the item stays");
        h.succeed();
    }
    @GameTest(template = "test_fractionation")
    public static void breakingAShroudRemovesAllNineAndDropsOneItem(GameTestHelper h) {
        var hub = FLOOR.above();
        place(h, new ItemStack(CEProcessBlocks.SHROUDED_COOLING_FAN.get()));
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.NETHERITE_PICKAXE));
        mine(h, player, hub.west().north());
        h.assertTrue(shrouds(h, hub) == 0 && h.getBlockState(hub).isAir(), "All nine blocks are removed");
        h.assertTrue(items(h, CEProcessBlocks.SHROUDED_COOLING_FAN.get()) == 1 && items(h, CEProcessBlocks.COOLING_FAN.asItem()) == 0 && items(h, com.simibubi.create.AllItems.IRON_SHEET.get()) == 0,
            "Exactly one shrouded fan is dropped");
        h.succeed();
    }
    @GameTest(template = "test_fractionation")
    public static void aloneFanDropsThePlainFan(GameTestHelper h) {
        var hub = FLOOR.above();
        h.setBlock(hub, CEProcessBlocks.COOLING_FAN.get());
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.NETHERITE_PICKAXE));
        mine(h, player, hub);
        h.assertTrue(items(h, CEProcessBlocks.COOLING_FAN.asItem()) == 1 && items(h, CEProcessBlocks.SHROUDED_COOLING_FAN.get()) == 0, "A lone fan drops the plain fan");
        h.succeed();
    }
    @GameTest(template = "test_fractionation")
    public static void placedFanFormsTheCoolingTower(GameTestHelper h) {
        var fan = new BlockPos(5, 7, 5);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = 0; y < 3; y++)
            h.setBlock(fan.offset(x, y - 3, z), CEProcessBlocks.COOLER_RADIATOR.get().defaultBlockState().setValue(net.createkombinat.block.CoolerRadiatorBlock.FACING, Direction.NORTH));
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var stack = new ItemStack(CEProcessBlocks.SHROUDED_COOLING_FAN.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var top = h.absolutePos(fan.below());
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(top).add(0, .5, 0), Direction.UP, top, false)));
        var centre = (net.createkombinat.block.entity.RadiatorBlockEntity) h.getBlockEntity(fan.below(3));
        centre.lazyTick();
        h.assertTrue(centre.owner() != null && centre.owner().fanCount() == 1, "The tower forms with the placed fan");
        h.succeed();
    }
}
