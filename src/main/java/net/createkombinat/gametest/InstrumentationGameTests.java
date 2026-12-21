package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.InstrumentPanelBlock;
import net.createkombinat.block.entity.*;
import net.createkombinat.control.*;
import net.createkombinat.control.ControlLoop.*;
import net.createkombinat.registry.*;
import net.minecraft.util.Mth;
import net.minecraft.core.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class InstrumentationGameTests {
    private static final BlockPos TANK=new BlockPos(1,2,3),VALVE=new BlockPos(3,2,3),PANEL=new BlockPos(5,2,3);

    @GameTest(template="test_petrochemical")
    public static void aLevelLoopFillsWithoutOvershootAndHoldsWhenTheDrawChanges(GameTestHelper h) {
        for (int capacity : new int[]{8000,72000}) {
            var loop=new ControlLoop();float v=0,o=1,peak=0,after=0;
            for (int t=0;t<4000;t++) {
                if (t%ControlLoop.PERIOD==0) o=ControlLoop.damp(o,loop.target(Mode.LEVEL,Action.REVERSE,v/capacity*100,50,capacity));
                v=Mth.clamp(v+128*o-(t<2000 ? 20 : 60),0,capacity);
                if (t<2000) peak=Math.max(peak,v/capacity*100); else if (t>=3500) after=Math.max(after,Math.abs(v/capacity*100-50));
            }
            h.assertTrue(peak<52,capacity+" mB tank overshoots to "+peak+" %");
            h.assertTrue(after<1,capacity+" mB tank is still "+after+" % off 500 ticks after the draw tripled");
        }
        h.succeed();
    }

    @GameTest(template="test_petrochemical")
    public static void controlLoopOpensTheRightWayAndDampsEachStep(GameTestHelper h) {
        h.assertTrue(new ControlLoop().target(Mode.LEVEL,Action.REVERSE,20,50)>0 && new ControlLoop().target(Mode.LEVEL,Action.REVERSE,80,50)==0,"REVERSE opens below the setpoint only");
        h.assertTrue(new ControlLoop().target(Mode.LEVEL,Action.DIRECT,80,50)>0 && new ControlLoop().target(Mode.LEVEL,Action.DIRECT,20,50)==0,"DIRECT opens above the setpoint only");
        h.assertTrue(ControlLoop.damp(0,1)==ControlLoop.DAMPING && ControlLoop.damp(1,0)==1-ControlLoop.DAMPING && ControlLoop.damp(0.5f,0.55f)==0.55f && ControlLoop.DAMPING==0.1f && ControlLoop.PERIOD==2,"A step of two ticks moves the opening by at most 0.1, 5 % a tick");
        h.assertTrue(ControlLoop.resolve(Mode.LEVEL,Action.AUTO,true)==Action.REVERSE && ControlLoop.resolve(Mode.LEVEL,Action.AUTO,false)==Action.DIRECT
            && ControlLoop.resolve(Mode.TEMP,Action.AUTO,true)==Action.DIRECT && ControlLoop.resolve(Mode.TEMP,Action.REVERSE,true)==Action.REVERSE,"AUTO follows the valve's place in the line; TEMP heating is explicit");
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
        int[] previous={0},largest={0};float[] gauge={0};
        h.onEachTick(()->{int moved=output.getFluidAmount()-previous[0];previous[0]=output.getFluidAmount();largest[0]=Math.max(largest[0],moved);gauge[0]=Math.max(gauge[0],smart.flowRate());
            h.assertTrue(moved<=64,"Half open lets at most 64 mB/t through: "+moved);if (h.getTick()>=4) h.assertTrue(smart.effectiveLimit()==64,"Opening 0.5 limits to 64 mB/t");});
        h.runAfterDelay(200,()->{h.assertTrue(output.getFluidAmount()>=500 && largest[0]>0,"The throttled line still flows: "+output.getFluidAmount());
            h.assertTrue(gauge[0]>0.3f && gauge[0]<=0.51f,"The flow gauge reads the flow through the half-open valve: "+gauge[0]);h.succeed();});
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

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void aRatioFollowerPassesItsShareOfTheLeadersFlow(GameTestHelper h) {
        // The loop alone: a line whose pressure passes only 70 % of what the opening would, asked for a fifth of the full flow.
        var loop=new ControlLoop();float o=0,flow=0;
        for (int i=0;i<80;i++) { o=ControlLoop.damp(o,loop.follow(0.2f,flow));flow=0.7f*o; }
        h.assertTrue(Math.abs(flow-0.2f)<0.005f,"The trim makes up what the line's pressure takes off: "+flow);
        var lead=new BlockPos(3,2,1);
        h.setBlock(VALVE,CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        h.setBlock(lead,CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        var valve=(SmartControlPipeBlockEntity)h.getBlockEntity(VALVE);
        h.assertTrue(!ControlLinking.linkLocal(valve,h.absolutePos(VALVE)),"A valve cannot follow itself");
        h.assertTrue(ControlLinking.linkLocal(valve,h.absolutePos(lead)) && valve.link()==SmartControlPipeBlockEntity.Link.LOCAL && valve.leader()==h.getBlockEntity(lead),"Linked to another valve, it follows that one");
        h.runAfterDelay(60,()->{
            h.assertTrue(valve.opening()==0 && valve.status()!=Status.LINK_BROKEN,"With nothing through its leader it closes: "+valve.opening()+" "+valve.status());
            h.setBlock(lead,net.minecraft.world.level.block.Blocks.AIR);
        });
        h.runAfterDelay(80,()->{ h.assertTrue(valve.status()==Status.LINK_BROKEN,"A broken leader fails it safe: "+valve.status());h.succeed(); });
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
        h.setBlock(at,CETransport.COVERED_STIRRED_TANK.get());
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
            h.assertTrue(java.util.Arrays.equals(InstrumentPanelBlock.Zone.values(),new InstrumentPanelBlock.Zone[]{InstrumentPanelBlock.Zone.METER,InstrumentPanelBlock.Zone.AUTO,InstrumentPanelBlock.Zone.LAMP}),"The face has a meter, the AUTO toggle and the lamp only");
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

    @GameTest(template="test_petrochemical")
    public static void aWrenchCyclesThePanelModeThroughTempCoolingAndHeating(GameTestHelper h) {
        h.setBlock(PANEL,CEHeating.INSTRUMENT_PANEL.get().defaultBlockState());
        var panel=(InstrumentPanelBlockEntity)h.getBlockEntity(PANEL);
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND,AllItems.WRENCH.asStack());
        var at=h.absolutePos(PANEL);
        var state=h.getLevel().getBlockState(at);
        var use=new UseOnContext(player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(at),Direction.UP,at,false));
        Mode[] modes={Mode.RATIO,Mode.TEMP,Mode.TEMP,Mode.PRESS,Mode.LEVEL};
        Action[] actions={Action.AUTO,Action.DIRECT,Action.REVERSE,Action.AUTO,Action.AUTO};
        h.assertTrue(panel.mode()==Mode.LEVEL && panel.action()==Action.AUTO,"A panel starts on LEVEL");
        for (int i=0;i<modes.length;i++) {
            h.assertTrue(((InstrumentPanelBlock)state.getBlock()).onWrenched(state,use).consumesAction(),"A plain wrench click is used");
            h.assertTrue(panel.mode()==modes[i] && panel.action()==actions[i],"Wrench click "+(i+1)+" gives "+panel.mode()+" "+panel.action());
            if (i==1) h.assertTrue(new ControlLoop().target(Mode.TEMP,ControlLoop.resolve(Mode.TEMP,panel.action(),true),80,25)>0 && new ControlLoop().target(Mode.TEMP,ControlLoop.resolve(Mode.TEMP,panel.action(),true),10,25)==0,"Cooling opens above the setpoint only");
            if (i==2) h.assertTrue(new ControlLoop().target(Mode.TEMP,ControlLoop.resolve(Mode.TEMP,panel.action(),true),10,25)>0 && new ControlLoop().target(Mode.TEMP,ControlLoop.resolve(Mode.TEMP,panel.action(),true),80,25)==0,"Heating opens below the setpoint only");
        }
        h.assertTrue(ControlText.label(Mode.TEMP,Action.DIRECT).equals("TEMP-C") && ControlText.label(Mode.TEMP,Action.REVERSE).equals("TEMP-H") && ControlText.label(Mode.PRESS,Action.AUTO).equals("PRESS"),"The dial label names the mode");
        var tag=panel.saveWithoutMetadata(h.getLevel().registryAccess());
        panel.cycleMode(player);panel.cycleMode(player);panel.cycleMode(player);
        panel.loadWithComponents(tag,h.getLevel().registryAccess());
        h.assertTrue(panel.mode()==Mode.LEVEL && panel.action()==Action.AUTO,"The mode is saved");
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void placingAHeldPanelLinksTheSelectedValveAndMachine(GameTestHelper h) {
        tank(h,4);
        h.setBlock(VALVE,CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        h.setBlock(PANEL.below(),Blocks.STONE);
        var valve=(SmartControlPipeBlockEntity)h.getBlockEntity(VALVE);
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        var stack=new ItemStack(CEHeating.INSTRUMENT_PANEL.asItem());
        player.setItemInHand(InteractionHand.MAIN_HAND,stack);
        for (var clicked:new BlockPos[]{VALVE,TANK}) {
            var event=new PlayerInteractEvent.RightClickBlock(player,InteractionHand.MAIN_HAND,h.absolutePos(clicked),new BlockHitResult(Vec3.atCenterOf(h.absolutePos(clicked)),Direction.UP,h.absolutePos(clicked),false));
            ControlPairing.click(event);
            h.assertTrue(event.isCanceled(),"A click on the "+(clicked==VALVE ? "valve" : "machine")+" selects instead of placing");
        }
        var selection=ControlPairing.read(stack);
        h.assertTrue(selection!=null && selection.valve().equals(h.absolutePos(VALVE)) && selection.master().equals(h.absolutePos(TANK)),"The stack holds the valve and the machine");
        ControlPairing.select(player,stack,h.absolutePos(VALVE),true);
        h.assertTrue(ControlPairing.read(stack).valve()==null && ControlPairing.read(stack).master().equals(h.absolutePos(TANK)),"Clicking the valve again deselects it");
        ControlPairing.select(player,stack,h.absolutePos(VALVE),true);
        var floor=h.absolutePos(PANEL.below());
        var result=stack.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(floor).add(0,.5,0),Direction.UP,floor,false)));
        h.assertTrue(result.consumesAction() && h.getBlockState(PANEL).is(CEHeating.INSTRUMENT_PANEL.get()),"The panel is placed");
        var panel=(InstrumentPanelBlockEntity)h.getBlockEntity(PANEL);
        h.assertTrue(valve.link()==SmartControlPipeBlockEntity.Link.REMOTE && valve.panel().equals(h.absolutePos(PANEL)) && valve.master().equals(h.absolutePos(TANK)),"The valve is linked remote to the panel and the machine");
        h.assertTrue(panel.valvePos().equals(h.absolutePos(VALVE)) && panel.master().equals(h.absolutePos(TANK)),"The panel knows the valve and the machine");
        h.assertTrue(ControlPairing.read(stack)==null && !stack.has(net.minecraft.core.component.DataComponents.CUSTOM_DATA),"The selection is cleared");
        var far=new ControlPairing.Selection(h.getLevel().dimension().location(),h.absolutePos(VALVE).offset(ControlPairing.RANGE+1,0,0),h.absolutePos(TANK));
        panel.unlink();valve.unlink();
        ControlPairing.placed(h.getLevel(),h.absolutePos(PANEL),far,player,true);
        h.assertTrue(panel.valvePos()==null && valve.link()==SmartControlPipeBlockEntity.Link.UNLINKED,"A valve out of range is not linked");
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void placingAHeldPipeLinksItLocallyToTheSelectedMachine(GameTestHelper h) {
        tank(h,4);
        var at=new BlockPos(3,2,5);
        h.setBlock(at.below(),Blocks.STONE);
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        var stack=new ItemStack(CEHeating.SMART_PIPE.asItem());
        player.setItemInHand(InteractionHand.MAIN_HAND,stack);
        h.assertTrue(!ControlPairing.selects(h.getLevel(),h.absolutePos(at.below()),false) && ControlPairing.selects(h.getLevel(),h.absolutePos(TANK),false),"Only a machine is selected by a pipe in hand");
        ControlPairing.select(player,stack,h.absolutePos(TANK),false);
        var floor=h.absolutePos(at.below());
        var result=stack.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(floor).add(0,.5,0),Direction.UP,floor,false)));
        h.assertTrue(!result.consumesAction() && h.getBlockState(at).isAir() && stack.getCount()==1,"The vertical valve cannot overlap the floor");
        h.assertTrue(ControlPairing.read(stack)!=null && ControlPairing.read(stack).master().equals(h.absolutePos(TANK)),"Rejected placement preserves the selected machine");
        h.setBlock(at.below(),Blocks.AIR);
        h.setBlock(at.above(),Blocks.STONE);
        var ceiling=h.absolutePos(at.above());
        result=stack.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(ceiling).add(0,-.5,0),Direction.DOWN,ceiling,false)));
        h.assertTrue(result.consumesAction() && h.getBlockState(at).is(CEHeating.SMART_PIPE.get()) && h.getBlockState(at).getValue(BlockStateProperties.AXIS)==Direction.Axis.Y,"The vertical valve fits with clearance below");
        var valve=(SmartControlPipeBlockEntity)h.getBlockEntity(at);
        h.assertTrue(valve.link()==SmartControlPipeBlockEntity.Link.LOCAL && valve.master().equals(h.absolutePos(TANK)),"The placed pipe controls the machine alone");
        var wrench=new UseOnContext(player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(h.absolutePos(at)),Direction.UP,h.absolutePos(at),false));
        var state=h.getBlockState(at);
        ((net.createkombinat.block.SmartControlPipeBlock)state.getBlock()).onWrenched(state,wrench);
        h.assertTrue(valve.mode()==Mode.RATIO,"A wrench click toggles LEVEL and RATIO");
        h.succeed();
    }
}
