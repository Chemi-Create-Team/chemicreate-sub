package net.createplant.gametest;

import net.createplant.CreatePlant;
import net.createplant.block.*;
import net.createplant.block.entity.ReactorMachineBlockEntity;
import net.createplant.registry.*;
import net.createplant.thermal.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreatePlant.MOD_ID)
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
        var hot=stack(water,HOT,FluidState.nominalPascal(water)); var cold=stack(water,COLD,FluidState.nominalPascal(water));
        var shortRun=run(h,0,2); var shortOut=step(shortRun,hot,cold);
        var longRun=run(h,1,12); var longOut=step(longRun,hot,cold);
        double shortE=effectiveness(shortOut,HOT,COLD), longE=effectiveness(longOut,HOT,COLD);
        h.assertTrue(shortOut[2]==1000 && longOut[2]==1000,"A step moves the rated 1000 mB however long the exchanger is: "+shortOut[2]+" "+longOut[2]);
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
        // ponytail: a gas mB carries so little heat that its stream is Cmin with a huge NTU, so ε stays at the ideal cap; the 100 W/m²K film shows in the heat moved instead.
        double gasHeat=HeatContent.heatBetween(gasStack.copyWithAmount((int)gasOut[2]),HOT,gasOut[0]), waterHeat=HeatContent.heatBetween(stack(water,HOT,FluidState.nominalPascal(water)).copyWithAmount((int)waterOut[2]),HOT,waterOut[0]);
        h.assertTrue(gasOut[2]>0 && gasHeat<waterHeat*.01,"Gas against water moves far less heat: "+gasHeat+" J against "+waterHeat+" J");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void steamUnderPressureCondensesAtItsOwnBoilingPointAndKeepsBothPressures(GameTestHelper h) {
        var water=Fluids.WATER;
        double bar60=60e5, bar5=5e5;
        // The streams move equal volumes, and a batch of steam weighs a gram against the litres of cold water it meets.
        int ratio=net.createplant.thermal.Steam.ratio();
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
