package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.thermal.AirImpurities;
import net.createkombinat.thermal.FluidThermal;
import net.createkombinat.thermal.ThermalFluidTank;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public final class AirImpuritiesGameTests {
    @GameTest(template="test_fractionation")
    public static void wetAndDryAirMixToTheWeightedAverage(GameTestHelper h) {
        var wet=AirImpurities.with(new FluidStack(CEFluids.AIR_GAS.get(),1000),AirImpurities.AMBIENT);
        var dry=new FluidStack(CEFluids.AIR_GAS.get(),1000);
        h.assertTrue(FluidThermal.mixable(wet,dry)&&FluidThermal.sameStream(wet,dry),"Wet and dry air are one stream");
        var tank=new ThermalFluidTank(10000,f -> {});
        h.assertTrue(tank.fill(wet,EXECUTE)>0&&tank.fill(dry,EXECUTE)>0,"Both fill the same tank");
        var mixed=AirImpurities.of(tank.getFluid());
        h.assertTrue(Math.abs(mixed.waterPpm()-5750)<=60&&Math.abs(mixed.co2Ppm()-210)<=5,"Weighted average, got "+mixed);
        h.succeed();
    }
    @GameTest(template="test_fractionation")
    public static void saturationFollowsMagnus(GameTestHelper h) {
        int warm=AirImpurities.saturationWaterPpm(303.15,6e5),cold=AirImpurities.saturationWaterPpm(253.15,101325);
        h.assertTrue(Math.abs(warm-7000)<=700,"30 C at 6 bar: "+warm);
        h.assertTrue(Math.abs(cold-1000)<=150,"-20 C at 1 atm: "+cold);
        h.succeed();
    }
    @GameTest(template="test_fractionation")
    public static void withOfDryRoundTrip(GameTestHelper h) {
        var air=new FluidStack(CEFluids.AIR_GAS.get(),500);
        h.assertTrue(AirImpurities.dry(air)&&AirImpurities.of(air).equals(AirImpurities.NONE),"Bare air is dry");
        var wet=AirImpurities.with(air,AirImpurities.AMBIENT);
        h.assertTrue(!AirImpurities.dry(wet)&&AirImpurities.of(wet).equals(AirImpurities.AMBIENT)&&AirImpurities.dry(air),"Copy carries ambient, original untouched");
        h.assertTrue(!AirImpurities.with(wet,AirImpurities.NONE).has(net.createkombinat.registry.CEThermal.AIR_IMPURITIES.get()),"Zero removes the component");
        h.succeed();
    }
}
