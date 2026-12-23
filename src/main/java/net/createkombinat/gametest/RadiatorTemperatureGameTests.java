package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.CoolerRadiatorBlock;
import net.createkombinat.block.CoolingFanShroudBlock;
import net.createkombinat.block.entity.*;
import net.createkombinat.registry.*;
import net.createkombinat.thermal.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class RadiatorTemperatureGameTests {
    public static RadiatorBlockEntity cell(GameTestHelper h,BlockPos fan){
        return cell(h,fan,CEProcessBlocks.COOLER_RADIATOR.get());
    }
    private static RadiatorBlockEntity cell(GameTestHelper h,BlockPos fan,Block body) {
        for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) for(int y=0;y<4;y++)
            h.setBlock(fan.offset(x,y-3,z),y<3 ? body.defaultBlockState().setValue(CoolerRadiatorBlock.FACING,Direction.NORTH)
                : x==0 && z==0 ? CEProcessBlocks.COOLING_FAN.get().defaultBlockState() : CEProcessBlocks.COOLING_FAN_SHROUD.get().defaultBlockState());
        var centre=(RadiatorBlockEntity)h.getBlockEntity(fan.below(3));
        centre.lazyTick();
        return centre.owner();
    }
    static IFluidHandler makeup(GameTestHelper h,BlockPos fan) {
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,h.absolutePos(fan.below(3).north()),Direction.NORTH);
    }
    /** Cooling-water feed a wet tower accepts: liquid at 50 C (limit is RadiatorBlockEntity.WET_INLET_MAX_KELVIN). */
    public static FluidStack warm(int amount){return FluidState.with(FluidForm.WARM_WATER.stack(amount),323.15,FluidState.ATMOSPHERIC_PA);}
    private static final BlockPos BANK=new BlockPos(3,2,3);
    /** A three-block forced draft cooler bank (one fan, 64 RPM), inlet at the north end and outlet at the south end. */
    public static ForcedDraftCoolerBlockEntity bank(GameTestHelper h,BlockPos base,int rpm){return bank(h,base,rpm,3);}
    public static ForcedDraftCoolerBlockEntity bank(GameTestHelper h,BlockPos base,int rpm,int length){
        for(int i=0;i<length;i++){
            var ctx=new net.minecraft.world.item.context.DirectionalPlaceContext(h.getLevel(),h.absolutePos(base.south(i)),Direction.SOUTH,new net.minecraft.world.item.ItemStack(CEForcedDraftCooler.COOLER.get()),Direction.UP);
            h.assertTrue(((net.minecraft.world.item.BlockItem)ctx.getItemInHand().getItem()).place(ctx).consumesAction(),"Cooler slice placement");
        }
        var head=(ForcedDraftCoolerBlockEntity)h.getBlockEntity(base);
        head.refresh();
        for(int i=1;i<length;i+=3)((ForcedDraftCoolerBlockEntity)h.getBlockEntity(base.south(i))).setSpeed(rpm);
        return head;
    }
    public static IFluidHandler header(GameTestHelper h,BlockPos pos,Direction side){
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,h.absolutePos(pos.above(2)),side);
    }
    private static void run(RadiatorBlockEntity be){for(int i=0;i<5;i++)be.tick();}
    @GameTest(template="test_fractionation")
    public static void openAndClosedCellsNeedTheirOwnCompleteBody(GameTestHelper h) {
        var fan=new BlockPos(5,6,5);
        var closed=cell(h,fan);
        var next=fan.east(3);
        var open=cell(h,next,CEProcessBlocks.OPEN_COOLING_RADIATOR.get());
        h.assertTrue(open!=null && closed!=open && closed.fanCount()==1 && open.fanCount()==1,
            "Touching open and closed towers form two independent cells");
        var mixed=next.below(2).west();
        h.setBlock(mixed,CEProcessBlocks.COOLER_RADIATOR.get());
        open.lazyTick();
        h.assertTrue(open.owner()==null && closed.owner()==closed,"A mixed shell cannot form or disable its neighbour");
        h.setBlock(mixed,CEProcessBlocks.OPEN_COOLING_RADIATOR.get());
        open.lazyTick();
        h.assertTrue(open.owner()==open && makeup(h,next)==null && closed.sprayWaterAmount()==0,
            "A repaired open cell forms again and has no make-up connection");
        h.succeed();
    }
    @GameTest(template="test_fractionation")
    public static void openShowerFollowsActualThroughput(GameTestHelper h) {
        var fan = new BlockPos(5,6,5);
        for (var body : new Block[]{CEProcessBlocks.OPEN_COOLING_RADIATOR.get(), CEProcessBlocks.COOLER_RADIATOR.get()}) {
            var root = cell(h,fan,body);
            var part = (RadiatorBlockEntity) h.getBlockEntity(fan.below().north());
            var inlet = part.port(Direction.NORTH);
            var drive = (CoolingFanBlockEntity) h.getBlockEntity(fan);
            drive.setSpeed(64);
            boolean open = body == CEProcessBlocks.OPEN_COOLING_RADIATOR.get();
            if (!open) makeup(h,fan).fill(new FluidStack(Fluids.WATER,4000),EXECUTE);
            for (int feed : new int[]{1,25,100,0}) {
                if (feed > 0) inlet.fill(warm(feed),EXECUTE);
                run(root);
                // The open tower also loses its own evaporation from the feed, so a little less than the feed passes.
                int flow = root.actualFlow();
                h.assertTrue((open ? flow <= feed && (feed < 25 || flow > 0) : flow == feed) && root.openSprayFlowMbPerTick() == (open ? flow / 5f : 0),
                    "Shower flow follows processed mB/t even at unchanged RPM, including starvation");
                h.assertTrue(part.openSprayFlowMbPerTick() == 0,"Only the open cell controller emits rain");
            }
            inlet.fill(warm(50),EXECUTE);
            drive.setSpeed(0);
            run(root);
            h.assertTrue(root.openSprayFlowMbPerTick() == 0,"Feed in a stopped tower does not produce a shower");
            fan = fan.east(3);
        }
        h.succeed();
    }
    @GameTest(template="test_fractionation")
    public static void overlappingHubsNeverShareBodyBlocksAcrossReloadOrRepair(GameTestHelper h) {
        var fan=new BlockPos(6,6,6);
        var first=cell(h,fan);
        var secondFan=fan.east(2);
        // Build only in free space. The second candidate would need to borrow the first cell's east wall.
        for (int x=0;x<=1;x++) for (int z=-1;z<=1;z++) for (int y=0;y<=3;y++)
            h.setBlock(secondFan.offset(x,y-3,z),y<3 ? CEProcessBlocks.COOLER_RADIATOR.get()
                : x==0 && z==0 ? CEProcessBlocks.COOLING_FAN.get() : CEProcessBlocks.COOLING_FAN_SHROUD.get());
        var second=(RadiatorBlockEntity)h.getBlockEntity(secondFan.below(3));
        second.lazyTick();
        h.assertTrue(first.owner()==first && second.owner()==null,"A second candidate cannot take an occupied footprint");
        var lookup=h.getLevel().registryAccess();
        first.loadWithComponents(first.saveWithoutMetadata(lookup),lookup);
        second.lazyTick();
        first.lazyTick();
        h.assertTrue(first.owner()==first && second.owner()==null,"Reloading in reverse order honours the previous cell's claim");
        h.setBlock(fan,Blocks.AIR);
        second.lazyTick();
        h.assertTrue(first.owner()==null && second.owner()==second,"The surviving unit can claim the released wall");
        h.setBlock(fan,CEProcessBlocks.COOLING_FAN.get());
        first.lazyTick();
        h.assertTrue(second.owner()==second && first.owner()==null,"Rebuilding the other hub cannot steal the wall back");
        h.succeed();
    }
    @GameTest(template="test_fractionation",timeoutTicks=180)
    public static void fanIsDrivenThroughAllThreeRadiatorTiersByTheShaftBelow(GameTestHelper h) {
        var fan=new BlockPos(5,6,5);
        var second=fan.east(3);
        var shaft=AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Y);
        var motor=AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,Direction.UP);
        h.setBlock(fan.below(5),motor);
        h.setBlock(fan.below(4),shaft);
        h.runAfterDelay(3,()->{
            ((CreativeMotorBlockEntity)h.getBlockEntity(fan.below(5))).generatedSpeed.setValue(32);
            cell(h,fan);
            makeup(h,fan).fill(new FluidStack(Fluids.WATER,900),EXECUTE);
            cell(h,second);
        });
        h.runAfterDelay(20,()->{
            float rpm=((CoolingFanBlockEntity)h.getBlockEntity(fan)).getSpeed();
            h.assertTrue(Math.abs(rpm)==32 && ((CoolingFanBlockEntity)h.getBlockEntity(second)).getSpeed()==0,
                "Only the fan above the preinstalled shaft can turn");
            for(int tier=1;tier<=3;tier++)
                h.assertTrue(((RadiatorBlockEntity)h.getBlockEntity(fan.below(tier))).getSpeed()==rpm,
                    "The Create network carries the same signed speed through every central tier");
            h.assertTrue(!h.getBlockState(fan.below(3).north()).getValue(CoolerRadiatorBlock.DRIVE),
                "The sump makeup port is outside the central drive");
            var socket=h.absolutePos(second.below(3));
            var shaftItem=AllBlocks.SHAFT.asStack();
            var player=h.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND,shaftItem);
            var hit=new BlockHitResult(Vec3.atBottomCenterOf(socket),Direction.DOWN,socket,false);
            h.assertTrue(shaftItem.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit)).consumesAction()
                && h.getBlockState(second.below(4))==shaft,"Clicking the unpowered socket places a vertical Create shaft");
            h.setBlock(second.below(5),motor);
            ((CreativeMotorBlockEntity)h.getBlockEntity(second.below(5))).generatedSpeed.setValue(-64);
        });
        h.runAfterDelay(35,()->{
            float firstRpm=((CoolingFanBlockEntity)h.getBlockEntity(fan)).getSpeed();
            float secondRpm=((CoolingFanBlockEntity)h.getBlockEntity(second)).getSpeed();
            h.assertTrue(firstRpm*secondRpm<0 && Math.abs(secondRpm)==64,
                "A shaft added after formation independently drives the other fan in reverse");
            h.setBlock(fan.below(4),Blocks.AIR);
        });
        h.runAfterDelay(50,()->{
            h.assertTrue(((CoolingFanBlockEntity)h.getBlockEntity(fan)).getSpeed()==0
                && Math.abs(((CoolingFanBlockEntity)h.getBlockEntity(second)).getSpeed())==64,
                "Removing the external shaft stops its own fan");
            h.setBlock(fan.below(4),shaft);
            h.setBlock(second.north(),Blocks.AIR);
        });
        h.runAfterDelay(65,()->{
            h.assertTrue(!h.getBlockState(second.below(3)).getValue(CoolerRadiatorBlock.DRIVE)
                && ((CoolingFanBlockEntity)h.getBlockEntity(second)).getSpeed()==0,
                "A broken cell releases the internal drive even while the shaft below remains powered");
            h.setBlock(second.north(),CEProcessBlocks.COOLING_FAN_SHROUD.get().defaultBlockState());
        });
        h.succeedWhen(()->{
            h.assertTrue(h.getTick()>=70,"Wait for both drive connections to settle");
            var bank=((RadiatorBlockEntity)h.getBlockEntity(fan.below(3))).owner();
            h.assertTrue(bank!=null && bank.fanCount()==1 && bank.fanRpm()==32 && bank.sprayWaterAmount()==900
                && ((RadiatorBlockEntity)h.getBlockEntity(second.below(3))).fanRpm()==64
                && ((RadiatorBlockEntity)h.getBlockEntity(second.below(3))).sprayWaterAmount()==0,
                "Each repaired cell reports only its own fan and sump");
        });
    }

    @GameTest(template="test_fractionation")
    public static void adjoiningRoofShroudsKeepSeparateExhaustRims(GameTestHelper h) {
        var centre = new BlockPos(5,5,5);
        var absolute = h.absolutePos(centre);
        var shroud = CEProcessBlocks.COOLING_FAN_SHROUD.get().defaultBlockState();
        for (Direction edge : Direction.Plane.HORIZONTAL) {
            var panel = shroud.setValue(CoolingFanShroudBlock.PART, CoolingFanShroudBlock.Part.SIDE)
                .setValue(CoolingFanShroudBlock.FACING, edge.getOpposite());
            var opposite = panel.setValue(CoolingFanShroudBlock.FACING, edge);
            h.setBlock(centre, panel);
            h.setBlock(centre.relative(edge), opposite);
            h.assertTrue(Block.shouldRenderFace(panel,h.getLevel(),absolute,edge,absolute.relative(edge))
                && Block.shouldRenderFace(opposite,h.getLevel(),absolute.relative(edge),edge.getOpposite(),absolute),
                "Each cell retains its own roof perimeter");
            h.assertTrue(panel.getCollisionShape(h.getLevel(), absolute).min(Direction.Axis.Y) == 0,
                "A neighbouring cell does not erase the skirt collision");
            h.setBlock(centre.relative(edge), Blocks.AIR.defaultBlockState());
            h.assertTrue(Block.shouldRenderFace(panel,h.getLevel(),absolute,edge,absolute.relative(edge))
                && panel.getCollisionShape(h.getLevel(), absolute).min(Direction.Axis.Y) == 0,
                "Removing a bay restores the full exterior skirt");
        }
        var northSide = CoolingFanShroudBlock.around(shroud,0,1);
        var roof = northSide.getCollisionShape(h.getLevel(),absolute).toAabbs();
        h.assertTrue(roof.stream().anyMatch(box -> box.contains(.5,.9,.33))
            && roof.stream().noneMatch(box -> box.contains(.5,.9,.1) || box.contains(.5,.9,.8)),
            "The raised exhaust rim belongs around the opening and keeps its throat and outer deck clear");
        var hub = CEProcessBlocks.COOLING_FAN.get().defaultBlockState().getCollisionShape(h.getLevel(),absolute).toAabbs();
        h.assertTrue(hub.stream().anyMatch(box -> box.contains(.125,.0625,.5))
            && roof.stream().anyMatch(box -> box.contains(.5,.0625,.8))
            && hub.stream().noneMatch(box -> box.contains(.125,.8,.5))
            && roof.stream().noneMatch(box -> box.contains(.5,.8,.8)),
            "The fixed supports on the hub and shroud can be hit below the rotor; their former upper positions are clear");
        var corner = CoolingFanShroudBlock.around(shroud,1,1);
        h.setBlock(centre,corner);
        h.setBlock(centre.north(),CoolingFanShroudBlock.around(shroud,1,-1));
        var boxes = corner.getCollisionShape(h.getLevel(),absolute).toAabbs();
        h.assertTrue(boxes.stream().anyMatch(box -> box.contains(.5,.5,.08))
            && boxes.stream().anyMatch(box -> box.contains(.08,.5,.5))
            && Block.shouldRenderFace(corner,h.getLevel(),absolute,Direction.WEST,absolute.west()),
            "Both faces of an adjoining corner keep their own skirt");
        h.setBlock(centre.north(),CoolingFanShroudBlock.around(shroud,0,1));
        h.assertTrue(corner.getCollisionShape(h.getLevel(),absolute).toAabbs().stream().anyMatch(box -> box.contains(.5,.5,.08))
            && Block.shouldRenderFace(corner,h.getLevel(),absolute,Direction.NORTH,absolute.north()),
            "A neighbouring skirt facing away must not open the seam");
        h.succeed();
    }
    @GameTest(template="test_fractionation")
    public static void radiatorCoolsTowardAmbientAndStopsThere(GameTestHelper h) {
        var fan=new BlockPos(5,5,5);
        var be=cell(h,fan);
        makeup(h,fan).fill(new FluidStack(Fluids.WATER,32000),EXECUTE);
        var drive=(CoolingFanBlockEntity)h.getBlockEntity(fan);
        var in=((RadiatorBlockEntity)h.getBlockEntity(fan.below().north())).port(Direction.NORTH);
        var out=((RadiatorBlockEntity)h.getBlockEntity(fan.below(3).south())).port(Direction.SOUTH);
        for(double temperature:new double[]{4,150,223.15,293.15,298.15,323.15}) {
            drive.setSpeed(0);
            var feed=FluidState.with(new FluidStack(Fluids.LAVA,100),temperature,FluidState.ATMOSPHERIC_PA);
            var saved=be.saveWithoutMetadata(h.getLevel().registryAccess());
            h.assertTrue(in.fill(feed,SIMULATE)==100 && saved.equals(be.saveWithoutMetadata(h.getLevel().registryAccess())),"Inlet simulation is read-only");
            in.fill(feed,EXECUTE);
            run(be);
            h.assertTrue(in.getFluidInTank(0).getAmount()==100 && out.drain(100,SIMULATE).isEmpty(),"Stopped fan retains the stock");
            drive.setSpeed(64);
            run(be);
            var product=out.drain(100,EXECUTE);
            double after=FluidState.kelvin(product);
            h.assertTrue(product.getAmount()==100 && (temperature>FluidState.AMBIENT_K+0.5 ? after<temperature-0.001 && after>=FluidState.AMBIENT_K-0.5 : Math.abs(after-temperature)<0.5)
                && Math.abs(FluidState.pascal(product)-FluidState.ATMOSPHERIC_PA)<1,"The fan cools toward ambient and never below it or warms the cold; pressure and volume stay fixed: "+temperature+" -> "+after);
        }
        for(double hot:new double[]{333.5,366.9,573.15,1073.15})
            h.assertTrue(in.fill(FluidState.with(new FluidStack(Fluids.LAVA,100),hot,FluidState.ATMOSPHERIC_PA),SIMULATE)==0,"The wet tower refuses liquid hotter than 60 C: "+hot);
        h.assertTrue(in.fill(FluidState.with(FluidForm.STEAM.stack(100),435.65,FluidState.ATMOSPHERIC_PA),SIMULATE)==0,"The wet tower refuses steam");
        h.succeed();
    }
    @GameTest(template="test_fractionation")
    public static void aNeighbourDoesNotBoostThroughputAndBackpressureRetainsBothFluids(GameTestHelper h){
        var fan=new BlockPos(5,5,5);var be=cell(h,fan);var inletPart=(RadiatorBlockEntity)h.getBlockEntity(fan.below().north());var in=inletPart.port(Direction.NORTH);var out=((RadiatorBlockEntity)h.getBlockEntity(fan.below(3).south())).port(Direction.SOUTH);
        makeup(h,fan).fill(new FluidStack(Fluids.WATER,32000),EXECUTE);
        ((CoolingFanBlockEntity)h.getBlockEntity(fan)).setSpeed(64);in.fill(warm(1000),EXECUTE);run(be);h.assertTrue(out.drain(1000,EXECUTE).getAmount()==100,"One fan at 64 RPM converts 100 per step");
        ((CoolingFanBlockEntity)h.getBlockEntity(fan)).setSpeed(128);run(be);h.assertTrue(out.drain(1000,EXECUTE).getAmount()==200,"Doubling fan speed doubles throughput");
        var second=fan.east(3);
        var neighbour=cell(h,second);
        ((CoolingFanBlockEntity)h.getBlockEntity(fan)).setSpeed(64);
        ((CoolingFanBlockEntity)h.getBlockEntity(second)).setSpeed(128);
        run(neighbour);
        run(be);
        h.assertTrue(neighbour.sprayWaterAmount()==0 && neighbour.actualFlow()==0 && neighbour.port(null).getFluidInTank(0).isEmpty()
            && out.drain(1000,EXECUTE).getAmount()==100,"An adjacent, unducted cell supplies neither capacity nor RPM");
        for(int i=0;i<1000 && !in.getFluidInTank(0).isEmpty();i++){run(be);out.drain(1000,EXECUTE);}
        h.assertTrue(in.getFluidInTank(0).isEmpty(),"The first feed drains before the capacity check");
        in.fill(warm(32000),EXECUTE);for(int i=0;i<320;i++)run(be);
        int waterBeforeBackpressure=be.sprayWaterAmount();
        in.fill(warm(100),EXECUTE);run(be);
        h.assertTrue(in.getFluidInTank(0).getAmount()==100 && out.getFluidInTank(1).getAmount()==32000
            && be.sprayWaterAmount()==waterBeforeBackpressure,"Full output retains the process stock and the cooling water");
        var old=out;be.loadWithComponents(be.saveWithoutMetadata(h.getLevel().registryAccess()),h.getLevel().registryAccess());be.lazyTick();
        h.assertTrue(old.drain(1,EXECUTE).isEmpty(),"Reload invalidates a held output capability");h.succeed();
    }
    @GameTest(template="test_fractionation")
    public static void sumpPaysForCoolingAndReloadKeepsTheFraction(GameTestHelper h) {
        var fan=new BlockPos(5,5,5);
        var master=cell(h,fan);
        var in=((RadiatorBlockEntity)h.getBlockEntity(fan.below().north())).port(Direction.NORTH);
        var out=((RadiatorBlockEntity)h.getBlockEntity(fan.below(3).south())).port(Direction.SOUTH);
        var water=makeup(h,fan);
        var feed=warm(100);
        var makeUpWater=new FluidStack(Fluids.WATER,2);
        h.assertTrue(water!=null && water.fill(FluidForm.STEAM.stack(100),EXECUTE)==0 && water.fill(new FluidStack(Fluids.LAVA,100),EXECUTE)==0,
            "Only liquid water goes into the sump");
        h.assertTrue(water.fill(makeUpWater,SIMULATE)==2 && master.sprayWaterAmount()==0 && water.drain(100,SIMULATE).isEmpty(),
            "The makeup port simulates cleanly and does not drain process stock");
        in.fill(feed,EXECUTE);
        ((CoolingFanBlockEntity)h.getBlockEntity(fan)).setSpeed(64);
        run(master);
        h.assertTrue(!master.spraying() && master.actualFlow()==0 && in.getFluidInTank(0).getAmount()==100,"An empty sump stops cooling");
        water.fill(makeUpWater,EXECUTE);
        double perMb=RadiatorBlockEntity.cooling(feed,FluidState.kelvin(feed)).sprayWaterFor(1);
        int paid=(int)Math.floor(2/perMb);
        h.assertTrue(paid>0 && paid<100,"Fixture must have less makeup water than a complete pass needs");
        run(master);
        h.assertTrue(out.drain(100,EXECUTE).getAmount()==paid && master.sprayWaterAmount()==2-(int)Math.floor(perMb*paid),
            "Water availability limits throughput by the heat actually rejected");
        var saved=master.saveWithoutMetadata(h.getLevel().registryAccess());
        h.assertTrue(saved.getDouble("EvaporationCarry")>0,"A fractional mB of evaporation remains in the sump");
        master.loadWithComponents(saved,h.getLevel().registryAccess());
        master.lazyTick();
        h.assertTrue(water.fill(makeUpWater,EXECUTE)==0,"An old water capability cannot fill a reloaded bank");
        water=makeup(h,fan);
        water.fill(makeUpWater,EXECUTE);
        var outlet=((RadiatorBlockEntity)h.getBlockEntity(fan.below(3).south())).port(Direction.SOUTH);
        run(master);
        int recovered=outlet.drain(100,EXECUTE).getAmount();
        h.assertTrue(paid+recovered==100 && master.sprayWaterAmount()==4-(int)Math.floor(100*perMb),
            "Two partial passes across reload must charge the same latent heat as the full batch");
        int reserve=master.sprayWaterAmount();
        ((RadiatorBlockEntity)h.getBlockEntity(fan.below().north())).port(Direction.NORTH).fill(new FluidStack(Fluids.WATER,5),EXECUTE);
        run(master);
        h.assertTrue(outlet.drain(5,EXECUTE).getAmount()==5 && master.sprayWaterAmount()==reserve,
            "Ambient water traverses wet tubes without consuming evaporative cooling");
        h.succeed();
    }

    @GameTest(template="test_fractionation",timeoutTicks=220)
    public static void aPreinstalledCreateTeePumpsWaterIntoTheSeparateSump(GameTestHelper h) {
        var fan=new BlockPos(7,5,8);
        var tee=fan.below(3).north(2);
        var pump=tee.east(3);
        var pipe=AllBlocks.FLUID_PIPE.getDefaultState();
        for(var side:Direction.values())
            pipe=pipe.setValue(FluidPipeBlock.PROPERTY_BY_DIRECTION.get(side),side.getAxis()==Direction.Axis.X);
        h.setBlock(tee.west(2),Blocks.STONE);
        for(int i=-1;i<=2;i++)h.setBlock(tee.east(i),pipe);
        h.setBlock(pump,AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING,Direction.WEST));
        h.setBlock(pump.south(),AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        h.setBlock(pump.south().west(),AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
        h.setBlock(pump.east(),AllBlocks.FLUID_TANK.getDefaultState());
        h.runAfterDelay(4,()->{
            h.assertTrue(!h.getBlockState(tee).getValue(FluidPipeBlock.PROPERTY_BY_DIRECTION.get(Direction.SOUTH)),"The straight line precedes the sump");
            cell(h,fan);
            ((CreativeMotorBlockEntity)h.getBlockEntity(pump.south().west())).generatedSpeed.setValue(64);
            ((FluidTankBlockEntity)h.getBlockEntity(pump.east())).getTankInventory().fill(new FluidStack(Fluids.WATER,500),EXECUTE);
        });
        h.succeedWhen(()->{
            h.assertTrue(h.getBlockState(tee).getValue(FluidPipeBlock.PROPERTY_BY_DIRECTION.get(Direction.SOUTH)),"The line must open a real tee toward the new makeup port");
            var master=(RadiatorBlockEntity)h.getBlockEntity(fan.below(3));
            h.assertTrue(master.sprayWaterAmount()==500 && master.port(null).getFluidInTank(0).isEmpty(),"The pump must fill only the sump");
        });
    }

    private static void pipe(GameTestHelper h,BlockPos pos,Direction... connections) {
        var state=AllBlocks.FLUID_PIPE.getDefaultState();
        var faces=java.util.List.of(connections);
        for (var side:Direction.values()) state=state.setValue(FluidPipeBlock.PROPERTY_BY_DIRECTION.get(side),faces.contains(side));
        h.setBlock(pos,state);
    }
    private static void southPump(GameTestHelper h,BlockPos pump) {
        h.setBlock(pump,AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING,Direction.SOUTH));
        h.setBlock(pump.above(),AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z));
        h.setBlock(pump.above().south(),AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,Direction.NORTH));
        ((CreativeMotorBlockEntity)h.getBlockEntity(pump.above().south())).generatedSpeed.setValue(128);
    }
    private static RadiatorBlockEntity poweredCell(GameTestHelper h,BlockPos fan,Block body) {
        var tower=cell(h,fan,body);
        h.setBlock(fan.below(4),AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,Direction.UP));
        ((CreativeMotorBlockEntity)h.getBlockEntity(fan.below(4))).generatedSpeed.setValue(64);
        var water=makeup(h,fan);
        if (water!=null) water.fill(new FluidStack(Fluids.WATER,4000),EXECUTE);
        return tower;
    }
    @GameTest(template="test_fractionation")
    public static void manualSeriesPipeCarriesOneCondensedBatchThroughTwoFans(GameTestHelper h) {
        // Two forced draft banks in series (the batch is carried over by hand): the first condenses, the second cools further.
        var secondBase=BANK.east(4);
        var first=bank(h,BANK,64);var second=bank(h,secondBase,64);
        // A fan passes 100 mB of gas a step, so steam condenses in whole batches of the ratio as the passes add up.
        int ratio=Steam.ratio();
        header(h,BANK,Direction.NORTH).fill(FluidState.with(FluidForm.STEAM.stack(2*ratio),435.65,FluidState.ATMOSPHERIC_PA),EXECUTE);
        for(int pass=0;pass<2*ratio/100+2;pass++)first.process();
        var condensed=header(h,BANK.south(2),Direction.SOUTH).drain(100,EXECUTE);
        h.assertTrue(condensed.getAmount()==2 && FluidState.liquidWater(condensed),"All steam must condense at the first bank");
        header(h,secondBase,Direction.NORTH).fill(condensed,EXECUTE);second.process();
        var product=header(h,secondBase.south(2),Direction.SOUTH).drain(100,EXECUTE);
        h.assertTrue(product.getAmount()==2 && FluidState.liquidWater(product)
            && FluidState.kelvin(product)<FluidState.kelvin(condensed)-0.01 && FluidState.kelvin(product)>=FluidState.AMBIENT_K-0.5,"The condensate cools further in the second bank");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void openTowerHasOneInletOneOutletAndEvaporatesProcessWater(GameTestHelper h) {
        var fan=new BlockPos(5,5,5);
        var open=cell(h,fan,CEProcessBlocks.OPEN_COOLING_RADIATOR.get());
        h.assertTrue(open.owner()==open && makeup(h,fan)==null
            && !h.getBlockState(fan.below(3).north()).getValue(CoolerRadiatorBlock.PORT),"The open tower has no lower front port");
        var in=h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,h.absolutePos(fan.below().north()),Direction.NORTH);
        var out=((RadiatorBlockEntity)h.getBlockEntity(fan.below(3).south())).port(Direction.SOUTH);
        h.assertTrue(in!=null && out!=null,"Open tower keeps its inlet and outlet");
        h.assertTrue(in.fill(new FluidStack(Fluids.LAVA,100),SIMULATE)==0,"The open tower refuses non-water fluids");
        ((CoolingFanBlockEntity)h.getBlockEntity(fan)).setSpeed(64);
        in.fill(warm(1000),EXECUTE);
        for (int i=0;i<10;i++) run(open);
        int made=out.drain(1000,EXECUTE).getAmount();
        h.assertTrue(made>0 && made<1000 && open.spraying(),"Cooled output is smaller than the input: the loss evaporated, no make-up needed: "+made+" "+open.spraying()+" "+open.port(null).getFluidInTank(1).getAmount());
        h.succeed();
    }
    @GameTest(template="test_fractionation")
    public static void closedTowerStillExposesItsMakeupPort(GameTestHelper h) {
        var fan=new BlockPos(5,5,5);
        cell(h,fan);
        var water=makeup(h,fan);
        h.assertTrue(water!=null && water.fill(new FluidStack(Fluids.WATER,500),EXECUTE)==500,"Closed tower keeps make-up port");
        h.succeed();
    }
    @GameTest(template="test_fractionation",timeoutTicks=240)
    public static void manualParallelTeeSuppliesBothIndependentInlets(GameTestHelper h) {
        var leftFan=new BlockPos(5,6,8);
        var rightFan=leftFan.east(6);
        var left=poweredCell(h,leftFan,CEProcessBlocks.COOLER_RADIATOR.get());
        var right=poweredCell(h,rightFan,CEProcessBlocks.OPEN_COOLING_RADIATOR.get());
        var branch=leftFan.below().north(2);
        var tee=branch.east(3);
        var pump=tee.north(2);
        h.setBlock(pump.north(),AllBlocks.FLUID_TANK.getDefaultState());
        southPump(h,pump);
        pipe(h,pump.south(),Direction.NORTH,Direction.SOUTH);
        for (int i=0;i<=6;i++) {
            if (i==0) pipe(h,branch,Direction.SOUTH,Direction.EAST);
            else if (i==6) pipe(h,branch.east(i),Direction.WEST,Direction.SOUTH);
            else if (i==3) pipe(h,tee,Direction.WEST,Direction.EAST,Direction.NORTH);
            else pipe(h,branch.east(i),Direction.WEST,Direction.EAST);
        }
        h.runAfterDelay(8,()->((FluidTankBlockEntity)h.getBlockEntity(pump.north()))
            .getTankInventory().fill(warm(1000),EXECUTE));
        h.succeedWhen(()->{
            var a=left.port(null).getFluidInTank(1);
            var b=right.port(null).getFluidInTank(1);
            h.assertTrue(!a.isEmpty() && !b.isEmpty() && a.getAmount()+b.getAmount()<=1000 && a.getAmount()+b.getAmount()>900,
                "The external tee divides one finite charge between two independent inventories");
            h.assertTrue(FluidState.kelvin(a)<323.15-0.001 && FluidState.kelvin(b)<323.15-0.001 && Math.abs(FluidState.kelvin(a)-FluidState.kelvin(b))<0.5,
                "Both branches cool by one pass");
        });
    }

    @GameTest(template="test_fractionation")
    public static void aFanCondensesOrdinarySteamIntoOrdinaryWater(GameTestHelper h){
        // Steam is a forced draft cooler's job; the wet tower refuses it.
        int ratio=Steam.ratio();
        var steam=FluidState.with(FluidForm.STEAM.stack(10*ratio),435.65,FluidState.ATMOSPHERIC_PA);
        var fan=new BlockPos(5,5,5);cell(h,fan);
        h.assertTrue(((RadiatorBlockEntity)h.getBlockEntity(fan.below().north())).port(Direction.NORTH).fill(steam,SIMULATE)==0,"The wet tower refuses steam");
        var head=bank(h,BANK.east(8).south(8),128);
        header(h,BANK.east(8).south(8),Direction.NORTH).fill(steam,EXECUTE);
        // Seven 200 mB passes carry over to one whole batch of the ratio.
        for(int pass=0;pass<ratio/200+1;pass++)head.process();
        var water=header(h,BANK.east(8).south(8).south(2),Direction.SOUTH).drain(1000,EXECUTE);
        h.assertTrue(FluidState.liquidWater(water) && Math.abs(FluidState.kelvin(water)-FluidState.boilingKelvin(water,FluidState.ATMOSPHERIC_PA))<2 && water.getAmount()==1
            && header(h,BANK.east(8).south(8),Direction.NORTH).getFluidInTank(0).getAmount()==9*ratio,"A fixed conversion preserves the remaining steam and completed condensate");
        h.succeed();
    }

    private static IFluidHandler cap(GameTestHelper h,BlockPos pos,Direction side) {
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,h.absolutePos(pos),side);
    }
    @GameTest(template="test_fractionation")
    public static void wetTowerSidePanelsJoinAndSeparate(GameTestHelper h) {
        var fan=new BlockPos(4,6,5);
        var body=CEProcessBlocks.COOLER_RADIATOR.get();
        var a=cell(h,fan,body);
        var b=cell(h,fan.east(3),body);
        var edge=fan.east().below(3);
        for (int y=0;y<3;y++) for (int z=-1;z<=1;z++) {
            var pos=edge.offset(0,y,z);
            var left=h.getBlockState(pos);
            var right=h.getBlockState(pos.east());
            h.assertTrue(CoolerRadiatorBlock.joinsShell(left,right,Direction.EAST)
                && CoolerRadiatorBlock.joinsShell(right,left,Direction.WEST),"Aligned side panels join in both directions");
            h.assertTrue(!CoolerRadiatorBlock.joinsShell(left,right.setValue(CoolerRadiatorBlock.FACING,Direction.SOUTH),Direction.EAST),
                "Reversed towers keep their side walls");
        }
        h.assertTrue(a.sumpCapacity()==RadiatorBlockEntity.SUMP_CAPACITY,"Side panels do not reroute existing pipes");
        h.setBlock(fan.east(3),Blocks.AIR);
        b.lazyTick();
        a.lazyTick();
        h.assertTrue(!CoolerRadiatorBlock.joinsShell(h.getBlockState(edge),h.getBlockState(edge.east()),Direction.EAST),
            "The exposed side wall returns after disassembly");
        h.succeed();
    }

    /** Two towers front-to-back (A in front of B along north): the touching steel walls have no ports, the row shares tanks, sump and both fans. */
    private static void sharedRow(GameTestHelper h,Block body) {
        boolean open=body==CEProcessBlocks.OPEN_COOLING_RADIATOR.get();
        var fanB=new BlockPos(5,6,7);var fanA=fanB.north(3);
        var a=cell(h,fanA,body);var b=cell(h,fanB,body);
        var baseA=fanA.below(3);var baseB=fanB.below(3);
        h.assertTrue(a.owner()==a && b.owner()==b && a.sumpCapacity()==2*RadiatorBlockEntity.SUMP_CAPACITY,"Touching towers form one row");
        h.assertTrue(cap(h,baseA.south(),Direction.SOUTH)==null && cap(h,baseB.north(),Direction.NORTH)==null
            && cap(h,baseB.north().above(2),Direction.NORTH)==null,"The touching steel walls have no port capability");
        ((CoolingFanBlockEntity)h.getBlockEntity(fanA)).setSpeed(64);((CoolingFanBlockEntity)h.getBlockEntity(fanB)).setSpeed(64);
        var inlet=cap(h,baseA.north().above(2),Direction.NORTH);
        if (!open) {
            h.assertTrue(cap(h,baseA.north(),Direction.NORTH).fill(new FluidStack(Fluids.WATER,40000),EXECUTE)==40000,"The exposed make-up port fills the shared sump");
            h.assertTrue(a.sprayWaterAmount()==40000 && b.sprayWaterAmount()==40000,"Both cells see the shared sump");
        }
        h.assertTrue(inlet.fill(warm(40000),EXECUTE)==40000,"The shared input holds more than one cell's buffer");
        var backInlet=cap(h,baseB.south().above(2),Direction.SOUTH);
        h.assertTrue(backInlet!=null && backInlet.getFluidInTank(0).getAmount()==40000,"The far end's inlet reads the same shared input");
        run(a);run(b);
        h.assertTrue(a.actualFlow()>0 && b.actualFlow()>0 && a.actualFlow()+b.actualFlow()>=(open ? 150 : 200),"Both fans process the shared stream");
        var outlet=cap(h,baseB.south(),Direction.SOUTH);
        int cooled=outlet.getFluidInTank(1).getAmount();
        h.assertTrue(cooled>=(open ? 150 : 200) && cap(h,baseB.north().above(1),Direction.NORTH)==null,"Output of both fans collects in the shared output");
        int total=a.storedMb()+b.storedMb();
        // Break B's fan: the row splits and B takes its half.
        h.setBlock(fanB,Blocks.AIR);b.lazyTick();a.lazyTick();
        h.assertTrue(a.owner()==a && b.owner()==null && a.sumpCapacity()==RadiatorBlockEntity.SUMP_CAPACITY,"Breaking one cell splits the row");
        h.assertTrue(a.storedMb()+b.storedMb()==total && b.storedMb()>0 && a.storedMb()>0,"Splitting neither loses nor duplicates fluid");
        h.assertTrue(cap(h,baseA.south(),Direction.SOUTH)!=null,"The freed wall regains its outlet");
        h.succeed();
    }
    @GameTest(template="test_fractionation") public static void closedTowersShareTanksAndFans(GameTestHelper h) { sharedRow(h,CEProcessBlocks.COOLER_RADIATOR.get()); }
    @GameTest(template="test_fractionation") public static void openTowersShareTanksAndFans(GameTestHelper h) { sharedRow(h,CEProcessBlocks.OPEN_COOLING_RADIATOR.get()); }
    @GameTest(template="test_fractionation")
    public static void incompatibleContentsAreNeverDeleted(GameTestHelper h) {
        var fanB=new BlockPos(5,6,7);var fanA=fanB.north(3);
        var b=cell(h,fanB);
        cap(h,fanB.below(3).north().above(2),Direction.NORTH).fill(new FluidStack(Fluids.LAVA,500),EXECUTE);
        h.setBlock(fanB,Blocks.AIR);b.lazyTick();
        var a=cell(h,fanA);
        cap(h,fanA.below(3).north().above(2),Direction.NORTH).fill(warm(700),EXECUTE);
        h.setBlock(fanB,CEProcessBlocks.COOLING_FAN.get());b.lazyTick();a.lazyTick();
        h.assertTrue(b.owner()==b && a.sumpCapacity()==2*RadiatorBlockEntity.SUMP_CAPACITY,"The repaired tower joins the row");
        h.assertTrue(a.storedMb()+b.storedMb()==1200 && b.storedMb()==500,"Joining towers with different fluids keeps both stocks apart");
        h.succeed();
    }
}
