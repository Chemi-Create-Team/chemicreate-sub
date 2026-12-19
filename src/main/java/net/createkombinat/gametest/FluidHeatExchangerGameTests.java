package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.*;
import net.createkombinat.block.entity.ReactorMachineBlockEntity;
import net.createkombinat.registry.*;
import net.createkombinat.thermal.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class FluidHeatExchangerGameTests {
    private static final double HOT=363.15, COLD=293.15;

    private static BlockPos at(GameTestHelper h,int lane) { return h.absolutePos(new BlockPos(1,2,1+lane*3)); }

    private static ReactorMachineBlockEntity run(GameTestHelper h,int lane,int length) {
        var level=h.getLevel();
        return ThermalControlGameTests.exchanger(level,at(h,lane),Direction.EAST,length,ExchangerStructure.Kind.SHELL);
    }

    private static FluidStack stack(net.minecraft.world.level.material.Fluid fluid,double kelvin,double pascal) {
        return FluidState.with(new FluidStack(fluid,1000),kelvin,pascal);
    }

    /** One step of the hot tube stream against the cold shell stream in opposing flow; returns the hot outlet, the cold outlet and the mB moved. */
    private static double[] step(ReactorMachineBlockEntity be,FluidStack hot,FluidStack cold) {
        ThermalControlGameTests.tube(be,0).fill(hot,EXECUTE);
        ThermalControlGameTests.shell(be,1).fill(cold,EXECUTE);
        for (int tick=0;tick<5;tick++) be.thermal().tick();
        return new double[] {be.thermal().tank(1).kelvin(),be.thermal().tank(3).kelvin(),be.thermal().coldFlow()};
    }

    private static double effectiveness(double[] out,double hotIn,double coldIn) { return (hotIn-out[0])/(hotIn-coldIn); }

    @GameTest(template="test_fractionation")
    public static void aRunOfTwoToTwelveFormsAndBreakingABlockUnformsIt(GameTestHelper h) {
        var level=h.getLevel();
        for (int length : new int[] {2,12}) {
            var be=run(h,0,length);
            h.assertTrue(be.formed() && be.getBlockState().is(ExchangerStructure.Kind.SHELL.controller()) && be.members().size()==length,length+" fluid heat exchangers form");
            var drops=Block.getDrops(be.getBlockState(),level,be.getBlockPos(),be).stream().map(net.minecraft.world.item.ItemStack::getItem).toList();
            h.assertTrue(drops.contains(CEHeating.FLUID_EXCHANGER.get().asItem()),"The controller drops the fluid heat exchanger");
            for (int index=0;index<length;index++) level.removeBlock(at(h,0).east(index),false);
        }
        for (int length : new int[] {1,13}) {
            for (int index=0;index<length;index++) level.setBlock(at(h,1).east(index),CEHeating.FLUID_EXCHANGER.get().defaultBlockState().setValue(ThermalCasingBlock.FACING,Direction.EAST),3);
            h.assertTrue(!(level.getBlockEntity(at(h,1)) instanceof ReactorMachineBlockEntity formed && formed.formed()),length+" fluid heat exchangers do not form");
            for (int index=0;index<length;index++) level.removeBlock(at(h,1).east(index),false);
        }
        var be=run(h,2,3);
        h.assertTrue(be.formed(),"Three form");
        level.destroyBlock(at(h,2).east(1),false);
        be.validateStructure();
        h.assertTrue(!be.formed(),"Breaking a block unforms the exchanger");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void aLongerExchangerBringsTheOutletsNearerTheIdealAndKeepsTheHeat(GameTestHelper h) {
        var water=Fluids.WATER;
        var hot=stack(water,HOT,FluidState.nominalPascal(water)).copyWithAmount(THIN); var cold=stack(water,COLD,FluidState.nominalPascal(water)).copyWithAmount(THIN);
        var shortRun=run(h,0,2); var shortOut=step(shortRun,hot,cold);
        var longRun=run(h,1,12); var longOut=step(longRun,hot,cold);
        double shortE=effectiveness(shortOut,HOT,COLD), longE=effectiveness(longOut,HOT,COLD);
        h.assertTrue(shortOut[2]==THIN && longOut[2]==THIN,"A step moves the whole stream however long the exchanger is: "+shortOut[2]+" "+longOut[2]);
        h.assertTrue(longE>shortE+.05 && longE<=.9+1e-6 && shortE>0,"The longer exchanger is nearer the ideal: "+shortE+" "+longE);
        double given=HeatContent.heatBetween(hot,HOT,longOut[0]), taken=HeatContent.heatBetween(cold,COLD,longOut[1]);
        h.assertTrue(Math.abs(given-taken)<=.01*given,"The heat is kept: "+given+" "+taken);
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void aGasAgainstWaterMovesFarLessHeatThanWaterAgainstWater(GameTestHelper h) {
        var water=Fluids.WATER;
        var cold=stack(water,COLD,FluidState.nominalPascal(water));
        var waterOut=step(run(h,0,12),stack(water,HOT,FluidState.nominalPascal(water)),cold);
        var nitrogen=CEFluids.NITROGEN_GAS.get();
        var gasStack=stack(nitrogen,HOT,FluidState.nominalPascal(nitrogen));
        var gasOut=step(run(h,1,12),gasStack,cold);
        double waterE=effectiveness(waterOut,HOT,COLD), gasE=effectiveness(gasOut,HOT,COLD);
        // The exchanger's UA limits the heat of either stream, so the gas film shows in the heat moved by the share of the overall coefficients.
        double gasToWater=1/(1/ThermalEquipment.GAS_FILM+1/ThermalEquipment.LIQUID_FILM)/(1/(2/ThermalEquipment.LIQUID_FILM));
        double gasHeat=HeatContent.heatBetween(gasStack.copyWithAmount((int)gasOut[2]),HOT,gasOut[0]), waterHeat=HeatContent.heatBetween(stack(water,HOT,FluidState.nominalPascal(water)).copyWithAmount((int)waterOut[2]),HOT,waterOut[0]);
        h.assertTrue(gasOut[2]>0 && gasHeat<waterHeat*gasToWater,"Gas against water moves far less heat: "+gasHeat+" J against "+waterHeat+" J");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void steamUnderPressureCondensesAtItsOwnBoilingPointAndKeepsBothPressures(GameTestHelper h) {
        var water=Fluids.WATER;
        double bar60=60e5, bar5=5e5;
        // A batch of steam weighs a kilogram against the 1000 mB of cold water one step passes, and the two streams take their own amounts.
        int ratio=net.createkombinat.thermal.Steam.ratio();
        var steam=FluidState.with(new FluidStack(water,ratio),600,bar60);
        var be=run(h,0,2);
        double boiling=FluidState.boilingKelvin(steam,bar60);
        ThermalControlGameTests.tube(be,0).fill(steam,EXECUTE);
        ThermalControlGameTests.shell(be,1).fill(FluidState.with(new FluidStack(water,ratio),COLD,bar5),EXECUTE);
        for (int tick=0;tick<200 && ThermalControlGameTests.tube(be,1).getFluidInTank(0).isEmpty();tick++) be.thermal().tick();
        var condensate=ThermalControlGameTests.tube(be,1).getFluidInTank(0);
        h.assertTrue(boiling>535 && boiling<555,"Water boils near 542 K at 60 bar: "+boiling);
        h.assertTrue(condensate.is(Fluids.WATER) && condensate.getAmount()==1 && FluidState.liquidWater(condensate),"The steam leaves as water, a mB of it for a ratio of mB of steam");
        h.assertTrue(FluidState.kelvin(condensate)<=boiling+.05,"It condenses at or under its saturation temperature at 60 bar: "+FluidState.kelvin(condensate));
        h.assertTrue(Math.abs(FluidState.pascal(condensate)-bar60)<bar60*.01,"The condensate keeps 60 bar: "+FluidState.pascal(condensate));
        var coldOut=ThermalControlGameTests.shell(be,0).getFluidInTank(0);
        h.assertTrue(!coldOut.isEmpty() && Math.abs(FluidState.pascal(coldOut)-bar5)<bar5*.01,"The cold side keeps its own 5 bar: "+(coldOut.isEmpty() ? 0 : FluidState.pascal(coldOut)));
        h.succeed();
    }

    private static final double STEAM=400;
    /** mB per step of a stream whose capacity rate is about the 126 kW/K of a 12-long exchanger's UA, so the transfer units are near one rather than a hundredth. */
    private static final int THIN=8;

    /** One step of {@code hotMb} hot water against {@code coldMb} cold water; returns the hot and cold outlet temperatures. */
    private static double[] flows(ReactorMachineBlockEntity be,int hotMb,int coldMb) {
        var water=Fluids.WATER;
        return step(be,stack(water,HOT,FluidState.nominalPascal(water)).copyWithAmount(hotMb),stack(water,COLD,FluidState.nominalPascal(water)).copyWithAmount(coldMb));
    }

    /** Counterflow ε of the textbook for the capacity-rate ratio {@code ratio} (Cmin/Cmax) at {@code units} transfer units. */
    private static double counterflowEffectiveness(double units,double ratio) {
        if (1-ratio<1e-9) return units/(1+units);
        double decay=Math.exp(-units*(1-ratio));
        return (1-decay)/(1-ratio*decay);
    }

    @GameTest(template="test_fractionation")
    public static void unequalLiquidFlowsGiveTheTextbookCounterflowOutlets(GameTestHelper h) {
        var equal=flows(run(h,0,12),THIN,THIN);
        double base=effectiveness(equal,HOT,COLD), span=HOT-COLD;
        h.assertTrue(base>.05 && base<.85,"The short exchanger leaves room above its equal-flow effectiveness: "+base);
        double units=base/(1-base);
        // A quarter of the water in the tube: the tube stream is Cmin with a quarter of the capacity rate, so four times the transfer units.
        var thin=flows(run(h,1,12),THIN/4,THIN);
        double expected=Math.min(ThermalEquipment.counterflowCap(12*ThermalEquipment.TUBE_AREA),counterflowEffectiveness(units*4,.25));
        double hotDrop=HOT-thin[0], coldRise=thin[1]-COLD;
        h.assertTrue(Math.abs(hotDrop/span-expected)<.01,"The hot quarter flow drops by the textbook share of the difference: "+hotDrop/span+" against "+expected);
        h.assertTrue(Math.abs(coldRise*4-hotDrop)<.01*hotDrop,"The four times larger stream warms a quarter as much, so the heat is kept: "+coldRise+" against "+hotDrop);
        // The same flows the other way round: now the shell stream is Cmin.
        var thick=flows(run(h,2,12),THIN,THIN/4);
        double coldShare=(thick[1]-COLD)/span, hotShare=(HOT-thick[0])/span;
        h.assertTrue(Math.abs(coldShare-expected)<.01 && Math.abs(hotShare*4-coldShare)<.01*coldShare,"The cold quarter flow rises by the same share: "+coldShare+" against "+expected+", hot drop "+hotShare);
        h.succeed();
    }

    /** One kilogram of steam (a whole batch) against {@code waterMb} of water at {@code pascal}, run until the tube outlet holds something. */
    private static ReactorMachineBlockEntity steamAgainst(GameTestHelper h,int lane,int waterMb,double pascal) {
        var water=Fluids.WATER;
        var be=run(h,lane,12);
        ThermalControlGameTests.tube(be,0).fill(FluidState.with(new FluidStack(water,Steam.ratio()),STEAM,FluidState.ATMOSPHERIC_PA),EXECUTE);
        ThermalControlGameTests.shell(be,1).fill(FluidState.with(new FluidStack(water,waterMb),COLD,pascal),EXECUTE);
        for (int tick=0;tick<100 && ThermalControlGameTests.tube(be,1).getFluidInTank(0).isEmpty();tick++) be.thermal().tick();
        return be;
    }

    @GameTest(template="test_fractionation")
    public static void aLittleSteamCondensesFullyInThirtyTimesMoreWaterWhichWarmsOnlySlightly(GameTestHelper h) {
        var water=Fluids.WATER;
        var steam=FluidState.with(new FluidStack(water,Steam.ratio()),STEAM,FluidState.ATMOSPHERIC_PA);
        var cold=FluidState.with(new FluidStack(water,30),COLD,FluidState.ATMOSPHERIC_PA);
        var be=steamAgainst(h,0,30,FluidState.ATMOSPHERIC_PA);
        var out=ThermalControlGameTests.tube(be,1).getFluidInTank(0);
        var warmed=be.thermal().tank(3);
        h.assertTrue(out.is(water) && out.getAmount()==1 && FluidState.liquidWater(out),"The kilogram of steam leaves as one mB of water: "+out);
        double rise=warmed.kelvin()-COLD, given=HeatContent.heatBetween(steam,STEAM,FluidState.kelvin(out)), taken=HeatContent.heatBetween(cold,COLD,warmed.kelvin());
        h.assertTrue(warmed.getFluidAmount()==30 && rise>5 && rise<(STEAM-COLD)/4,"The thirty times larger stream warms only slightly: "+rise+" K");
        h.assertTrue(Math.abs(given-taken)<=.005*given,"The heat the steam gives is the heat the water takes: "+given+" against "+taken);
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void withVeryLittleWaterTheSteamOnlyPartlyCondensesAtSaturation(GameTestHelper h) {
        var water=Fluids.WATER;
        double bar5=5e5;
        // The steam stream passes its own rate (a litre-based 1000 mB of standard volume, fewer mB at this temperature) while the two mB of water pass whole.
        var steam=FluidState.with(new FluidStack(water,net.createkombinat.transport.GasTransport.scale(1000,FluidState.with(new FluidStack(water,Steam.ratio()),STEAM,FluidState.ATMOSPHERIC_PA))),STEAM,FluidState.ATMOSPHERIC_PA);
        var cold=FluidState.with(new FluidStack(water,2),COLD,bar5);
        var be=steamAgainst(h,0,2,bar5);
        var out=ThermalControlGameTests.tube(be,1).getFluidInTank(0);
        var warmed=be.thermal().tank(3);
        double boiling=FluidState.boilingKelvin(steam,FluidState.ATMOSPHERIC_PA), share=be.thermal().tank(1).heat().quality(out);
        h.assertTrue(out.is(water) && FluidState.gas(out) && out.getAmount()==steam.getAmount() && share>0 && share<1 && Math.abs(FluidState.kelvin(out)-boiling)<.5,
            "Two mB of water cannot condense the steam it meets: wet steam at its boiling point, "+out+" at "+FluidState.kelvin(out)+" K, gas share "+share);
        double given=HeatContent.heatBetween(steam,STEAM,boiling)+HeatContent.latent(steam)*(1-share), taken=HeatContent.heatBetween(cold,COLD,warmed.kelvin());
        h.assertTrue(warmed.getFluidAmount()==2 && Math.abs(given-taken)<=.005*given,"The heat the steam gives, its sensible heat and the share it condensed, is the heat the water takes: "+given+" against "+taken);
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void theStainlessPortsRefuseWhatStainlessSteelDoesNotCarry(GameTestHelper h) {
        var water=Fluids.WATER;
        var be=run(h,0,2);
        h.assertTrue(ThermalControlGameTests.tube(be,0).fill(stack(water,COLD,250e5),SIMULATE)==0,"Water above 200 bar is refused at the tube port");
        h.assertTrue(ThermalControlGameTests.shell(be,0).fill(stack(water,COLD,250e5),SIMULATE)==0,"and at the shell port");
        h.assertTrue(ThermalControlGameTests.tube(be,0).fill(stack(water,COLD,100e5),SIMULATE)>0,"Water at 100 bar is taken");
        h.succeed();
    }
}
