package net.createkombinat.gametest;

import java.util.function.Consumer;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.createkombinat.CreateKombinat;
import net.createkombinat.api.capability.ChemiCreateCapabilities;
import net.createkombinat.api.event.NetworkOverpressureEvent;
import net.createkombinat.api.event.VesselBurstEvent;
import net.createkombinat.block.entity.SmartControlPipeBlockEntity;
import net.createkombinat.chemistry.Moles;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CEHeating;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.TankGrade;
import net.createkombinat.transport.ContainmentWear;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public final class PressureNetworkGameTests {
    private static final BlockPos A=new BlockPos(1,2,3),VALVE=new BlockPos(4,2,3),B=new BlockPos(6,2,3),AT=new BlockPos(3,2,3);

    /** Two plain tanks joined by pipes and a smart control valve; A holds 12000 mB of nitrogen (1.5 atm), B 1500 mB (0.19 atm). */
    private static void line(GameTestHelper h) {
        h.setBlock(A,AllBlocks.FLUID_TANK.get());h.setBlock(B,AllBlocks.FLUID_TANK.get());
        for(int x:new int[]{2,3,5}) {
            var state=AllBlocks.FLUID_PIPE.get().defaultBlockState();
            for(var d:Direction.values())state=state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d),d.getAxis()==Direction.Axis.X);
            h.setBlock(new BlockPos(x,2,3),state);
        }
        h.setBlock(VALVE,CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        tank(h,A).getTankInventory().fill(new FluidStack(CEFluids.NITROGEN_GAS.get(),12000),EXECUTE);
        tank(h,B).getTankInventory().fill(new FluidStack(CEFluids.NITROGEN_GAS.get(),1500),EXECUTE);
    }
    private static FluidTankBlockEntity tank(GameTestHelper h,BlockPos at) { return (FluidTankBlockEntity)h.getBlockEntity(at); }
    private static int amount(GameTestHelper h,BlockPos at) { return tank(h,at).getTankInventory().getFluidAmount(); }
    private static double pressure(GameTestHelper h,BlockPos at) { return h.getLevel().getCapability(ChemiCreateCapabilities.PRESSURE_FLUID_NODE,h.absolutePos(at),null).getPressurePa(); }

    @GameTest(template="test_petrochemical",timeoutTicks=400)
    public static void gasTanksJoinedByAnOpenValveEqualiseAndKeepTheirMoles(GameTestHelper h) {
        line(h);
        double high=pressure(h,A),low=pressure(h,B);
        h.assertTrue(high>7*low,"A starts at several times the pressure of B: "+high+" "+low);
        h.runAfterDelay(300,()->{
            double a=pressure(h,A),b=pressure(h,B);
            h.assertTrue(Math.abs(a-b)<0.02*(a+b)/2,"The open valve equalises the two tanks: "+a+" "+b);
            h.assertTrue(Math.abs(amount(h,A)+amount(h,B)-13500)<=1,"The moles are conserved within 1 mB: "+(amount(h,A)+amount(h,B)));
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void aClosedValveMovesNothing(GameTestHelper h) {
        line(h);
        ((SmartControlPipeBlockEntity)h.getBlockEntity(VALVE)).setTargetOpening(0);
        h.runAfterDelay(100,()->{
            h.assertTrue(amount(h,A)==12000 && amount(h,B)==1500,"A valve at 0 % keeps the gas where it is: "+amount(h,A)+" "+amount(h,B));
            h.succeed();
        });
    }

    /** A tank filled to its rated pressure with nitrogen, then sealed and heated to 400 K: the gas pressure rises past the rating by itself. */
    private static net.createkombinat.block.entity.StirredTankBlockEntity hotFullTank(GameTestHelper h) {
        h.setBlock(AT,net.createkombinat.registry.CETransport.COVERED_STIRRED_TANK.get());
        var be=(net.createkombinat.block.entity.StirredTankBlockEntity)h.getBlockEntity(AT);
        heatToOverpressure(h,be);
        return be;
    }

    private static void heatToOverpressure(GameTestHelper h,net.createkombinat.block.entity.StirredTankBlockEntity be) {
        var inventory=(net.createkombinat.thermal.GradeFluidTank)be.getTankInventory();
        var gas=new FluidStack(CEFluids.NITROGEN_GAS.get(),inventory.gasCapacity());
        h.assertTrue(inventory.fill(gas,EXECUTE)==gas.getAmount(),"The tank takes its full gas load");
        var hot=inventory.getFluid().copy();FluidState.setKelvin(hot,400);inventory.setFluid(hot);
        h.assertTrue(inventory.pressure()>net.createkombinat.thermal.VesselNode.VESSEL_RATING_PA,"Heating the sealed gas raises it above the rating: "+inventory.pressure());
    }

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void aHeatedFullGasTankPostsTheOverpressureEventAndWears(GameTestHelper h) {
        var be=hotFullTank(h);var pos=h.absolutePos(AT);
        int[] events={0};
        Consumer<NetworkOverpressureEvent> listener=event->{ if(event.getPos().equals(pos))events[0]++; };
        NeoForge.EVENT_BUS.addListener(listener);
        h.runAfterDelay(40,()->{
            NeoForge.EVENT_BUS.unregister(listener);
            var wear=BlockEntityBehaviour.get(be,ContainmentWear.TYPE);
            h.assertTrue(events[0]>0,"The tank above its rating posts NetworkOverpressureEvent");
            h.assertTrue(wear.wear()>0,"and wears: "+wear.wear()+" "+wear.reason());
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void aListenerThatCancelsTheOverpressureEventPreventsTheWear(GameTestHelper h) {
        var be=hotFullTank(h);var pos=h.absolutePos(AT);
        int[] events={0};
        boolean[] cancel={false};
        Consumer<NetworkOverpressureEvent> listener=event->{ if(event.getPos().equals(pos)) {events[0]++;event.setCanceled(cancel[0]);} };
        NeoForge.EVENT_BUS.addListener(listener);
        h.runAfterDelay(40,()->{
            var wear=BlockEntityBehaviour.get(be,ContainmentWear.TYPE);
            h.assertTrue(events[0]>0 && wear.wear()>0 && wear.reason().equals("pressure"),"Without a cancel the overheated tank wears for the pressure: "+events[0]+" "+wear.wear());
            be.getTankInventory().setFluid(FluidStack.EMPTY);
            int prior=wear.wear();
            for(int i=0;i<400;i++)wear.tick();
            cancel[0]=true;events[0]=0;
            heatToOverpressure(h,be);
            h.runAfterDelay(40,()->{
                NeoForge.EVENT_BUS.unregister(listener);
                h.assertTrue(events[0]>0 && wear.wear()==prior,"A cancelled event takes no wear: "+events[0]+" "+wear.wear());
                h.succeed();
            });
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=400)
    public static void aBurstingTankPostsTheVesselBurstEventWithItsContents(GameTestHelper h) {
        var be=hotFullTank(h);var pos=h.absolutePos(AT);
        double expected=Moles.gas(be.getTankInventory().getFluidAmount());
        double[] released={-1};
        Consumer<VesselBurstEvent> listener=event->{ if(event.getPos().equals(pos))released[0]=event.getReleased().totalMoles(); };
        NeoForge.EVENT_BUS.addListener(listener);
        h.runAfterDelay(2,()->{
            var wear=BlockEntityBehaviour.get(be,ContainmentWear.TYPE);
            for(int i=0;i<1300 && h.getBlockState(AT).is(net.createkombinat.registry.CETransport.COVERED_STIRRED_TANK.get());i++)wear.tick();
            NeoForge.EVENT_BUS.unregister(listener);
            h.assertTrue(h.getBlockState(AT).isAir(),"The overpressured tank bursts");
            h.assertTrue(Math.abs(released[0]-expected)<=Moles.gas(1),"VesselBurstEvent carries the released gas: "+released[0]+" of "+expected);
            h.succeed();
        });
    }
}
