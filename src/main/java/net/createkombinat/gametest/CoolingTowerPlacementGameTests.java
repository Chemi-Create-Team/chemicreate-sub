package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.CoolerRadiatorBlock;
import net.createkombinat.block.entity.RadiatorBlockEntity;
import net.createkombinat.registry.CEProcessBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class CoolingTowerPlacementGameTests {
    private static boolean place(GameTestHelper h, Player player, BlockPos pos, Direction face) {
        var at=h.absolutePos(pos);
        var hit=new BlockHitResult(Vec3.atCenterOf(at).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5)),face,at,false);
        return player.getMainHandItem().useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit)).consumesAction();
    }

    private static void check(GameTestHelper h, CoolerRadiatorBlock tower) {
        var base=new BlockPos(4,2,4);
        var corner=base.offset(1,2,1);
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        player.setYRot(Direction.SOUTH.toYRot());
        var stack=new ItemStack(tower,3);
        player.setItemInHand(InteractionHand.MAIN_HAND,stack);
        h.setBlock(base.below(),Blocks.STONE);
        h.setBlock(corner,Blocks.STONE);
        h.assertTrue(!place(h,player,base.below(),Direction.UP) && stack.getCount()==3 && h.getBlockState(base).isAir(),"Blocked corner rejects the entire tower");
        h.setBlock(corner,Blocks.AIR);
        h.assertTrue(place(h,player,base.below(),Direction.UP) && stack.getCount()==2,"One item places a complete tower");
        var root=(RadiatorBlockEntity)h.getBlockEntity(base);
        root.lazyTick();
        for (var pos:BlockPos.betweenClosed(base.offset(-1,0,-1),corner)) {
            var part=h.getBlockState(pos);
            h.assertTrue(part.is(tower) && part.getValue(CoolerRadiatorBlock.BODY) && CoolerRadiatorBlock.base(pos,part).equals(base),"Body before fan at "+pos);
        }
        h.assertTrue(root.owner()==null && h.getBlockState(base.above(3)).isAir(),"The fan is separate");
        player.setYRot(Direction.EAST.toYRot());
        h.assertTrue(place(h,player,corner,Direction.EAST) && stack.getCount()==1,"Clicking a corner snaps the next body");
        h.assertTrue(CoolerRadiatorBlock.joinsShell(h.getBlockState(base.east()),h.getBlockState(base.east(2)),Direction.EAST),"Snapped facing and height");
        player.setItemInHand(InteractionHand.MAIN_HAND,CEProcessBlocks.SHROUDED_COOLING_FAN.toStack());
        h.assertTrue(place(h,player,base.above(2),Direction.UP),"Existing shrouded fan fits");
        root.lazyTick();
        h.assertTrue(root.owner()==root,"Fan activates the tower");
        h.setBlock(base.above(3),Blocks.AIR);
        root.lazyTick();
        h.assertTrue(root.owner()==null && h.getBlockState(corner).getValue(CoolerRadiatorBlock.SECTION)==CoolerRadiatorBlock.Section.TOP,"Body remains after fan removal");
        h.getLevel().destroyBlock(h.absolutePos(corner),true);
        for (var pos:BlockPos.betweenClosed(base.offset(-1,0,-1),corner))
            h.assertTrue(h.getBlockState(pos).isAir() && h.getBlockState(pos.east(3)).is(tower),"Only the selected body breaks");
        int count=h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(h.absolutePos(corner)).inflate(4)).stream()
            .map(ItemEntity::getItem).filter(item->item.is(tower.asItem())).mapToInt(ItemStack::getCount).sum();
        h.assertTrue(count==1,"Expected one tower drop, got "+count);
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void openTowerPlacement(GameTestHelper h) { check(h,CEProcessBlocks.OPEN_COOLING_RADIATOR.get()); }

    @GameTest(template="test_fractionation")
    public static void closedTowerPlacement(GameTestHelper h) { check(h,CEProcessBlocks.COOLER_RADIATOR.get()); }
}
