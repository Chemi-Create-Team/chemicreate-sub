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
        var corner=base.offset(1,0,1);
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        player.setYRot(Direction.SOUTH.toYRot());
        var stack=new ItemStack(tower,9);
        player.setItemInHand(InteractionHand.MAIN_HAND,stack);
        h.setBlock(base.below(),Blocks.STONE);
        h.setBlock(corner,Blocks.STONE);
        h.assertTrue(!place(h,player,base.below(),Direction.UP) && stack.getCount()==9 && h.getBlockState(base).isAir(),"Blocked corner rejects the entire layer");
        h.setBlock(corner,Blocks.AIR);
        h.setBlock(corner.above(),Blocks.STONE);
        h.assertTrue(place(h,player,base.below(),Direction.UP) && stack.getCount()==8,"One item places only the bottom layer");
        var root=(RadiatorBlockEntity)h.getBlockEntity(base);
        var front=h.getBlockState(base).getValue(CoolerRadiatorBlock.FACING);
        root.lazyTick();
        h.assertTrue(root.owner()==null && h.getBlockState(base.above()).isAir(),"Bottom layer alone is inactive");
        h.assertTrue(!place(h,player,corner,Direction.UP) && stack.getCount()==8 && h.getBlockState(base.above()).isAir(),"Obstructed stacking consumes nothing");
        h.setBlock(corner.above(),Blocks.AIR);
        player.setYRot(Direction.EAST.toYRot());
        h.assertTrue(place(h,player,corner,Direction.EAST) && stack.getCount()==7,"Click any corner to stack the middle");
        root.lazyTick();
        h.assertTrue(root.owner()==null && h.getBlockState(base.above(2)).isAir(),"Two layers are inactive");
        h.assertTrue(place(h,player,corner,Direction.EAST) && stack.getCount()==6,"Stack the third layer");
        for (var pos:BlockPos.betweenClosed(base.offset(-1,0,-1),corner.above(2))) {
            var part=h.getBlockState(pos);
            h.assertTrue(part.is(tower) && part.getValue(CoolerRadiatorBlock.BODY) && CoolerRadiatorBlock.base(pos,part).equals(base),"Body before fan at "+pos);
        }
        h.assertTrue(h.getBlockState(base.above(2)).getValue(CoolerRadiatorBlock.FACING)==front,"Stacking keeps facing");
        root.lazyTick();
        h.assertTrue(root.owner()==null && h.getBlockState(base.above(3)).isAir(),"The fan is separate");
        h.assertTrue(!place(h,player,corner.above(),Direction.EAST) && stack.getCount()==6,"A fourth layer is rejected");
        player.setYRot(front.getOpposite().toYRot());
        h.setBlock(base.east(3).below(),Blocks.STONE);
        h.assertTrue(place(h,player,base.east(3).below(),Direction.UP), "Place the adjacent base");
        h.assertTrue(place(h,player,base.east(3),Direction.UP) && stack.getCount()==4,"Place a separate layer beside the tower");
        h.assertTrue(CoolerRadiatorBlock.joinsShell(h.getBlockState(base.east().above()),h.getBlockState(base.east(2).above()),Direction.EAST),"Snapped facing and height");
        player.setItemInHand(InteractionHand.MAIN_HAND,CEProcessBlocks.SHROUDED_COOLING_FAN.toStack());
        h.assertTrue(place(h,player,corner.above(2),Direction.UP),"Shrouded fan fits when clicking a top corner");
        root.lazyTick();
        h.assertTrue(root.owner()==root,"Fan activates the tower");

        player.setItemInHand(InteractionHand.MAIN_HAND,stack);
        for (int y:new int[]{1,0,2}) {
            var broken=corner.above(y);
            h.getLevel().destroyBlock(h.absolutePos(broken),true);
            for (var pos:BlockPos.betweenClosed(base.offset(-1,0,-1),corner.above(2))) {
                var state=h.getBlockState(pos);
                if (pos.getY()==base.getY()+y)
                    h.assertTrue(state.isAir(),"Only the selected layer breaks at "+pos);
                else h.assertTrue(state.is(tower) && state.getValue(CoolerRadiatorBlock.BODY)
                    && CoolerRadiatorBlock.base(pos,state).equals(base),"Other layers keep their formed-style states at "+pos);
            }
            h.assertTrue(h.getBlockState(base.east(3).above()).is(tower),"Adjacent layer survives");
            h.assertTrue(h.getBlockState(base.above(3)).is(CEProcessBlocks.COOLING_FAN.get()),"Fan survives");
            var remaining=(RadiatorBlockEntity)h.getBlockEntity(base.above(y==0 ? 1 : 0));
            remaining.lazyTick();
            h.assertTrue(remaining.owner()==null && remaining.port(null)==null,"Incomplete tower is inactive");
            h.assertTrue(place(h,player,y==0 ? base.below() : y==1 ? base.above(2) : broken.below(),
                y==1 ? Direction.DOWN : Direction.UP),"Rebuild missing layer");
            root=(RadiatorBlockEntity)h.getBlockEntity(base);
            root.lazyTick();
            h.assertTrue(root.owner()==root,"Rebuilt tower activates");
        }
        int count=h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(h.absolutePos(corner)).inflate(4)).stream()
            .map(ItemEntity::getItem).filter(item->item.is(tower.asItem())).mapToInt(ItemStack::getCount).sum();
        h.assertTrue(count==3 && stack.getCount()==1,"Each broken layer drops and consumes one item, got "+count);
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void openTowerPlacement(GameTestHelper h) { check(h,CEProcessBlocks.OPEN_COOLING_RADIATOR.get()); }

    @GameTest(template="test_fractionation")
    public static void closedTowerPlacement(GameTestHelper h) { check(h,CEProcessBlocks.COOLER_RADIATOR.get()); }
}
