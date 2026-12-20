package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.pipes.AxisPipeBlock;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import net.createkombinat.CreateKombinat;
import net.createkombinat.registry.CETransport;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public final class StainlessStraightPipeGameTests {
    private static final BlockPos PIPE=new BlockPos(3,2,3);

    private static BlockState straight(Direction.Axis axis) {
        return CETransport.STAINLESS_STRAIGHT_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS,axis);
    }
    private static IFluidHandler fluids(GameTestHelper h,BlockPos p) {
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,h.absolutePos(p),Direction.WEST);
    }
    /** A tank at x=from, a pump after it, straight pipes along X and a tank at x=to, with a motor and cogwheel on the side given by {@code drive}; returns the filled source. */
    private static IFluidHandler line(GameTestHelper h,int z,int from,int to,Direction drive,Fluid fluid) {
        var tank=AllBlocks.FLUID_TANK.get().defaultBlockState();
        h.setBlock(new BlockPos(from,2,z),tank);h.setBlock(new BlockPos(to,2,z),tank);
        BlockPos pump=new BlockPos(from+1,2,z);
        h.setBlock(pump,AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
        for(int x=from+2;x<to;x++) h.setBlock(new BlockPos(x,2,z),straight(Direction.Axis.X));
        h.setBlock(pump.relative(drive),AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        BlockPos motor=pump.relative(drive).west();
        h.setBlock(motor,AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
        h.runAfterDelay(5,()->((CreativeMotorBlockEntity)h.getBlockEntity(motor)).generatedSpeed.setValue(256));
        var source=fluids(h,new BlockPos(from,2,z));
        h.assertTrue(source!=null && fluids(h,new BlockPos(to,2,z))!=null && source.fill(new FluidStack(fluid,1000),IFluidHandler.FluidAction.EXECUTE)==1000,"A finite source and an exposed destination must exist");
        return source;
    }

    @GameTest(template="test_petrochemical",timeoutTicks=250)
    public static void straightPipesCarryAFluidToTheEndOfTheLine(GameTestHelper h) {
        var source=line(h,3,1,6,Direction.SOUTH,Fluids.WATER);var dest=fluids(h,new BlockPos(6,2,3));
        h.succeedWhen(()->h.assertTrue(dest.getFluidInTank(0).getAmount()==1000 && dest.getFluidInTank(0).is(Fluids.WATER) && source.getFluidInTank(0).isEmpty(),
            "The line must deliver all 1000 mB: source="+source.getFluidInTank(0)+" target="+dest.getFluidInTank(0)));
    }
    @GameTest(template="test_petrochemical",timeoutTicks=250)
    public static void adjacentStraightLinesNeverExchangeFluid(GameTestHelper h) {
        var water=line(h,3,1,6,Direction.SOUTH,Fluids.WATER);var lava=line(h,2,0,5,Direction.NORTH,Fluids.LAVA);
        var waterEnd=fluids(h,new BlockPos(6,2,3));var lavaEnd=fluids(h,new BlockPos(5,2,2));
        h.succeedWhen(()-> {
            h.assertTrue(waterEnd.getFluidInTank(0).getAmount()==1000 && waterEnd.getFluidInTank(0).is(Fluids.WATER) && water.getFluidInTank(0).isEmpty(),"The water line delivers only water: "+waterEnd.getFluidInTank(0));
            h.assertTrue(lavaEnd.getFluidInTank(0).getAmount()==1000 && lavaEnd.getFluidInTank(0).is(Fluids.LAVA) && lava.getFluidInTank(0).isEmpty(),"The lava line delivers only lava, none of it lost to the water line: "+lavaEnd.getFluidInTank(0));
        });
    }
    @GameTest(template="test_petrochemical")
    public static void aRegularPipeBesideAStraightPipeStaysUnconnected(GameTestHelper h) {
        h.setBlock(PIPE,straight(Direction.Axis.X));
        BlockPos beside=PIPE.north();
        var regular=CETransport.STAINLESS_PIPE.get();
        BlockState placed=regular.updateBlockState(regular.defaultBlockState(),Direction.EAST,null,h.getLevel(),h.absolutePos(beside));
        h.assertTrue(!placed.getValue(FluidPipeBlock.SOUTH),"A regular pipe never opens towards the side of a straight pipe: "+placed);
        h.setBlock(beside,placed);
        h.setBlock(PIPE.east(),regular.defaultBlockState().setValue(FluidPipeBlock.WEST,true).setValue(FluidPipeBlock.EAST,true));
        h.runAfterDelay(5,()-> {
            BlockState pipe=h.getBlockState(PIPE);
            h.assertTrue(pipe.is(CETransport.STAINLESS_STRAIGHT_PIPE.get()) && pipe.getValue(BlockStateProperties.AXIS)==Direction.Axis.X,"The straight pipe keeps its block and axis: "+pipe);
            h.assertTrue(!h.getBlockState(beside).getValue(FluidPipeBlock.SOUTH),"The regular pipe stays closed on that face: "+h.getBlockState(beside));
            h.assertTrue(!AxisPipeBlock.isOpenAt(pipe,Direction.NORTH) && !AxisPipeBlock.isOpenAt(pipe,Direction.UP) && AxisPipeBlock.isOpenAt(pipe,Direction.EAST) && AxisPipeBlock.isOpenAt(pipe,Direction.WEST),
                "The straight pipe is open on its own axis only: "+pipe);
            h.succeed();
        });
    }
    @GameTest(template="test_petrochemical")
    public static void wrenchingOnlySelectsConnectableAxes(GameTestHelper h) {
        var player=h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos at=h.absolutePos(PIPE);
        var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(at).add(0,.5,0),Direction.UP,at,false);
        h.setBlock(PIPE,straight(Direction.Axis.X));
        var wrench=(com.simibubi.create.content.equipment.wrench.IWrenchable)CETransport.STAINLESS_STRAIGHT_PIPE.get();
        Direction.Axis[] expected={Direction.Axis.X,Direction.Axis.X,Direction.Axis.X,Direction.Axis.Z,Direction.Axis.X,Direction.Axis.Y};
        for(int step=0;step<expected.length;step++) {
            var axis=expected[step];
            switch(step) {
                case 1 -> h.setBlock(PIPE.east(),straight(Direction.Axis.X));
                case 2 -> {
                    h.setBlock(PIPE.west(),straight(Direction.Axis.X));
                    h.setBlock(PIPE.north(),straight(Direction.Axis.X));
                }
                case 3 -> h.setBlock(PIPE.south(),straight(Direction.Axis.Z));
                case 5 -> h.setBlock(PIPE.above(),AllBlocks.FLUID_TANK.getDefaultState());
            }
            // A placed pipe's behaviours initialise on its first tick, which Create's wrench relies on.
            if(h.getBlockEntity(PIPE) instanceof SmartBlockEntity pipe) pipe.tick();
            player.setItemInHand(InteractionHand.MAIN_HAND,com.simibubi.create.AllItems.WRENCH.asStack());
            wrench.onWrenched(h.getBlockState(PIPE),new UseOnContext(player,InteractionHand.MAIN_HAND,hit));
            BlockState pipe=h.getBlockState(PIPE);
            h.assertTrue(pipe.is(CETransport.STAINLESS_STRAIGHT_PIPE.get()) && pipe.getValue(BlockStateProperties.AXIS)==axis,"Step "+step+" expects "+axis+" and keeps it a straight pipe: "+pipe);
        }
        var casing=AllBlocks.COPPER_CASING.asStack();player.setItemInHand(InteractionHand.MAIN_HAND,casing);
        h.getBlockState(PIPE).useItemOn(casing,h.getLevel(),player,InteractionHand.MAIN_HAND,hit);
        h.assertTrue(h.getBlockState(PIPE).is(CETransport.STAINLESS_STRAIGHT_PIPE.get()),"Copper casing leaves the straight pipe as it is: "+h.getBlockState(PIPE));
        h.assertTrue(h.getBlockState(PIPE).getCloneItemStack(hit,h.getLevel(),at,player).is(CETransport.STAINLESS_STRAIGHT_PIPE.get().asItem()),"Pick block gives the straight pipe itself");
        h.succeed();
    }
}
