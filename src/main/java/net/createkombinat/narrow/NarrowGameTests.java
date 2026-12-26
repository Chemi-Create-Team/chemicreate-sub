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
    @GameTest(template="test_fractionation")
    public static void straightWindowIsLocalAndPersistent(GameTestHelper h) {
        var be = pipe(h,3,3);
        be.install(0,0,NS,false);
        be.install(1,1,NS,false);
        var pos = be.getBlockPos();
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atLowerCornerOf(pos).add(.25,.4375,.25),Direction.UP,pos,false);
        var ctx = new net.minecraft.world.item.context.UseOnContext(h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL),net.minecraft.world.InteractionHand.MAIN_HAND,hit);
        NarrowRegistry.BLOCK.get().onWrenched(be.getBlockState(),ctx);
        var lookup = h.getLevel().registryAccess();
        be.loadWithComponents(be.saveWithoutMetadata(lookup),lookup);
        h.assertTrue(be.window(0) && !be.window(1) && be.mask(0)==NS && be.group(1)==1,"Only selected straight lane changes");
        NarrowRegistry.BLOCK.get().onWrenched(be.getBlockState(),ctx);
        h.assertFalse(be.window(0),"Second click removes window");
        be.toggleWindow(0);
        be.removeLane(0);
        h.assertTrue(be.install(0,0,NS,true) && !be.window(0) && !be.toggleWindow(0),"Pump cannot inherit or fit a window");
        be.removeLane(0);
        h.assertTrue(be.install(0,0,NS | (1 << Direction.WEST.ordinal()),false) && !be.toggleWindow(0),"No window on a tee");
        h.succeed();
    }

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
    public static void pumpWrenchReversesOutlet(GameTestHelper h) {
        var be = pipe(h,3,3);
        be.install(0,0,NS,true);
        drive(be,0,64);
        var pos = be.getBlockPos();
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atLowerCornerOf(pos).add(.25,.46875,.5),Direction.UP,pos,false);
        var ctx = new net.minecraft.world.item.context.UseOnContext(h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL),net.minecraft.world.InteractionHand.MAIN_HAND,hit);
        h.assertTrue(NarrowFlow.output(be,0)==Direction.SOUTH,"Positive RPM outlet");
        NarrowRegistry.BLOCK.get().onWrenched(be.getBlockState(),ctx);
        h.assertTrue(NarrowFlow.output(be,0)==Direction.NORTH,"Wrench flips the outlet");
        drive(be,0,-64);
        h.assertTrue(NarrowFlow.output(be,0)==Direction.SOUTH,"Negative RPM flips the outlet again");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void burstOnlyIncompatibleLanes(GameTestHelper h) {
        var be = pipe(h,3,3);
        var chlorine = new FluidStack(net.createkombinat.registry.CEChlorAlkali.CHLORINE.get(),32);
        for (int i=0; i<4; i++) {
            var material = NarrowMaterial.STEEL;
            be.install(i,i,NS,false,material,null);
            var sample = i == 3 ? new FluidStack(net.createkombinat.registry.CEChlorAlkali.CAUSTIC_SODA.get(),32) : chlorine;
            h.assertTrue(be.tanks[i].fill(sample,EXECUTE)==32, "Every lane accepts the actual feed");
        }
        for (int n=0;n<120;n++) be.checkWear();
        var lookup = h.getLevel().registryAccess();
        be.loadWithComponents(be.saveWithoutMetadata(lookup),lookup);
        for (int n=0;n<119;n++) be.checkWear();
        h.assertTrue(be.occupied(0) && be.occupied(3), "No premature failure");
        be.checkWear();
        h.assertTrue(be.occupied(0) && be.occupied(3) && be.occupied(1) && be.occupied(2)
            && be.tanks[1].getFluidAmount()==32 && be.tanks[2].getFluidAmount()==32, "Chlorine and caustic lanes survive");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void mixedMetalCells(GameTestHelper h) {
        verifyMixedCells(pipe(h,3,3));
        h.succeed();
    }

    public static void verifyMixedCells(NarrowBE be) {
        var lookup = be.getLevel().registryAccess();
        var metals = NarrowMaterial.values();
        for (int i=0;i<8;i++)
            if (!be.install(i,i,NS,false,metals[i%metals.length],null)) throw new IllegalStateException("Cannot fill cell "+i);
        var chlorine = new FluidStack(net.createkombinat.registry.CEChlorAlkali.CHLORINE.get(),32);
        var caustic = new FluidStack(net.createkombinat.registry.CEChlorAlkali.CAUSTIC_SODA.get(),32);
        if (be.tanks[0].fill(chlorine,EXECUTE)!=32 || !NarrowMaterial.STEEL.pipe.carries(caustic)) throw new IllegalStateException("Pipe compatibility");
        var saved = be.saveWithoutMetadata(lookup);
        var copy = new NarrowBE(be.getBlockPos(),be.getBlockState());
        copy.loadWithComponents(saved,lookup);
        for (int i=0;i<8;i++) {
            var expected = metals[i%metals.length].item.get();
            if (!copy.laneItem(i,false).is(expected) || !be.removeLane(i).is(expected))
                throw new IllegalStateException("Wrong material at cell "+i);
        }
        if (!be.install(1,1,NS,false) || !be.laneItem(1,false).is(NarrowRegistry.PIPE.get()))
            throw new IllegalStateException("Material persisted in vacant cell");
    }

    @GameTest(template="test_fractionation")
    public static void steelPumpPreservesMaterial(GameTestHelper h) {
        var pump = pipe(h,3,3);
        h.assertTrue(pump.install(0,0,NS,true,NarrowMaterial.STEEL,null), "Steel pump fits");
        h.assertTrue(pump.material(0)==NarrowMaterial.STEEL && pump.laneItem(0,false).is(NarrowRegistry.PUMP.get()), "Steel pump returns its own item");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void narrowOpenGasOutlet(GameTestHelper h) {
        var pump = pipe(h,3,3);
        var line = pipe(h,3,4);
        pump.install(0,0,NS,true);
        line.install(0,0,NS,false);
        line.install(1,4,NS,false);
        drive(pump,0,64);
        var gas = net.createkombinat.registry.CEChlorAlkali.CHLORINE.get();
        var exit = line.getBlockPos().south();
        var level = h.getLevel();
        level.setBlockAndUpdate(exit,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        pump.tanks[0].fill(new FluidStack(gas,32),EXECUTE);
        for (int t=0;t<=8;t+=4) NarrowFlow.pump(pump,t);
        h.assertTrue(line.tanks[1].getFluidAmount()==32,"Connected cells and blocked exit retain gas");
        level.removeBlock(exit,false);
        NarrowFlow.pump(pump,12);
        h.assertTrue(line.tanks[1].isEmpty(),"Gas leaves the terminal cell");
        h.assertTrue(net.createkombinat.cloud.GasClouds.in(level,
            new net.minecraft.world.phys.AABB(exit).inflate(1)).stream().anyMatch(c -> c.content().is(gas)
                && c.content().getAmount()==32),"Open discharge releases the transferred gas");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void narrowFlowFeedback(GameTestHelper h) {
        var be = pipe(h,3,3);
        be.install(0,1,NS,true);
        drive(be,0,64);
        var lookup = h.getLevel().registryAccess();
        var water = new FluidStack(Fluids.WATER,32);
        be.tanks[0].fill(water,net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE);
        h.assertTrue(be.flowing(0).isEmpty(),"No flow for simulation");
        be.tanks[0].fill(water,EXECUTE);
        NarrowFlow.pump(be,h.getLevel().getGameTime());
        h.assertTrue(be.outlets(0)==NarrowBE.bit(Direction.SOUTH),"Only open discharge drips");
        h.assertTrue(be.tanks[0].getFluidAmount()==32,"Open outlet retains liquid");
        be.tanks[0].drain(32,EXECUTE);
        var tag = new net.minecraft.nbt.CompoundTag();
        be.write(tag,lookup,true);
        var copy = pipe(h,5,3);
        copy.read(tag,lookup,true);
        h.assertTrue(copy.tanks[0].isEmpty() && copy.flowing(0).is(Fluids.WATER),"Transit survives packet without creating fluid");
        var lines = new java.util.ArrayList<net.minecraft.network.chat.Component>();
        var expected = new java.util.ArrayList<net.minecraft.network.chat.Component>();
        net.createkombinat.transport.PipeMaterial.STAINLESS.describe(expected,water,true);
        h.assertTrue(copy.describeLane(0,lines,true) && lines.equals(expected),"Same goggles as stainless pipe");
        h.assertTrue(!copy.describeLane(1,lines,false),"No readout for other slot");
        var saved = be.saveWithoutMetadata(lookup).getCompound("Lane0");
        h.assertTrue(!saved.contains("Flow") && !saved.contains("Transit") && !saved.contains("Outlets"),"No saved effects");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void pressurisedCellsAndShaftStress(GameTestHelper h) {
        var pump = pipe(h,3,3);
        var line = pipe(h,3,4);
        pump.install(0,0,NS,true);
        line.install(0,0,NS,false);
        line.install(1,4,NS,false);
        drive(pump,0,256);
        var shaft = NarrowDrive.shaft(pump,Direction.Axis.Z,0);
        h.assertTrue(shaft.calculateStressApplied()*256==1024,"Single pump load");
        pump.tanks[0].fill(new FluidStack(Fluids.WATER,128),EXECUTE);
        NarrowFlow.pump(pump,0);
        h.assertTrue(line.tanks[0].getFluidAmount()==128 && line.tanks[1].isEmpty(),"First half fills");
        NarrowFlow.pump(pump,4);
        h.assertTrue(line.tanks[0].isEmpty() && line.tanks[1].getFluidAmount()==128,"Second half fills");
        var bounds = NarrowBlock.laneShape(line,0).bounds();
        h.assertTrue(bounds.getXsize()*16==6 && bounds.getYsize()*16==6,"Six pixel diameter");
        var sink = new BlockPos(3,2,5);
        h.setBlock(sink,com.simibubi.create.AllBlocks.FLUID_TANK.get());
        NarrowFlow.pump(pump,8);
        var handler = h.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,
            h.absolutePos(sink),Direction.NORTH);
        h.assertTrue(handler != null && handler.getFluidInTank(0).getAmount()==128 && line.tanks[1].isEmpty(),
            "Stored liquid reaches newly connected tank");
        pump.install(1,2,NS,true);
        h.assertTrue(shaft.calculateStressApplied()==8,"Two pump load");
        pump.removeLane(1);
        h.assertTrue(shaft.calculateStressApplied()==4,"Removed load");
        h.succeed();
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
            from.install(i,i+4,NS,false);
            mid.install(3-i,i+4,NS,false);
            mid.install(4+i,i,NS,false);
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
            north.install(i,i+4,NS,false);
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
        var motor = (com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity)h.getBlockEntity(center.west().north());
        motor.generatedSpeed.setValue(256);
        h.runAfterDelay(12,()->{
            var shaft = NarrowDrive.shaft(pump,Direction.Axis.Z,0);
            h.assertTrue(NarrowDrive.speed(pump,0)==256 && shaft.hasNetwork(),"Real drive at 256 RPM");
            var network = shaft.getOrCreateNetwork();
            h.assertTrue(network.getActualStressOf(shaft)==1024,"Real network consumes 1024 SU");
            pump.install(1,2,NS,true);
            h.assertTrue(network.getActualStressOf(shaft)==2048,"Shared shaft carries both pumps");
            pump.removeLane(1);
            h.assertTrue(network.getActualStressOf(shaft)==1024,"Single lane removal releases only its load");
            var source=NarrowDrive.speed(pump,0)>0?center.north():center.south();
            var sink=NarrowDrive.speed(pump,0)>0?center.south():center.north();
            var cap=net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK;
            var a=h.getLevel().getCapability(cap,h.absolutePos(source),Direction.DOWN);
            var b=h.getLevel().getCapability(cap,h.absolutePos(sink),Direction.DOWN);
            h.assertTrue(a!=null && b!=null && a.fill(new FluidStack(Fluids.WATER,1000),EXECUTE)==1000,"Fill finite tank");
            h.runAfterDelay(20,()->{
                int sent=b.getFluidInTank(0).getAmount();
                h.assertTrue(sent>0 && sent+a.getFluidInTank(0).getAmount()+pump.tanks[0].getFluidAmount()==1000,"Actual pump transfer conserves water");
                h.setBlock(center,net.minecraft.world.level.block.Blocks.AIR);
                h.assertTrue(network.getActualStressOf(shaft)==0,"Removing pump releases network load");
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
                        && event.getSound() != null && event.getSound().value().equals(com.simibubi.create.AllBlocks.FLUID_PIPE.getDefaultState().getSoundType().getPlaceSound()))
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
        for(int i=0;i<4;i++) be.install(i,i+4,NS,false);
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
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atLowerCornerOf(be.getBlockPos()).add(.75,.375,.75),Direction.UP,be.getBlockPos(),false);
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

    @GameTest(template="test_fractionation")
    public static void eightPhysicalCellsAndExtension(GameTestHelper h) {
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        var stack = new net.minecraft.world.item.ItemStack(NarrowRegistry.PIPE.get(),9);
        player.setItemInHand(hand,stack);
        var pos = h.absolutePos(new BlockPos(3,2,3));
        var level = h.getLevel();
        level.setBlockAndUpdate(pos.north(),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        for (int c=0;c<4;c++) {
            double x=(c&1)==0?.25:.75, y=(c&2)==0?.25:.75;
            var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atLowerCornerOf(pos).add(x,y,0),Direction.SOUTH,pos.north(),false);
            h.assertTrue(stack.useOn(new net.minecraft.world.item.context.UseOnContext(player,hand,hit)).consumesAction(),"Place front cell "+c);
            hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atLowerCornerOf(pos).add(x,y,.5),Direction.SOUTH,pos,false);
            h.assertTrue(stack.useOn(new net.minecraft.world.item.context.UseOnContext(player,hand,hit)).consumesAction(),"Extend into back cell "+c);
        }
        var be = (NarrowBE)level.getBlockEntity(pos);
        int cells = 0;
        for (int i=0;i<8;i++) {
            h.assertTrue(be.occupied(i) && Integer.bitCount(be.cells(i))==1 && (cells & be.cells(i))==0,"One physical cell per item");
            cells |= be.cells(i);
            h.assertTrue(Math.abs(NarrowBlock.laneShape(be,i).bounds().getZsize()-.5)<.001,"Half length");
        }
        h.assertTrue(cells==255 && stack.getCount()==1,"Eight items in eight cells");
        var end = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atLowerCornerOf(pos).add(.75,.75,1),Direction.SOUTH,pos,false);
        h.assertTrue(stack.useOn(new net.minecraft.world.item.context.UseOnContext(player,hand,end)).consumesAction(),"Extend across block");
        h.assertTrue(NarrowFlow.peer((NarrowBE)level.getBlockEntity(pos.south()),3,Direction.SOUTH)>=0,"Upper back lane alignment");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void localBendRoundTrip(GameTestHelper h) {
        var be = pipe(h,3,3);
        var lookup = h.getLevel().registryAccess();
        int bend = NarrowBE.bit(Direction.NORTH) | NarrowBE.bit(Direction.EAST);
        h.assertTrue(be.install(0,0,bend,false) && be.install(1,1,NarrowBE.straight(Direction.Axis.X),false),"Install bend and peer");
        be.tanks[0].fill(new FluidStack(Fluids.WATER,249),EXECUTE);
        int peer = NarrowFlow.internalPeer(be,0,Direction.EAST);
        h.assertTrue(peer==1 && be.boundary(peer,Direction.EAST),"Bend joins its neighbour");
        int unrelated = 7;
        h.assertTrue(be.install(unrelated,4,NS,false),"Independent neighboring cell");
        h.assertTrue(NarrowFlow.internalPeer(be,0,Direction.SOUTH)<0 && be.group(0)!=be.group(unrelated),"No implicit mixing");
        var saved = be.saveWithoutMetadata(lookup);
        be.removeLane(peer);
        be.loadWithComponents(saved,lookup);
        h.assertTrue(NarrowFlow.internalPeer(be,0,Direction.EAST)==peer && be.tanks[0].getFluidAmount()==249,"New save retains local bend");
        be.removeLane(peer);
        h.assertTrue(NarrowFlow.internalPeer(be,0,Direction.EAST)<0 && be.occupied(0) && be.occupied(unrelated),"Break only local segment");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void pumpThroughLocalBendWithoutMixing(GameTestHelper h) {
        var be = pipe(h,3,2);
        var pump = pipe(h,3,3);
        int bend = NarrowBE.bit(Direction.SOUTH)|NarrowBE.bit(Direction.WEST);
        h.assertTrue(be.install(0,5,bend,false) && be.install(1,4,NarrowBE.straight(Direction.Axis.X),false),"Install local bend and reciprocal peer");
        h.assertTrue(be.install(2,7,NS,false),"Install independent upper cell");
        h.assertTrue(pump.install(0,1,NS,true),"Full pump at corresponding port");
        h.assertTrue(!pump.install(1,5,NS,false),"Pump reserves its far cell");
        be.tanks[1].fill(new FluidStack(Fluids.WATER,100),EXECUTE);
        be.tanks[2].fill(new FluidStack(Fluids.LAVA,100),EXECUTE);
        drive(pump,0,64);
        NarrowFlow.pump(pump,0);
        h.assertTrue(pump.tanks[0].getFluid().is(Fluids.WATER) && pump.tanks[0].getFluidAmount()==32
            && be.tanks[1].getFluidAmount()==68 && be.tanks[2].getFluidAmount()==100,"Local turn routes only reciprocal peer");
        be.removeLane(0);
        NarrowFlow.pump(pump,4);
        h.assertTrue(be.tanks[1].getFluidAmount()==68,"Removing bend cuts route");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void automaticElbowsBothOrdersInsideBlock(GameTestHelper h) {
        for (boolean reverse : new boolean[]{false,true}) {
            var be = pipe(h,reverse ? 4 : 2,3);
            int ew = NarrowBE.straight(Direction.Axis.X);
            int bend = NarrowBE.bit(Direction.NORTH)|NarrowBE.bit(Direction.EAST);
            be.install(2,4,NS,false);
            if (reverse) be.install(1,1,ew,false);
            be.install(0,0,NS,false);
            if (!reverse) be.install(1,1,ew,false);
            h.assertTrue(be.mask(0)==(NarrowBE.bit(Direction.SOUTH)|NarrowBE.bit(Direction.EAST)), "Preserve connected south leg");
            h.assertTrue(NarrowFlow.internalPeer(be,0,Direction.EAST)==1 && NarrowFlow.internalPeer(be,0,Direction.SOUTH)==2,"Both elbow legs route");
            h.assertTrue(be.mask(1)==ew && be.mask(2)==NS,"Other lanes stay straight");
            be.install(3,2,NarrowBE.straight(Direction.Axis.Y),false);
            h.assertTrue(be.mask(0)==(NarrowBE.bit(Direction.SOUTH)|NarrowBE.bit(Direction.EAST)|NarrowBE.bit(Direction.UP)),"Additional side contact forms tee");
            be.removeLane(3);
            var saved = be.saveWithoutMetadata(h.getLevel().registryAccess());
            be.loadWithComponents(saved,h.getLevel().registryAccess());
            be.removeLane(1);
            h.assertTrue(be.mask(0)==NS,"Removal after save restores straight");
            be.removeLane(2);
            be.install(1,1,ew,false);
            h.assertTrue(be.mask(0)==bend,"Unconnected elbow retains outward leg");
            be.cycle(0);
            int manual = be.mask(0);
            var manualSave = be.saveWithoutMetadata(h.getLevel().registryAccess());
            be.loadWithComponents(manualSave,h.getLevel().registryAccess());
            be.removeLane(1);
            be.install(1,1,ew,false);
            h.assertTrue(be.mask(0)==manual,"Manual mask is preserved");
        }
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void automaticElbowsAcrossBlocksAndTee(GameTestHelper h) {
        for (boolean reverse : new boolean[]{false,true}) {
            int z = reverse ? 4 : 2;
            var be = pipe(h,3,z);
            var side = pipe(h,4,z);
            var leg = pipe(h,3,z-1);
            int ew = NarrowBE.straight(Direction.Axis.X);
            leg.install(0,5,NS,false);
            if (reverse) side.install(0,0,ew,false);
            be.install(0,1,NS,false);
            if (!reverse) side.install(0,0,ew,false);
            h.assertTrue(be.mask(0)==(NarrowBE.bit(Direction.NORTH)|NarrowBE.bit(Direction.EAST)),"Across-block elbow");
            h.assertTrue(NarrowFlow.peer(side,1,Direction.EAST)==0 && NarrowFlow.peer(leg,1,Direction.NORTH)==0,"Across-block peers");
            h.getLevel().removeBlock(side.getBlockPos(),false);
            h.assertTrue(be.mask(0)==NS,"Whole-block removal restores");
            be.install(1,5,NS,false);
            side = pipe(h,4,z);
            side.install(0,0,ew,false);
            h.assertTrue(be.mask(0)==(NS|NarrowBE.bit(Direction.EAST)) && be.mask(1)==NS,"Connected straight run forms tee");
        }
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void sidewaysClickAcrossEmptyBlockAndParallelPlacement(GameTestHelper h) {
        var be = pipe(h,3,3);
        be.install(0,1,NS,false);
        be.install(1,3,NS,false);
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        var stack = new net.minecraft.world.item.ItemStack(NarrowRegistry.PIPE.get(),2);
        player.setItemInHand(hand,stack);
        var pos = be.getBlockPos();
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atLowerCornerOf(pos).add(.875,.25,.25),Direction.EAST,pos,false);
        h.assertTrue(stack.useOn(new net.minecraft.world.item.context.UseOnContext(player,hand,hit)).consumesAction(),"Place side into empty block");
        var side = (NarrowBE)h.getLevel().getBlockEntity(pos.east());
        h.assertTrue(side!=null && NarrowFlow.peer(side,1,Direction.EAST)>=0
            && be.mask(0)==(NarrowBE.bit(Direction.NORTH)|NarrowBE.bit(Direction.EAST)),"Across empty block placement bends");
        player.setShiftKeyDown(true);
        hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atLowerCornerOf(pos).add(.875,.75,.25),Direction.EAST,pos,false);
        h.assertTrue(stack.useOn(new net.minecraft.world.item.context.UseOnContext(player,hand,hit)).consumesAction(),"Sneak-side places parallel");
        h.assertTrue(be.mask(1)==NS && NarrowFlow.peer(side,3,Direction.EAST)<0 && stack.isEmpty(),"Parallel paths isolated");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void sidewaysClickAndAutomaticFlow(GameTestHelper h) {
        var be = pipe(h,3,2);
        var pump = pipe(h,3,3);
        be.install(0,5,NS,false);
        pump.install(0,1,NS,true);
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        var stack = new net.minecraft.world.item.ItemStack(NarrowRegistry.PIPE.get(),1);
        player.setItemInHand(hand,stack);
        var pos = be.getBlockPos();
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atLowerCornerOf(pos).add(.625,.25,.75),Direction.WEST,pos,false);
        h.assertTrue(stack.useOn(new net.minecraft.world.item.context.UseOnContext(player,hand,hit)).consumesAction(),"Side click places perpendicular pipe");
        int peer = NarrowFlow.internalPeer(be,0,Direction.WEST);
        h.assertTrue(peer>=0 && be.mask(0)==(NarrowBE.bit(Direction.SOUTH)|NarrowBE.bit(Direction.WEST)),"Automatic side-click elbow retains pump leg");
        be.install(7,7,NS,false);
        be.tanks[peer].fill(new FluidStack(Fluids.WATER,100),EXECUTE);
        be.tanks[7].fill(new FluidStack(Fluids.LAVA,100),EXECUTE);
        drive(pump,0,64);
        NarrowFlow.pump(pump,0);
        h.assertTrue(pump.mask(0)==NS && pump.tanks[0].getFluid().is(Fluids.WATER)
            && pump.tanks[0].getFluidAmount()==32 && be.tanks[peer].getFluidAmount()==68
            && be.tanks[7].getFluidAmount()==100,"Powered flow follows elbow and isolates parallel cell");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void automaticElbowPumpsBetweenCreateTanks(GameTestHelper h) {
        var pipe = pipe(h,3,2);
        var pump = pipe(h,3,3);
        pipe.install(0,5,NS,false);
        pipe.install(1,4,NarrowBE.straight(Direction.Axis.X),false);
        pump.install(0,1,NS,true);
        var center = new BlockPos(3,2,3);
        var shaft = com.simibubi.create.AllBlocks.SHAFT.getDefaultState().setValue(NarrowBlock.AXIS,Direction.Axis.Z);
        var motor = com.simibubi.create.AllBlocks.CREATIVE_MOTOR.getDefaultState()
            .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING,Direction.SOUTH);
        h.setBlock(center.east(),shaft);
        h.setBlock(center.east().north(),motor);
        var source = center.north().west();
        var sink = center.south();
        h.setBlock(source,com.simibubi.create.AllBlocks.FLUID_TANK.get());
        h.setBlock(sink,com.simibubi.create.AllBlocks.FLUID_TANK.get());
        h.runAfterDelay(12,()->{
            float speed = NarrowDrive.speed(pump,0);
            h.assertTrue(speed!=0 && pipe.mask(0)==(NarrowBE.bit(Direction.SOUTH)|NarrowBE.bit(Direction.WEST)),"Real motor and elbow");
            if (speed<0) pump.cycle(0);
            var cap = net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK;
            var from = h.getLevel().getCapability(cap,h.absolutePos(source),Direction.EAST);
            var to = h.getLevel().getCapability(cap,h.absolutePos(sink),Direction.NORTH);
            h.assertTrue(from!=null && to!=null && from.fill(new FluidStack(Fluids.WATER,1000),EXECUTE)==1000,"Fill source");
            h.runAfterDelay(20,()->{
                int sent = to.getFluidInTank(0).getAmount();
                h.assertTrue(sent>0 && sent+from.getFluidInTank(0).getAmount()+pump.tanks[0].getFluidAmount()==1000,"Tick-driven transfer through automatic elbow conserves fluid");
                h.succeed();
            });
        });
    }

    @GameTest(template="test_fractionation")
    public static void eastUpperRightTurnsSouthUpperLeft(GameTestHelper h) {
        var be = pipe(h,3,3);
        var pos = be.getBlockPos();
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.setYRot(0);
        player.setXRot(0);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        var stack = new net.minecraft.world.item.ItemStack(NarrowRegistry.PIPE.get(),2);
        player.setItemInHand(hand,stack);
        var start = net.minecraft.world.phys.Vec3.atLowerCornerOf(pos);
        h.getLevel().setBlockAndUpdate(pos.east(),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var hit = new net.minecraft.world.phys.BlockHitResult(start.add(1,.75,.25),Direction.WEST,pos.east(),false);
        h.assertTrue(stack.useOn(new net.minecraft.world.item.context.UseOnContext(player,hand,hit)).consumesAction(),"Upper east half");
        hit = new net.minecraft.world.phys.BlockHitResult(start.add(.5,.75,.25),Direction.WEST,pos,false);
        h.assertTrue(stack.useOn(new net.minecraft.world.item.context.UseOnContext(player,hand,hit)).consumesAction(),"Place upper west half facing south");
        int east = NarrowBlock.targeted(be,start.add(.75,.75,.25));
        int west = NarrowFlow.internalPeer(be,east,Direction.WEST);
        h.assertTrue(west>=0 && be.corner(west)==2 && be.mask(west)==(NarrowBE.bit(Direction.EAST)|NarrowBE.bit(Direction.SOUTH)) && stack.isEmpty(),"South elbow connected to east pipe");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void sixWayJunctionAndShapeReuse(GameTestHelper h) {
        var be = pipe(h,3,3);
        var pos = be.getBlockPos();
        be.install(0,0,NS,false);
        int expected = 0;
        for (Direction d : Direction.values()) {
            int c = NarrowBE.axisBit(d.getAxis());
            if (NarrowBE.outer(0,d)) {
                var neighbor = pos.relative(d);
                h.getLevel().setBlockAndUpdate(neighbor,be.getBlockState());
                ((NarrowBE)h.getLevel().getBlockEntity(neighbor)).install(0,c,NarrowBE.straight(d.getAxis()),false);
            } else be.install(c,c,NarrowBE.straight(d.getAxis()),false);
            expected |= NarrowBE.bit(d);
            h.assertTrue((be.mask(0)&expected)==expected,"Missing branch "+d);
        }
        var state = be.getBlockState();
        var shape = state.getShape(h.getLevel(),pos);
        for (int i=0;i<100;i++)
            h.assertTrue(state.getShape(h.getLevel(),pos)==shape,"Reuse unchanged shape");
        be.removeLane(1);
        h.assertTrue(be.mask(0)==(63^NarrowBE.bit(Direction.EAST)) && state.getShape(h.getLevel(),pos)!=shape,"Remove branch and invalidate shape");
        h.succeed();
    }
}
