package net.createplant.gametest;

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
import net.createplant.CreatePlant;
import net.createplant.block.CoolerRadiatorBlock;
import net.createplant.block.CoolingFanShroudBlock;
import net.createplant.block.entity.*;
import net.createplant.registry.*;
import net.createplant.thermal.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreatePlant.MOD_ID)
@PrefixGameTestTemplate(false)
public class RadiatorTemperatureGameTests {
    public static RadiatorBlockEntity cell(GameTestHelper h,BlockPos fan){
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)for(int y=0;y<4;y++)h.setBlock(fan.offset(x,y-3,z),y<3 ? CEProcessBlocks.COOLER_RADIATOR.get().defaultBlockState() : x==0 && z==0 ? CEProcessBlocks.COOLING_FAN.get().defaultBlockState() : CEProcessBlocks.COOLING_FAN_SHROUD.get().defaultBlockState());
        var be=(RadiatorBlockEntity)h.getBlockEntity(fan.below(3));be.lazyTick();return be.owner();
    }
    static IFluidHandler makeup(GameTestHelper h,BlockPos fan) {
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,h.absolutePos(fan.below(3).north()),Direction.NORTH);
    }
    private static void run(RadiatorBlockEntity be){for(int i=0;i<5;i++)be.tick();}
    @GameTest(template="test_fractionation")
    public static void serviceHatchOpensBesideThePipesAndMovesToTheEndOnExpansion(GameTestHelper h) {
        var fan=new BlockPos(5,6,5);
        var bank=cell(h,fan);
        var door=fan.north().west().below(2);
        var access=h.makeMockPlayer(GameType.SURVIVAL);
        var hatch=CoolerRadiatorBlock.PANEL;
        var closed=CoolerRadiatorBlock.Panel.CLOSED;
        var open=CoolerRadiatorBlock.Panel.OPEN;
        h.assertTrue(h.getBlockState(door).getValue(hatch)==closed,"A single bay has a closed hatch beside its process connection");
        var at=h.absolutePos(door);
        var front=new BlockHitResult(Vec3.atCenterOf(at),Direction.NORTH,at,false);
        var back=new BlockHitResult(Vec3.atCenterOf(at),Direction.SOUTH,at,false);
        h.assertTrue(!h.getBlockState(door).useWithoutItem(h.getLevel(),access,back).consumesAction(),"The inside face is not the handle");
        h.assertTrue(h.getBlockState(door).useWithoutItem(h.getLevel(),access,front).consumesAction(),"The outer cover opens by hand");
        bank.lazyTick();
        h.assertTrue(h.getBlockState(door).getValue(hatch)==open && makeup(h,fan).fill(new FluidStack(Fluids.WATER,500),EXECUTE)==500,
            "Rechecking the operating tower preserves the open cover and its adjacent makeup port");
        var lid=new BlockHitResult(Vec3.atCenterOf(at.above()),Direction.NORTH,at.above(),false);
        h.getBlockState(door.above()).useWithoutItem(h.getLevel(),access,lid);
        h.assertTrue(h.getBlockState(door).getValue(hatch)==closed,"The raised cover also closes from the block above");
        h.getBlockState(door).useWithoutItem(h.getLevel(),access,front);
        var next=fan.east(3);
        cell(h,next);
        var newDoor=next.east().north().below(2);
        h.assertTrue(h.getBlockState(door).getValue(hatch)==CoolerRadiatorBlock.Panel.NONE
            && h.getBlockState(newDoor).getValue(hatch)==closed && h.getBlockState(newDoor).getValue(CoolerRadiatorBlock.FACING)==Direction.EAST,
            "An extended bank has its hatch on the new service end and seals the old wall");
        h.assertTrue(bank.sprayWaterAmount()==500,"Reshaping the service wall preserves the water in the sump");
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
            h.assertTrue(bank!=null && bank.fanCount()==2 && bank.fanRpm()==96 && bank.sprayWaterAmount()==900,
                "Both shafts reconnect on repair and the shared sump keeps its contents");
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
            h.assertTrue(!Block.shouldRenderFace(panel,h.getLevel(),absolute,edge,absolute.relative(edge))
                && !Block.shouldRenderFace(opposite,h.getLevel(),absolute.relative(edge),edge.getOpposite(),absolute),
                "Both deep roof faces must be culled at a shared bay edge");
            h.assertTrue(panel.getCollisionShape(h.getLevel(), absolute).min(Direction.Axis.Y) == 9/16d,
                "Only the shallow roof deck may cross the shared bay edge");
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
        var corner = CoolingFanShroudBlock.around(shroud,1,1);
        h.setBlock(centre,corner);
        h.setBlock(centre.north(),CoolingFanShroudBlock.around(shroud,1,-1));
        var boxes = corner.getCollisionShape(h.getLevel(),absolute).toAabbs();
        h.assertTrue(boxes.stream().noneMatch(box -> box.contains(.5,.5,.08))
            && boxes.stream().anyMatch(box -> box.contains(.08,.5,.5))
            && Block.shouldRenderFace(corner,h.getLevel(),absolute,Direction.WEST,absolute.west()),
            "A joined corner must keep its exposed west skirt while opening the north edge");
        h.setBlock(centre.north(),CoolingFanShroudBlock.around(shroud,0,1));
        h.assertTrue(corner.getCollisionShape(h.getLevel(),absolute).toAabbs().stream().anyMatch(box -> box.contains(.5,.5,.08))
            && Block.shouldRenderFace(corner,h.getLevel(),absolute,Direction.NORTH,absolute.north()),
            "A neighbouring skirt facing away must not open the seam");
        h.succeed();
    }
    @GameTest(template="test_fractionation")
    public static void radiatorCoolsOneLevelAndStopsAtAmbient(GameTestHelper h) {
        var fan=new BlockPos(5,5,5);
        var be=cell(h,fan);
        makeup(h,fan).fill(new FluidStack(Fluids.WATER,32000),EXECUTE);
        var drive=(CoolingFanBlockEntity)h.getBlockEntity(fan);
        var in=((RadiatorBlockEntity)h.getBlockEntity(fan.below(2).north())).port(Direction.NORTH);
        var out=((RadiatorBlockEntity)h.getBlockEntity(fan.below(2).south())).port(Direction.SOUTH);
        for(int temperature=0;temperature<=16;temperature++) {
            drive.setSpeed(0);
            var feed=FluidState.with(new FluidStack(Fluids.LAVA,100),temperature,4);
            var saved=be.saveWithoutMetadata(h.getLevel().registryAccess());
            h.assertTrue(in.fill(feed,SIMULATE)==100 && saved.equals(be.saveWithoutMetadata(h.getLevel().registryAccess())),"Inlet simulation is read-only");
            in.fill(feed,EXECUTE);
            run(be);
            h.assertTrue(in.getFluidInTank(0).getAmount()==100 && out.drain(100,SIMULATE).isEmpty(),"Stopped fan retains the stock");
            drive.setSpeed(64);
            run(be);
            var product=out.drain(100,EXECUTE);
            h.assertTrue(product.getAmount()==100 && FluidState.temperature(product)==(temperature>8 ? temperature-1 : temperature)
                && FluidState.pressure(product)==4,"The temperature advances at most one level; pressure and volume stay fixed");
        }
        h.succeed();
    }
    @GameTest(template="test_fractionation")
    public static void fanSpeedAndAreaScaleThroughputWhileFullOutputsKeepAllInventory(GameTestHelper h){
        var fan=new BlockPos(5,5,5);var be=cell(h,fan);var inletPart=(RadiatorBlockEntity)h.getBlockEntity(fan.below(2).north());var in=inletPart.port(Direction.NORTH);var out=((RadiatorBlockEntity)h.getBlockEntity(fan.below(2).south())).port(Direction.SOUTH);
        makeup(h,fan).fill(new FluidStack(Fluids.WATER,32000),EXECUTE);
        ((CoolingFanBlockEntity)h.getBlockEntity(fan)).setSpeed(64);in.fill(FluidForm.WARM_WATER.stack(1000),EXECUTE);run(be);h.assertTrue(out.drain(1000,EXECUTE).getAmount()==100,"One fan at 64 RPM converts 100 per step");
        ((CoolingFanBlockEntity)h.getBlockEntity(fan)).setSpeed(128);run(be);h.assertTrue(out.drain(1000,EXECUTE).getAmount()==200,"Doubling fan speed doubles throughput");
        var second=fan.east(3);cell(h,second);be.lazyTick();be=be.owner();((CoolingFanBlockEntity)h.getBlockEntity(fan)).setSpeed(64);((CoolingFanBlockEntity)h.getBlockEntity(second)).setSpeed(64);
        h.assertTrue(be.fanCount()==2 && in.fill(FluidForm.WARM_WATER.stack(1),EXECUTE)==0,"Expanding the bank retires the old port geometry");
        var left=(RadiatorBlockEntity)h.getBlockEntity(fan.below(2).west());var right=(RadiatorBlockEntity)h.getBlockEntity(second.below(2).east());in=(left.isInlet() ? left.port(Direction.WEST) : right.port(Direction.EAST));out=(left.isInlet() ? right.port(Direction.EAST) : left.port(Direction.WEST));run(be);h.assertTrue(out.drain(1000,EXECUTE).getAmount()==200,"Two fans give two conversion units");
        for(int i=0;i<1000 && !in.getFluidInTank(0).isEmpty();i++){run(be);out.drain(1000,EXECUTE);}
        h.assertTrue(in.getFluidInTank(0).isEmpty(),"The first feed drains before the capacity check");
        in.fill(FluidForm.WARM_WATER.stack(32000),EXECUTE);for(int i=0;i<160;i++)run(be);
        int waterBeforeBackpressure=be.sprayWaterAmount();
        in.fill(FluidForm.WARM_WATER.stack(100),EXECUTE);run(be);
        h.assertTrue(in.getFluidInTank(0).getAmount()==100 && out.getFluidInTank(1).getAmount()==32000
            && be.sprayWaterAmount()==waterBeforeBackpressure,"Full output retains the process stock and the cooling water");
        var old=out;be.loadWithComponents(be.saveWithoutMetadata(h.getLevel().registryAccess()),h.getLevel().registryAccess());be.lazyTick();
        h.assertTrue(old.drain(1,EXECUTE).isEmpty(),"Reload invalidates a held output capability");h.succeed();
    }
    @GameTest(template="test_fractionation")
    public static void sumpPaysForCoolingAndReloadKeepsTheFraction(GameTestHelper h) {
        var fan=new BlockPos(5,5,5);
        var master=cell(h,fan);
        var in=((RadiatorBlockEntity)h.getBlockEntity(fan.below(2).north())).port(Direction.NORTH);
        var out=((RadiatorBlockEntity)h.getBlockEntity(fan.below(2).south())).port(Direction.SOUTH);
        var water=makeup(h,fan);
        var feed=FluidForm.WARM_WATER.stack(100);
        var makeUpWater=new FluidStack(Fluids.WATER,8);
        h.assertTrue(water!=null && water.fill(FluidForm.STEAM.stack(100),EXECUTE)==0 && water.fill(new FluidStack(Fluids.LAVA,100),EXECUTE)==0,
            "Only liquid water goes into the sump");
        h.assertTrue(water.fill(makeUpWater,SIMULATE)==8 && master.sprayWaterAmount()==0 && water.drain(100,SIMULATE).isEmpty(),
            "The makeup port simulates cleanly and does not drain process stock");
        in.fill(feed,EXECUTE);
        ((CoolingFanBlockEntity)h.getBlockEntity(fan)).setSpeed(64);
        run(master);
        h.assertTrue(!master.spraying() && master.actualFlow()==0 && in.getFluidInTank(0).getAmount()==100,"An empty sump stops cooling");
        water.fill(makeUpWater,EXECUTE);
        double perMb=RadiatorBlockEntity.cooling(feed,FluidState.kelvin(FluidState.temperature(feed))).sprayWaterFor(1);
        int paid=(int)Math.floor(8/perMb);
        h.assertTrue(paid>0 && paid<100,"Fixture must have less makeup water than a complete pass needs");
        run(master);
        h.assertTrue(out.drain(100,EXECUTE).getAmount()==paid && master.sprayWaterAmount()==8-(int)Math.floor(perMb*paid),
            "Water availability limits throughput by the heat actually rejected");
        var saved=master.saveWithoutMetadata(h.getLevel().registryAccess());
        h.assertTrue(saved.getDouble("EvaporationCarry")>0,"A fractional mB of evaporation remains in the sump");
        master.loadWithComponents(saved,h.getLevel().registryAccess());
        master.lazyTick();
        h.assertTrue(water.fill(makeUpWater,EXECUTE)==0,"An old water capability cannot fill a reloaded bank");
        water=makeup(h,fan);
        water.fill(makeUpWater,EXECUTE);
        var outlet=((RadiatorBlockEntity)h.getBlockEntity(fan.below(2).south())).port(Direction.SOUTH);
        run(master);
        int recovered=outlet.drain(100,EXECUTE).getAmount();
        h.assertTrue(paid+recovered==100 && master.sprayWaterAmount()==16-(int)Math.floor(100*perMb),
            "Two partial passes across reload must charge the same latent heat as the full batch");
        int reserve=master.sprayWaterAmount();
        ((RadiatorBlockEntity)h.getBlockEntity(fan.below(2).north())).port(Direction.NORTH).fill(new FluidStack(Fluids.WATER,5),EXECUTE);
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

    @GameTest(template="test_fractionation")
    public static void aFanCondensesOrdinarySteamIntoOrdinaryWater(GameTestHelper h){
        var fan=new BlockPos(5,5,5);var be=cell(h,fan);((CoolingFanBlockEntity)h.getBlockEntity(fan)).setSpeed(128);
        var in=((RadiatorBlockEntity)h.getBlockEntity(fan.below(2).north())).port(Direction.NORTH);var out=((RadiatorBlockEntity)h.getBlockEntity(fan.below(2).south())).port(Direction.SOUTH);
        makeup(h,fan).fill(new FluidStack(Fluids.WATER,1000),EXECUTE);
        var steam=FluidState.with(FluidForm.STEAM.stack(1000),10,4);
        in.fill(steam,EXECUTE);run(be);var water=out.drain(1000,EXECUTE);
        h.assertTrue(FluidState.liquidWater(water) && FluidState.temperature(water)==9 && water.getAmount()==200 && in.getFluidInTank(0).getAmount()==800,"A fixed conversion preserves the remaining steam and completed condensate");
        double evaporated=(1000-be.sprayWaterAmount())*Concentration.JOULES_PER_MB
            +be.saveWithoutMetadata(h.getLevel().registryAccess()).getDouble("EvaporationCarry");
        double latent=HeatContent.latent(steam.copyWithAmount(200));
        var pressurised=FluidState.with(steam,10,12);
        double liquidDuty=RadiatorBlockEntity.cooling(pressurised,FluidState.kelvin(10)).sprayWaterFor(200)*Concentration.JOULES_PER_MB;
        h.assertTrue(latent>0 && evaporated>=latent && evaporated>liquidDuty,
            "The sump pays for condensation as well as sensible cooling; water at the same temperature under high pressure needs less");
        h.succeed();
    }
}
