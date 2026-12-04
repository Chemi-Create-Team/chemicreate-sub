package net.createplant.gametest;

import net.createplant.CreatePlant;
import net.createplant.block.*;
import net.createplant.block.entity.ReactorMachineBlockEntity;
import net.createplant.block.entity.ThermalPartBlockEntity;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreatePlant.MOD_ID)
@PrefixGameTestTemplate(false)
public class ExchangerAssemblyGameTests {

    @GameTest(template="test_fractionation")
    public static void aJacketClosesOnlyAroundAStraightLevelFluidPipeAndGivesBothBack(GameTestHelper h) {
        var level=h.getLevel();var player=h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var jacket=net.createplant.registry.CEHeating.JACKET_ITEM.get();
        var pipe=com.simibubi.create.AllBlocks.FLUID_PIPE.getDefaultState();
        for (Direction side:Direction.values()) pipe=pipe.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side),false);
        java.util.function.BiFunction<BlockPos,net.minecraft.world.level.block.state.BlockState,net.minecraft.world.InteractionResult> use=(at,state)->{
            if (state!=null) level.setBlock(at,state,3);
            var stack=new net.minecraft.world.item.ItemStack(jacket,2);player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,stack);
            var context=new net.minecraft.world.item.context.UseOnContext(player,net.minecraft.world.InteractionHand.MAIN_HAND,new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(at),Direction.UP,at,false));
            var result=stack.onItemUseFirst(context);
            return result==net.minecraft.world.InteractionResult.PASS ? stack.useOn(context) : result;
        };
        var straight=h.absolutePos(new BlockPos(3,2,3));
        var result=use.apply(straight,pipe.setValue(PipeBlock.EAST,true).setValue(PipeBlock.WEST,true));
        var state=level.getBlockState(straight);
        h.assertTrue(result.consumesAction() && state.is(ExchangerStructure.Kind.JACKET.controller()) && state.getValue(ThermalMachineBlock.FACING).getAxis()==Direction.Axis.X
            && player.getMainHandItem().getCount()==1,"Right-clicking a straight level pipe closes one jacket around it along the pipe and uses one jacket");
        var drops=Block.getDrops(state,level,straight,level.getBlockEntity(straight)).stream().map(net.minecraft.world.item.ItemStack::getItem).toList();
        h.assertTrue(drops.contains(jacket) && drops.contains(com.simibubi.create.AllBlocks.FLUID_PIPE.asItem()),"A broken jacketed pipe gives back the jacket and the pipe inside it");
        var bend=h.absolutePos(new BlockPos(3,2,6));
        use.apply(bend,pipe.setValue(PipeBlock.EAST,true).setValue(PipeBlock.NORTH,true));
        var riser=h.absolutePos(new BlockPos(6,2,6));
        use.apply(riser,pipe.setValue(PipeBlock.UP,true).setValue(PipeBlock.DOWN,true));
        h.assertTrue(com.simibubi.create.AllBlocks.FLUID_PIPE.has(level.getBlockState(bend)) && com.simibubi.create.AllBlocks.FLUID_PIPE.has(level.getBlockState(riser))
            && player.getMainHandItem().getCount()==2,"A bend or a riser keeps its pipe and the jacket");
        var floor=h.absolutePos(new BlockPos(6,1,3));
        use.apply(floor,null);
        h.assertTrue(level.getBlockState(floor.above()).isAir() && player.getMainHandItem().getCount()==2,"A jacket is not placed without a pipe");
        h.succeed();
    }

}
