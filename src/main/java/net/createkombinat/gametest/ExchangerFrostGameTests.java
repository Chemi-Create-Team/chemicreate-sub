package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.*;
import net.createkombinat.block.entity.ReactorMachineBlockEntity;
import net.createkombinat.registry.*;
import net.createkombinat.thermal.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class ExchangerFrostGameTests {
    private static final double P=101325;

    private static ReactorMachineBlockEntity exchanger(GameTestHelper h,int lane) {
        return ThermalControlGameTests.exchanger(h.getLevel(),h.absolutePos(new BlockPos(1,2,1+lane*3)),Direction.EAST,lane==0 ? 12 : 3,ExchangerStructure.Kind.SHELL);
    }

    private static FluidStack stream(net.minecraft.world.level.material.Fluid fluid,double kelvin,int amount) {
        return FluidState.with(new FluidStack(fluid,amount),kelvin,P);
    }

    /** Feeds warm air (with impurities, if any) against cold nitrogen for 5 ticks per round; returns the cold air outlet stack. */
    private static FluidStack run(ReactorMachineBlockEntity be,AirImpurities.Content impurities,double coldKelvin,int rounds) {
        FluidStack out=FluidStack.EMPTY;
        for(int i=0;i<rounds;i++) {
            ThermalControlGameTests.tube(be,0).fill(AirImpurities.with(stream(CEFluids.AIR_GAS.get(),300,100),impurities),EXECUTE);
            ThermalControlGameTests.shell(be,1).fill(stream(CEFluids.NITROGEN_GAS.get(),coldKelvin,1000),EXECUTE);
            for(int t=0;t<5;t++)be.thermal().tick();
            var drained=be.thermal().tank(1).drain(100000,EXECUTE);
            if(!drained.isEmpty())out=drained;
            be.thermal().tank(3).drain(100000,EXECUTE);
        }
        return out;
    }

    @GameTest(template="test_fractionation")
    public static void ambientAirCooledByColdNitrogenFrostsTheExchangerAndLeavesDry(GameTestHelper h) {
        var be=exchanger(h,0);
        var out=run(be,AirImpurities.AMBIENT,80,3);
        var left=AirImpurities.of(out);
        h.assertTrue(be.thermal().frost()>0,"Frost forms: "+be.thermal().frost());
        h.assertTrue(!out.isEmpty() && FluidState.kelvin(out)<130,"The air is cold: "+FluidState.kelvin(out));
        h.assertTrue(left.co2Ppm()==0,"CO2 is gone: "+left);
        h.assertTrue(left.waterPpm()<=AirImpurities.saturationWaterPpm(FluidState.kelvin(out),P),"Water at most saturated: "+left);
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void dryAirNeverFrosts(GameTestHelper h) {
        var be=exchanger(h,0);
        run(be,AirImpurities.NONE,80,3);
        h.assertTrue(be.thermal().frost()==0,"No frost: "+be.thermal().frost());
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void aFrozenExchangerMovesNothingAndWarmFlowDerimesIt(GameTestHelper h) {
        var be=exchanger(h,0);
        be.thermal().setFrost(ThermalEquipment.FROST_LIMIT);
        var out=run(be,AirImpurities.AMBIENT,80,2);
        h.assertTrue(out.isEmpty() && be.thermal().coldFlow()==0 && be.thermal().hotFlow()==0,"Nothing moves");
        h.assertTrue(be.status().equals("frozen"),"Reports frozen: "+be.status());
        var warm=exchanger(h,1);
        warm.thermal().setFrost(50);
        ThermalControlGameTests.tube(warm,0).fill(stream(CEFluids.AIR_GAS.get(),300,1000),EXECUTE);
        ThermalControlGameTests.shell(warm,1).fill(stream(CEFluids.NITROGEN_GAS.get(),310,1000),EXECUTE);
        for(int t=0;t<20;t++)warm.thermal().tick();
        h.assertTrue(warm.thermal().frost()<50,"Frost melts: "+warm.thermal().frost());
        h.succeed();
    }
}
