package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import net.createkombinat.block.StainlessStraightPipeBlock;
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
        return CETransport.STAINLESS_STRAIGHT_PIPE.get().getAxisState(axis);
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
    public static void floorClickMakesBend(GameTestHelper h) {
        h.setBlock(PIPE.west(), straight(Direction.Axis.X));
        h.setBlock(PIPE, straight(Direction.Axis.X));
        h.setBlock(PIPE.north().below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var block = CETransport.STAINLESS_STRAIGHT_PIPE.get();
        player.setItemInHand(InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(block));
        var floor = h.absolutePos(PIPE.north().below());
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(floor).add(0,.5,0),Direction.UP,floor,false);
        var context = new net.minecraft.world.item.context.BlockPlaceContext(player,InteractionHand.MAIN_HAND,player.getMainHandItem(),hit);
        h.setBlock(PIPE.north(), block.getStateForPlacement(context));
        var bend = h.getBlockState(PIPE);
        h.assertTrue(FluidPipeBlock.isOpenAt(bend,Direction.WEST) && FluidPipeBlock.isOpenAt(bend,Direction.NORTH)
            && !FluidPipeBlock.isOpenAt(bend,Direction.EAST), "Floor placement connects a bend");
        h.succeed();
    }

    @GameTest(template="test_petrochemical")
    public static void elbowAndWrenchRoutes(GameTestHelper h) {
        var block = CETransport.STAINLESS_STRAIGHT_PIPE.get();
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, com.simibubi.create.AllItems.WRENCH.asStack());
        BlockPos at = h.absolutePos(PIPE);
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(at),Direction.UP,at,false);
        var context = new UseOnContext(player,InteractionHand.MAIN_HAND,hit);
        h.setBlock(PIPE, straight(Direction.Axis.X));
        ((SmartBlockEntity)h.getBlockEntity(PIPE)).tick();
        var sides = java.util.EnumSet.noneOf(Direction.class);
        for (Direction side : new Direction[]{Direction.WEST,Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.UP,Direction.DOWN}) {
            h.setBlock(PIPE.relative(side), straight(side.getAxis()));
            sides.add(side);
            int n = sides.size();
            if (n < 2) continue;
            var seen = new java.util.HashSet<java.util.Set<Direction>>();
            var initial = h.getBlockState(PIPE);
            for (int k = 0; k < n*(n-1)/2; k++) {
                var state = h.getBlockState(PIPE);
                var open = java.util.EnumSet.noneOf(Direction.class);
                for (Direction d : Direction.values()) if (FluidPipeBlock.isOpenAt(state,d)) open.add(d);
                h.assertTrue(open.size()==2 && sides.containsAll(open) && seen.add(open), "Invalid or repeated route "+open+" for "+sides);
                block.onWrenched(state,context);
            }
            for (Direction d : Direction.values())
                h.assertTrue(FluidPipeBlock.isOpenAt(initial,d)==FluidPipeBlock.isOpenAt(h.getBlockState(PIPE),d),"Cycle returns to first route");
        }
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=250)
    public static void elbowMovesWaterWithoutFeedingTheThirdBranch(GameTestHelper h) {
        var source = line(h,3,1,5,Direction.SOUTH,Fluids.WATER);
        var end = PIPE.north(2);
        h.setBlock(end, AllBlocks.FLUID_TANK.getDefaultState());
        h.setBlock(PIPE.north(), straight(Direction.Axis.Z));
        h.setBlock(PIPE, StainlessStraightPipeBlock.route(straight(Direction.Axis.X),Direction.WEST,Direction.NORTH));
        var dest = fluids(h,end);
        var unused = fluids(h,PIPE.east(2));
        h.succeedWhen(()->h.assertTrue(dest.getFluidInTank(0).getAmount()==1000 && unused.getFluidInTank(0).isEmpty()
            && source.getFluidInTank(0).isEmpty(),"The selected bend carries all water without splitting"));
    }

    @GameTest(template="test_petrochemical")
    public static void savedStraightRouteKeepsBothOpenFaces(GameTestHelper h) {
        var saved=net.minecraft.nbt.NbtUtils.writeBlockState(straight(Direction.Axis.Z));
        var lookup=h.getLevel().holderLookup(net.minecraft.core.registries.Registries.BLOCK);
        h.setBlock(PIPE,net.minecraft.nbt.NbtUtils.readBlockState(lookup,saved));
        h.runAfterDelay(2,()->{
            var state=h.getBlockState(PIPE);
            h.assertTrue(state.getValue(BlockStateProperties.AXIS)==Direction.Axis.Z,"Saved axis is preserved");
            for (Direction d : Direction.values())
                h.assertTrue(FluidPipeBlock.isOpenAt(state,d)==(d.getAxis()==Direction.Axis.Z),"Saved route is preserved");
            h.succeed();
        });
    }
}
