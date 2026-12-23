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

    private static void drive(NarrowBE be, int side, float rpm) {
        var direction = side == 0 ? Direction.WEST : Direction.EAST;
        var pos = be.getBlockPos().relative(direction);
        be.getLevel().setBlockAndUpdate(pos,com.simibubi.create.AllBlocks.SHAFT.getDefaultState()
            .setValue(NarrowBlock.AXIS,Direction.Axis.Z));
        ((com.simibubi.create.content.kinetics.base.KineticBlockEntity)be.getLevel().getBlockEntity(pos)).setSpeed(rpm);
    }

    @GameTest(template="test_fractionation")
    public static void driveMasksAndIsolation(GameTestHelper h) {
        for (var axis : Direction.Axis.values()) {
            for (int mask = 0; mask < 16; mask++) {
                var be = pipe(h,3,3);
                for (int i = 0; i < 4; i++) if (be.occupied(i)) be.removeLane(i);
                for (int i = 0; i < 4; i++) {
                    if ((mask & 1 << i) == 0) continue;
                    int corner = ((i & 1) == 0 ? 0 : NarrowBE.axisBit(NarrowDrive.column(axis)))
                        | ((i & 2) == 0 ? 0 : NarrowBE.axisBit(NarrowDrive.row(axis)));
                    h.assertTrue(be.install(i,corner,NarrowBE.straight(axis),true),"Install drive mask");
                }
                for (int shafts = 0; shafts < 4; shafts++) {
                    for (int side = 0; side < 2; side++) {
                        var dir = Direction.fromAxisAndDirection(NarrowDrive.column(axis),
                            side == 0 ? Direction.AxisDirection.NEGATIVE : Direction.AxisDirection.POSITIVE);
                        var pos = be.getBlockPos().relative(dir);
                        if ((shafts & 1 << side) == 0) be.getLevel().removeBlock(pos,false);
                        else {
                            be.getLevel().setBlockAndUpdate(pos,com.simibubi.create.AllBlocks.SHAFT.getDefaultState().setValue(NarrowBlock.AXIS,axis));
                            ((com.simibubi.create.content.kinetics.base.KineticBlockEntity)be.getLevel().getBlockEntity(pos)).setSpeed(side == 0 ? 32 : -64);
                        }
                    }
                    for (int i = 0; i < 4; i++) {
                        int side = i & 1;
                        if ((shafts & 1 << side) == 0 && (Integer.bitCount(mask)==1 || mask==6 || mask==9)) side ^= 1;
                        float expected = (mask & 1 << i) == 0 || (shafts & 1 << side) == 0 ? 0 : side == 0 ? 32 : -64;
                        h.assertTrue(NarrowDrive.speed(be,i)==expected,"Wrong drive for axis "+axis+" mask "+mask+" shafts "+shafts+" lane "+i);
                    }
                }
            }
        }
        h.succeed();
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
    public static void independentShaftsKeepFourLanesSeparate(GameTestHelper h) {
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
        drive(pump,0,64); drive(pump,1,64);
        drive(dest,0,64); drive(dest,1,64);
        NarrowFlow.pump(pump,0);
        for(int i=0;i<4;i++) {
            var out=dest.tanks[3-i].getFluid();
            h.assertTrue(out.is(fluids.get(i)) && out.getAmount()==32 && from.tanks[i].getFluidAmount()==68,"Wrong lane or amount "+i+" "+out);
        }
        pump.cycle(1);
        NarrowFlow.pump(pump,4);
        h.assertTrue(from.tanks[1].getFluidAmount()==68 && from.tanks[0].getFluidAmount()==36,"Individual pump reversal");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void oneShaftThenIndependentReversePumping(GameTestHelper h) {
        var north = pipe(h,3,2);
        var pump = pipe(h,3,3);
        var south = pipe(h,3,4);
        for (int i=0;i<4;i++) {
            north.install(i,i,NS,false);
            pump.install(i,i,NS,true);
            south.install(i,i,NS,false);
            north.tanks[i].fill(new FluidStack(Fluids.WATER,200),EXECUTE);
            south.tanks[i].fill(new FluidStack(Fluids.LAVA,200),EXECUTE);
        }
        var center = new BlockPos(3,2,3);
        var shaft = com.simibubi.create.AllBlocks.SHAFT.getDefaultState().setValue(NarrowBlock.AXIS,Direction.Axis.Z);
        var motor = com.simibubi.create.AllBlocks.CREATIVE_MOTOR.getDefaultState()
            .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING,Direction.SOUTH);
        h.setBlock(center.west(),shaft);
        h.setBlock(center.west().north(),motor);
        var left = (com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity)h.getBlockEntity(center.west().north());
        left.generatedSpeed.setValue(32);
        h.runAfterDelay(16,()->{
            h.assertTrue(NarrowDrive.speed(pump,0)==32 && NarrowDrive.speed(pump,1)==0,"Only left column powered");
            h.assertTrue(north.tanks[0].getFluidAmount()<200 && north.tanks[2].getFluidAmount()<200
                && north.tanks[1].getFluidAmount()==200 && north.tanks[3].getFluidAmount()==200,"Only left lanes draw");
            h.setBlock(center.east(),shaft);
            h.setBlock(center.east().north(),motor);
            var right = (com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity)h.getBlockEntity(center.east().north());
            right.generatedSpeed.setValue(-64);
            h.runAfterDelay(16,()->{
                h.assertTrue(NarrowDrive.speed(pump,0)==32 && NarrowDrive.speed(pump,1)==-64,"Independent signed speeds");
                for (int i=0;i<4;i++) {
                    var fluid = pump.tanks[i].getFluid();
                    var input = (i&1)==0 ? north.tanks[i] : south.tanks[i];
                    h.assertTrue(fluid.is((i&1)==0 ? Fluids.WATER : Fluids.LAVA)
                        && fluid.getAmount()+input.getFluidAmount()==200,"Independent actual intake and conservation "+i);
                }
                h.succeed();
            });
        });
    }

    @GameTest(template="test_fractionation")
    public static void motorThroughShaftPumpsBetweenCreateTanks(GameTestHelper h) {
        var pump=pipe(h,3,3);
        h.assertTrue(pump.install(0,0,NS,true),"Install pump perpendicular to shaft");
        var center=new BlockPos(3,2,3);
        var axis=net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS;
        var facing=net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;
        h.setBlock(center.west(),com.simibubi.create.AllBlocks.SHAFT.getDefaultState().setValue(axis,Direction.Axis.Z));
        h.setBlock(center.west().north(),com.simibubi.create.AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(facing,Direction.SOUTH));
        for(var pos:java.util.List.of(center.north(),center.south())) h.setBlock(pos,com.simibubi.create.AllBlocks.FLUID_TANK.get());
        h.runAfterDelay(12,()->{
            h.assertTrue(NarrowDrive.speed(pump,0)!=0,"Pump must take real kinetic speed");
            var source=NarrowDrive.speed(pump,0)>0?center.north():center.south();
            var sink=NarrowDrive.speed(pump,0)>0?center.south():center.north();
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
    public static void groundPlacementFollowsView(GameTestHelper h) {
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        player.setYRot(0);
        for (int n = 0; n < 2; n++) {
            player.setXRot(n == 0 ? 15 : 85);
            var at = h.absolutePos(new BlockPos(2 + n * 2, 2, 2));
            h.getLevel().setBlockAndUpdate(at, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            var stack = new net.minecraft.world.item.ItemStack(NarrowRegistry.PUMP.get(), 2);
            player.setItemInHand(hand, stack);
            var sounds = new java.util.concurrent.atomic.AtomicInteger();
            java.util.function.Consumer<net.neoforged.neoforge.event.PlayLevelSoundEvent.AtPosition> listener = event -> {
                if (event.getLevel() == h.getLevel() && BlockPos.containing(event.getPosition()).equals(at.above())
                        && event.getSound() != null && event.getSound().value().equals(net.minecraft.world.level.block.SoundType.COPPER.getPlaceSound()))
                    sounds.incrementAndGet();
            };
            var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
            bus.addListener(listener);
            try {
                for (double x : new double[]{.25, .75}) {
                    var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atLowerCornerOf(at).add(x, 1, .25), Direction.UP, at, false);
                    h.assertTrue(stack.useOn(new net.minecraft.world.item.context.UseOnContext(player, hand, hit)).consumesAction(), "Ground placement");
                }
                h.assertTrue(sounds.get() == 2, "One placement sound per lane, including the occupied block");
            } finally {
                bus.unregister(listener);
            }
            var be = (NarrowBE)h.getLevel().getBlockEntity(at.above());
            var axis = n == 0 ? Direction.Axis.Z : Direction.Axis.Y;
            h.assertTrue(be != null && stack.isEmpty(), "Both lanes placed");
            h.assertTrue(be.mask(0) == NarrowBE.straight(axis) && be.mask(1) == NarrowBE.straight(axis), "Look selects lane axis");
            h.assertTrue(be.corner(0) == 0 && be.corner(1) == 1, "Ground quadrant preserved");
        }
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void ordinaryBreakingTargetsOneLane(GameTestHelper h) {
        for (boolean creative : new boolean[]{false, true}) {
            var be = pipe(h, creative ? 4 : 2, 3);
            var pos = be.getBlockPos();
            be.install(0, 0, NS, false);
            be.install(1, 3, NS, true);
            be.tanks[0].fill(new FluidStack(Fluids.WATER, 77), EXECUTE);
            be.tanks[1].fill(new FluidStack(Fluids.LAVA, 123), EXECUTE);
            var player = h.makeMockPlayer(creative ? net.minecraft.world.level.GameType.CREATIVE : net.minecraft.world.level.GameType.SURVIVAL);
            var level = h.getLevel();
            level.setBlockAndUpdate(pos.north(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            var block = NarrowRegistry.BLOCK.get();
            var state = be.getBlockState();
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE));
            h.assertTrue(state.canHarvestBlock(level, pos, player), "Iron pickaxe harvests narrow pipes");
            player.setYRot(0);
            player.setXRot(0);
            player.setPos(pos.getX() + .5, pos.getY() + .5 - player.getEyeHeight(), pos.getZ() - .5);
            h.assertTrue(!block.onDestroyedByPlayer(state, level, pos, player, !creative, level.getFluidState(pos)), "Gap must miss both lanes");
            h.assertTrue(be.occupied(0) && be.occupied(1), "Miss preserves lanes");
            player.setPos(pos.getX() + .75, pos.getY() + .75 - player.getEyeHeight(), pos.getZ() - .5);
            h.assertTrue(!block.onDestroyedByPlayer(state, level, pos, player, !creative, level.getFluidState(pos)), "Partial break keeps block");
            h.assertTrue(be.occupied(0) && !be.occupied(1) && be.tanks[0].getFluidAmount() == 77 && be.tanks[1].isEmpty(), "Only targeted pump removed");
            var area = new net.minecraft.world.phys.AABB(pos).inflate(.5);
            var items = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, area);
            h.assertTrue(items.size() == (creative ? 0 : 1), "One survival drop, no creative drop");
            if (!creative) {
                var drop = items.getFirst().getItem();
                h.assertTrue(drop.is(NarrowRegistry.PUMP.get()) && drop.getCount() == 1, "Correct pump drop");
                var data = drop.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
                h.assertTrue(data != null && FluidStack.parseOptional(level.registryAccess(), data.copyTag().getCompound("NarrowFluid")).getAmount() == 123, "Drop preserves fluid");
            }
            player.setPos(pos.getX() + .25, pos.getY() + .25 - player.getEyeHeight(), pos.getZ() - .5);
            h.assertTrue(block.onDestroyedByPlayer(state, level, pos, player, !creative, level.getFluidState(pos)), "Last lane removes block");
            if (!creative) block.playerDestroy(level, player, pos, state, be, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE));
            h.assertTrue(level.getBlockState(pos).isAir() && level.getBlockEntity(pos) == null, "No leftover block entity");
            items = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, area);
            h.assertTrue(items.size() == (creative ? 0 : 2), "Final drop exactly once");
        }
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
        drive(pump,0,64);
        be.tanks[2].fill(new FluidStack(Fluids.WATER,100),EXECUTE);
        NarrowFlow.pump(pump,0);
        h.assertTrue(pump.tanks[0].isEmpty(),"Diagonals isolated by default");
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atLowerCornerOf(be.getBlockPos()).add(.75,.375,.5),Direction.UP,be.getBlockPos(),false);
        var ctx=new net.minecraft.world.item.context.UseOnContext(h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL),net.minecraft.world.InteractionHand.MAIN_HAND,hit);
        NarrowRegistry.BLOCK.get().onWrenched(be.getBlockState(),ctx);
        NarrowFlow.pump(pump,4);
        h.assertTrue(pump.tanks[0].getFluidAmount()==32 && be.tanks[2].getFluidAmount()==68,"Joined diagonal transfers");
        NarrowRegistry.BLOCK.get().onWrenched(be.getBlockState(),ctx);
        NarrowFlow.pump(pump,8);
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
