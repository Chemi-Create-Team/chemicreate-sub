package net.createplant.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.createplant.CreatePlant;
import net.createplant.block.InstrumentPanelBlock;
import net.createplant.block.entity.*;
import net.createplant.control.*;
import net.createplant.control.ControlLoop.*;
import net.createplant.registry.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreatePlant.MOD_ID)
@PrefixGameTestTemplate(false)
public class InstrumentationGameTests {
    private static final BlockPos TANK=new BlockPos(1,2,3),VALVE=new BlockPos(3,2,3),PANEL=new BlockPos(5,2,3);

    @GameTest(template="test_petrochemical")
    public static void controlLoopOpensTheRightWayAndDampsEachStep(GameTestHelper h) {
        h.assertTrue(new ControlLoop().target(Mode.LEVEL,Action.REVERSE,20,50)>0 && new ControlLoop().target(Mode.LEVEL,Action.REVERSE,80,50)==0,"REVERSE opens below the setpoint only");
        h.assertTrue(new ControlLoop().target(Mode.LEVEL,Action.DIRECT,80,50)>0 && new ControlLoop().target(Mode.LEVEL,Action.DIRECT,20,50)==0,"DIRECT opens above the setpoint only");
        h.assertTrue(ControlLoop.damp(0,1)==ControlLoop.DAMPING && ControlLoop.damp(1,0)==1-ControlLoop.DAMPING && ControlLoop.damp(0.5f,0.52f)==0.52f && ControlLoop.DAMPING==0.05f,"A step moves the opening by at most 0.05");
        h.assertTrue(ControlLoop.resolve(Mode.LEVEL,Action.AUTO,true)==Action.REVERSE && ControlLoop.resolve(Mode.LEVEL,Action.AUTO,false)==Action.DIRECT
            && ControlLoop.resolve(Mode.TEMP,Action.AUTO,true)==Action.DIRECT && ControlLoop.resolve(Mode.PRESS,Action.REVERSE,false)==Action.REVERSE,"AUTO follows the valve's place in the line");
        var loop=new ControlLoop();Status status=Status.STABLE;
        for (int i=0;i<ControlLoop.ALARM_TICKS/ControlLoop.PERIOD;i++) status=loop.status(Mode.LEVEL,90,50,1,1);
        h.assertTrue(status==Status.ALARM,"A deviation beyond a quarter of the span for 200 ticks raises the alarm");
        h.setBlock(TANK,Blocks.STONE);
        h.assertTrue(ProcessMeasurement.master(h.getLevel(),h.absolutePos(TANK))==null,"Stone is not a measurable machine");
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=300)
    public static void aPipeAtHalfOpeningPassesAtMostSixtyFourMillibucketsPerTick(GameTestHelper h) {
        BlockPos source=new BlockPos(1,2,3),target=new BlockPos(6,2,3),valve=new BlockPos(4,2,3);
        h.setBlock(source,AllBlocks.FLUID_TANK.getDefaultState());h.setBlock(target,AllBlocks.FLUID_TANK.getDefaultState());
        h.setBlock(new BlockPos(2,2,3),AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
        for (int x:new int[]{3,5}) {var state=AllBlocks.FLUID_PIPE.get().defaultBlockState();for (var d:Direction.values()) state=state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d),d.getAxis()==Direction.Axis.X);h.setBlock(new BlockPos(x,2,3),state);}
        h.setBlock(valve,CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        h.setBlock(new BlockPos(2,2,4),AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        var motor=new BlockPos(1,2,4);h.setBlock(motor,AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
        var input=((FluidTankBlockEntity)h.getBlockEntity(source)).getTankInventory();var output=((FluidTankBlockEntity)h.getBlockEntity(target)).getTankInventory();
        input.fill(new FluidStack(Fluids.WATER,6000),EXECUTE);
        var smart=(SmartControlPipeBlockEntity)h.getBlockEntity(valve);smart.setSetting(50);
        h.runAfterDelay(5,()->((CreativeMotorBlockEntity)h.getBlockEntity(motor)).generatedSpeed.setValue(256));
        int[] previous={0},largest={0};
        h.onEachTick(()->{int moved=output.getFluidAmount()-previous[0];previous[0]=output.getFluidAmount();largest[0]=Math.max(largest[0],moved);
            h.assertTrue(moved<=64,"Half open lets at most 64 mB/t through: "+moved);if (h.getTick()>=4) h.assertTrue(smart.effectiveLimit()==64,"Opening 0.5 limits to 64 mB/t");});
        h.runAfterDelay(200,()->{h.assertTrue(output.getFluidAmount()>=500 && largest[0]>0,"The throttled line still flows: "+output.getFluidAmount());h.succeed();});
    }

    private static FluidTankBlockEntity tank(GameTestHelper h,int eighths) {
        h.setBlock(TANK,AllBlocks.FLUID_TANK.getDefaultState());
        var tank=(FluidTankBlockEntity)h.getBlockEntity(TANK);
        tank.getTankInventory().setFluid(new FluidStack(Fluids.WATER,tank.getTankInventory().getCapacity()*eighths/8));
        return tank;
    }

    @GameTest(template="test_petrochemical",timeoutTicks=300)
    public static void aLocalLevelValveClosesAboveTheSetpointAndOpensBelowIt(GameTestHelper h) {
        var tank=tank(h,6);
        h.setBlock(VALVE,CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        var valve=(SmartControlPipeBlockEntity)h.getBlockEntity(VALVE);
        h.assertTrue(ControlLinking.linkLocal(valve,h.absolutePos(TANK)) && valve.link()==SmartControlPipeBlockEntity.Link.LOCAL && valve.master().equals(h.absolutePos(TANK)),"The valve links to the tank alone");
        h.runAfterDelay(80,()->{
            h.assertTrue(valve.opening()==0 && valve.effectiveLimit()==0,"A supply valve is closed while the tank is above its 50% setpoint: "+valve.opening());
            tank.getTankInventory().setFluid(new FluidStack(Fluids.WATER,tank.getTankInventory().getCapacity()/8));
        });
        h.runAfterDelay(200,()->{h.assertTrue(valve.opening()>0.5f,"It opens once the tank is below the setpoint: "+valve.opening());h.succeed();});
    }

    private static InstrumentPanelBlockEntity remote(GameTestHelper h,SmartControlPipeBlockEntity valve) {
        h.setBlock(PANEL,CEHeating.INSTRUMENT_PANEL.get().defaultBlockState());
        var panel=(InstrumentPanelBlockEntity)h.getBlockEntity(PANEL);
        h.assertTrue(ControlLinking.linkRemote(valve,panel,h.absolutePos(TANK)),"The pair links over the tank");
        return panel;
    }

    @GameTest(template="test_petrochemical",timeoutTicks=300)
    public static void aRemoteLoopFailsSafeWhenItsMachineIsRemoved(GameTestHelper h) {
        tank(h,1);
        h.setBlock(VALVE,CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        var valve=(SmartControlPipeBlockEntity)h.getBlockEntity(VALVE);
        var panel=remote(h,valve);
        h.runAfterDelay(60,()->{
            h.assertTrue(valve.opening()>0 && panel.status()!=Status.LINK_BROKEN && !panel.status().alarming(),"Below its setpoint the panel opens the valve: "+valve.opening()+" "+panel.status());
            h.setBlock(TANK,Blocks.AIR);
        });
        h.runAfterDelay(75,()->{
            var at=h.absolutePos(PANEL);
            h.assertTrue(valve.opening()==0 && valve.status()==Status.LINK_BROKEN,"The valve closes at once: "+valve.opening());
            h.assertTrue(panel.status()==Status.LINK_BROKEN,"The panel reports the broken link");
            h.assertTrue(h.getLevel().getBlockState(at).getSignal(h.getLevel(),at,Direction.NORTH)==15,"The panel emits redstone 15");
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void linksSurviveAReloadAndRelinkingAPanelReleasesItsOldValve(GameTestHelper h) {
        tank(h,4);
        h.setBlock(VALVE,CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        var valve=(SmartControlPipeBlockEntity)h.getBlockEntity(VALVE);
        var panel=remote(h,valve);panel.setSetting(30);
        var access=h.getLevel().registryAccess();
        var valveTag=valve.saveWithoutMetadata(access);
        var panelTag=panel.saveWithoutMetadata(access);
        valve.unlink();panel.unlink();
        h.assertTrue(valve.link()==SmartControlPipeBlockEntity.Link.UNLINKED && panel.valvePos()==null,"Unlinking clears both ends");
        valve.loadWithComponents(valveTag,access);panel.loadWithComponents(panelTag,access);
        h.assertTrue(valve.link()==SmartControlPipeBlockEntity.Link.REMOTE && valve.panel().equals(h.absolutePos(PANEL)) && valve.master().equals(h.absolutePos(TANK)),"The valve keeps its panel and machine");
        h.assertTrue(panel.valvePos().equals(h.absolutePos(VALVE)) && panel.master().equals(h.absolutePos(TANK)) && panel.setting()==30 && panel.mode()==Mode.LEVEL,"The panel keeps its valve, machine and setpoint");
        var other=new BlockPos(3,2,5);
        h.setBlock(other,CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        var second=(SmartControlPipeBlockEntity)h.getBlockEntity(other);
        h.assertTrue(ControlLinking.linkRemote(second,panel,h.absolutePos(TANK)) && valve.link()==SmartControlPipeBlockEntity.Link.UNLINKED && panel.valvePos().equals(h.absolutePos(other)),"Pairing the panel with a second valve releases the first");
        h.succeed();
    }

    @GameTest(template="test_petrochemical")
    public static void aRatioReadsTheFractionOfOneFluidInAMixedVessel(GameTestHelper h) {
        var at=new BlockPos(2,2,2);
        h.setBlock(at,CETransport.LIDDED_VESSEL.get());
        var port=h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,h.absolutePos(at),Direction.DOWN);
        h.assertTrue(port.fill(new FluidStack(CEFluids.AIR_GAS.get(),4000),EXECUTE)==4000,"The vessel takes the air");
        var measured=ProcessMeasurement.of(h.getLevel(),h.absolutePos(at));
        h.assertTrue(measured!=null,"A vessel is measurable");
        float nitrogen=measured.getFluidCompositionRatio(CEFluids.NITROGEN_GAS.get()),oxygen=measured.getFluidCompositionRatio(CEFluids.OXYGEN_GAS.get());
        h.assertTrue(Math.abs(nitrogen-0.78f)<0.01f && Math.abs(oxygen-0.21f)<0.01f && measured.getFluidCompositionRatio(Fluids.WATER)==0,"Air reads 78% nitrogen and 21% oxygen: "+nitrogen+" / "+oxygen);
        h.assertTrue(measured.getFillLevelRatio()>0 && measured.getFillLevelRatio()<=1,"The vessel reports a fill level: "+measured.getFillLevelRatio());
        h.succeed();
    }

    @GameTest(template="test_petrochemical")
    public static void panelFacesStandUprightOnTheirBackSideAndMapEveryZone(GameTestHelper h) {
        for (var attach:InstrumentPanelBlock.Attach.values()) for (var facing:Direction.Plane.HORIZONTAL) {
            var state=CEHeating.INSTRUMENT_PANEL.get().defaultBlockState().setValue(InstrumentPanelBlock.ATTACH,attach).setValue(InstrumentPanelBlock.FACING,facing);
            double depth=(attach==InstrumentPanelBlock.Attach.WALL ? InstrumentPanelBlock.PLATE : InstrumentPanelBlock.CABINET)/16.0;
            var shape=state.getShape(h.getLevel(),BlockPos.ZERO);
            var axis=facing.getAxis();var back=facing.getOpposite();
            boolean behind=back.getAxisDirection()==Direction.AxisDirection.POSITIVE;
            h.assertTrue(Math.abs(shape.min(axis)-(behind ? 1-depth : 0))<1e-6 && Math.abs(shape.max(axis)-(behind ? 1 : depth))<1e-6,attach+" "+facing+" lies on its back side, "+depth+" deep");
            h.assertTrue(shape.min(Direction.Axis.Y)==0 && shape.max(Direction.Axis.Y)==1,attach+" "+facing+" is a full-height box");
            for (var zone:InstrumentPanelBlock.Zone.values()) {
                var at=InstrumentPanelBlock.local(state,zone.x,zone.y);
                var pixel=InstrumentPanelBlock.face(state,at);
                h.assertTrue(Math.abs(pixel[0]-zone.x)<1e-4 && Math.abs(pixel[1]-zone.y)<1e-4 && InstrumentPanelBlock.zone(state,at)==zone,attach+" "+facing+" maps "+zone+" to "+pixel[0]+","+pixel[1]);
                h.assertTrue(InstrumentPanelBlock.zone(state,at.add(back.getStepX()*.1,0,back.getStepZ()*.1))==null,attach+" "+facing+" ignores hits behind the face plane");
            }
            var left=InstrumentPanelBlock.local(state,0,8);var right=InstrumentPanelBlock.local(state,16,8);
            var toRight=InstrumentPanelBlock.right(state);
            h.assertTrue(Math.abs((right.x-left.x)*toRight.getStepX()+(right.z-left.z)*toRight.getStepZ()-1)<1e-6,attach+" "+facing+" counts x from the viewer's left");
        }
        h.succeed();
    }
}
