package net.createkombinat.narrow;

import java.util.HashSet;
import net.createkombinat.CreateKombinat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class NarrowGameTests {
    private static final int NS = (1 << Direction.NORTH.ordinal()) | (1 << Direction.SOUTH.ordinal());
    private static NarrowBE pipe(GameTestHelper h, int x, int z) {
        var pos = h.absolutePos(new BlockPos(x,2,z));
        h.getLevel().setBlockAndUpdate(pos,NarrowRegistry.BLOCK.get().defaultBlockState().setValue(NarrowBlock.AXIS,Direction.Axis.X));
        return (NarrowBE)h.getLevel().getBlockEntity(pos);
    }

    @GameTest(template="test_fractionation")
    public static void allSubsetsIncludingDiagonals(GameTestHelper h) {
        for (int subset=1;subset<16;subset++) {
            var be=pipe(h,1+subset%4,1+subset/4);
            int count=0;
            for (int c=0;c<4;c++) if ((subset & 1<<c)!=0)
                h.assertTrue(be.install(count++,c,NS,false),"Install corner "+c+" in subset "+subset);
            for (int c=0;c<4;c++)
                h.assertTrue((NarrowFlow.peer(be,c+4,Direction.SOUTH)>=0)==((subset & 1<<c)!=0),"Wrong quadrant "+c+" in "+subset);
        }
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void wrenchCoversAllFaceMasks(GameTestHelper h) {
        var be=pipe(h,2,2);
        be.install(0,0,NS,false);
        var seen=new HashSet<Integer>();
        for (int n=0;n<63;n++) {seen.add(be.mask(0));be.cycle(0);}
        h.assertTrue(seen.size()==63 && !seen.contains(0) && be.mask(0)==NS,"Wrench must cover all 63 nonempty masks");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void sharedShaftKeepsFourLanesSeparate(GameTestHelper h) {
        var from=pipe(h,2,1);
        var mid=pipe(h,2,2);
        var pump=pipe(h,2,3);
        var dest=pipe(h,2,4);
        var fluids=java.util.List.of(Fluids.WATER,Fluids.LAVA,net.createkombinat.registry.CEFluids.HYDROGEN_GAS.get(),net.createkombinat.registry.CEFluids.OXYGEN_GAS.get());
        for(int i=0;i<4;i++){
            from.install(i,i,NS,false);
            mid.install(3-i,i+4,NS,false);
            pump.install(i,i,NS,true);
            dest.install(3-i,i,NS,true);
            from.tanks[i].fill(new FluidStack(fluids.get(i),100),EXECUTE);
        }
        pump.setSpeed(64);dest.setSpeed(64);
        NarrowFlow.pump(pump,64,0);
        for(int i=0;i<4;i++) {
            var out=dest.tanks[3-i].getFluid();
            h.assertTrue(out.is(fluids.get(i)) && out.getAmount()==32 && from.tanks[i].getFluidAmount()==68,"Wrong lane or amount "+i+" "+out);
        }
        pump.cycle(1);
        NarrowFlow.pump(pump,64,4);
        h.assertTrue(from.tanks[1].getFluidAmount()==68 && from.tanks[0].getFluidAmount()==36,"Individual pump reversal");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void motorThroughShaftPumpsBetweenCreateTanks(GameTestHelper h) {
        var pump=pipe(h,3,3);
        h.assertTrue(pump.install(0,0,NS,true),"Install pump perpendicular to shaft");
        var center=new BlockPos(3,2,3);
        var axis=net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS;
        var facing=net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;
        h.setBlock(center.west(),com.simibubi.create.AllBlocks.SHAFT.getDefaultState().setValue(axis,Direction.Axis.X));
        h.setBlock(center.west(2).above(2),com.simibubi.create.AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(facing,Direction.EAST));
        for(var pos:java.util.List.of(center.north(),center.south())) h.setBlock(pos,com.simibubi.create.AllBlocks.FLUID_TANK.get());
        h.setBlock(center.west().above(2),com.simibubi.create.AllBlocks.SHAFT.getDefaultState().setValue(axis,Direction.Axis.X));
        com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem.createBelts(h.getLevel(),h.absolutePos(center.west()),h.absolutePos(center.west().above(2)));
        h.runAfterDelay(12,()->{
            h.assertTrue(pump.getSpeed()!=0,"Pump must take real kinetic speed");
            var source=pump.getSpeed()>0?center.north():center.south();
            var sink=pump.getSpeed()>0?center.south():center.north();
            var cap=net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK;
            var a=h.getLevel().getCapability(cap,h.absolutePos(source),Direction.DOWN);
            var b=h.getLevel().getCapability(cap,h.absolutePos(sink),Direction.DOWN);
            h.assertTrue(a!=null && b!=null && a.fill(new FluidStack(Fluids.WATER,1000),EXECUTE)==1000,"Fill finite tank");
            h.runAfterDelay(20,()->{
                int sent=b.getFluidInTank(0).getAmount();
                h.assertTrue(sent>0 && sent+a.getFluidInTank(0).getAmount()+pump.tanks[0].getFluidAmount()==1000,"Actual pump transfer conserves water");
                h.succeed();
            });
        });
    }

    @GameTest(template="test_fractionation")
    public static void survivalClicksInstallDiagonalAndExtend(GameTestHelper h) {
        var player=h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var stack=new net.minecraft.world.item.ItemStack(NarrowRegistry.PUMP.get(),4);
        var hand=net.minecraft.world.InteractionHand.MAIN_HAND;
        player.setItemInHand(hand,stack);
        var at=h.absolutePos(new BlockPos(3,2,1));
        h.getLevel().setBlockAndUpdate(at,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        for(int c:new int[]{1,2}) {
            var loc=net.minecraft.world.phys.Vec3.atLowerCornerOf(at).add(c==1?.75:.25,c==1?.25:.75,1);
            var hit=new net.minecraft.world.phys.BlockHitResult(loc,Direction.SOUTH,at,false);
            h.assertTrue(stack.useOn(new net.minecraft.world.item.context.UseOnContext(player,hand,hit)).consumesAction(),"Click diagonal corner "+c);
        }
        var placed=(NarrowBE)h.getLevel().getBlockEntity(at.south());
        h.assertTrue(placed.getBlockState().getShape(h.getLevel(),at.south()).toAabbs().stream().noneMatch(box -> box.contains(.5,.5,.5)), "No invisible support between diagonal pumps");
        h.assertTrue(placed.driven() && stack.getCount()==2,"Survival placement consumes one per lane");
        for(int c=0;c<4;c++) h.assertTrue((NarrowFlow.peer(placed,c,Direction.SOUTH)>=0)==(c==1||c==2),"Diagonal pair only");
        var end=net.minecraft.world.phys.Vec3.atLowerCornerOf(at.south()).add(.75,.25,1);
        var hit=new net.minecraft.world.phys.BlockHitResult(end,Direction.SOUTH,at.south(),false);
        h.assertTrue(stack.useOn(new net.minecraft.world.item.context.UseOnContext(player,hand,hit)).consumesAction(),"Extend clicked lane");
        var ext=(NarrowBE)h.getLevel().getBlockEntity(at.south(2));
        h.assertTrue(ext!=null && NarrowFlow.peer(ext,1,Direction.SOUTH)>=0 && stack.getCount()==1,"Extension preserves quadrant");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void everyPartitionAndDiagonalTransfer(GameTestHelper h) {
        var be=pipe(h,2,2);
        var patterns=new HashSet<Integer>();
        for(int i=0;i<4;i++) be.install(i,i,NS,false);
        for(int n=0;n<15;n++) {
            int code=0;
            for(int i=0;i<4;i++) code=code*4+be.group(i);
            patterns.add(code);
            be.cycleGroups();
        }
        h.assertTrue(patterns.size()==15 && be.group(3)==3,"15 partitions and back to independent");
        be.removeLane(0); be.removeLane(3);
        var pump=pipe(h,2,3);
        pump.install(0,1,NS,true);
        pump.setSpeed(64);
        be.tanks[2].fill(new FluidStack(Fluids.WATER,100),EXECUTE);
        NarrowFlow.pump(pump,64,0);
        h.assertTrue(pump.tanks[0].isEmpty(),"Diagonals isolated by default");
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atLowerCornerOf(be.getBlockPos()).add(.75,.375,.5),Direction.UP,be.getBlockPos(),false);
        var ctx=new net.minecraft.world.item.context.UseOnContext(h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL),net.minecraft.world.InteractionHand.MAIN_HAND,hit);
        NarrowRegistry.BLOCK.get().onWrenched(be.getBlockState(),ctx);
        NarrowFlow.pump(pump,64,4);
        h.assertTrue(pump.tanks[0].getFluidAmount()==32 && be.tanks[2].getFluidAmount()==68,"Joined diagonal transfers");
        NarrowRegistry.BLOCK.get().onWrenched(be.getBlockState(),ctx);
        NarrowFlow.pump(pump,64,8);
        h.assertTrue(be.tanks[2].getFluidAmount()==68,"Separate diagonals again");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void saveAndWrenchPickupPreserveOtherLanes(GameTestHelper h) {
        var be=pipe(h,2,2);
        be.install(1,1,NS,false);
        be.install(2,2,NS,false);
        be.cycleGroups();
        be.tanks[1].fill(new FluidStack(Fluids.LAVA,173),EXECUTE);
        var tag=be.saveWithoutMetadata(h.getLevel().registryAccess());
        be.removeLane(1);
        be.loadWithComponents(tag,h.getLevel().registryAccess());
        h.assertTrue(be.group(1)==be.group(2) && be.tanks[1].getFluidAmount()==173,"Save retains groups and liquid");
        var player=h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atLowerCornerOf(be.getBlockPos()).add(.75,.375,.25),Direction.UP,be.getBlockPos(),false);
        var ctx=new net.minecraft.world.item.context.UseOnContext(player,net.minecraft.world.InteractionHand.MAIN_HAND,hit);
        NarrowRegistry.BLOCK.get().onSneakWrenched(be.getBlockState(),ctx);
        h.assertTrue(!be.occupied(1) && be.occupied(2) && be.group(2)==2 && be.tanks[1].isEmpty(),"Only selected lane removed");
        var item=player.getInventory().getItem(0);
        h.assertTrue(item.is(NarrowRegistry.PIPE.get()) && item.getCount()==1,"Single recovered pipe");
        var pos=new BlockPos(4,2,1);
        h.setBlock(pos,net.minecraft.world.level.block.Blocks.STONE);
        var face=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atLowerCornerOf(h.absolutePos(pos)).add(.75,.25,1),Direction.SOUTH,h.absolutePos(pos),false);
        item.useOn(new net.minecraft.world.item.context.UseOnContext(player,net.minecraft.world.InteractionHand.MAIN_HAND,face));
        var placed=(NarrowBE)h.getBlockEntity(pos.south());
        h.assertTrue(placed!=null && placed.tanks[1].getFluid().is(Fluids.LAVA) && placed.tanks[1].getFluidAmount()==173 && item.isEmpty(),"Replaced pipe retains contents");
        h.succeed();
    }
}
