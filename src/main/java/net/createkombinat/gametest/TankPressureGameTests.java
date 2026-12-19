package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.createkombinat.CreateKombinat;
import net.createkombinat.api.fluid.ThermodynamicConstants;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.thermal.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public final class TankPressureGameTests {
    private static final BlockPos AT=new BlockPos(3,2,3);
    private static FluidTankBlockEntity tank(GameTestHelper h) {
        h.setBlock(AT,Blocks.AIR);h.setBlock(AT,AllBlocks.FLUID_TANK.get());return (FluidTankBlockEntity)h.getBlockEntity(AT);
    }
    private static double rating(FluidTankBlockEntity be) { return TankGrade.of(be).gasPascal(); }
    private static void near(GameTestHelper h,double actual,double expected,double tolerance,String what) {
        h.assertTrue(Math.abs(actual-expected)<=expected*tolerance,what+": "+actual+" vs "+expected);
    }

    @GameTest(template="test_fractionation")
    public static void saturationPressureOfWaterAtItsBoilingPointIsOneAtmosphere(GameTestHelper h) {
        near(h,TankPressure.saturationPascal(new FluidStack(Fluids.WATER,1000),373.15),101325,.01,"Water at 100 °C");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void gasFilledToHalfItsCapacityReadsHalfTheRating(GameTestHelper h) {
        var be=tank(h);var inventory=(GradeFluidTank)be.getTankInventory();
        int half=inventory.gasCapacity()/2;
        h.assertTrue(inventory.fill(new FluidStack(CEFluids.NITROGEN_GAS.get(),half),EXECUTE)==half,"The tank takes half its gas capacity");
        near(h,inventory.pressure(),rating(be)/2,.02,"Half-filled tank pressure");
        near(h,FluidState.pascal(inventory.getFluid()),inventory.pressure(),2e-3,"The stored stack carries the pressure");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void heatingSealedGasRaisesItsPressureInProportionToTemperature(GameTestHelper h) {
        var be=tank(h);var inventory=(GradeFluidTank)be.getTankInventory();
        int amount=inventory.gasCapacity()/4;
        inventory.fill(new FluidStack(CEFluids.NITROGEN_GAS.get(),amount),EXECUTE);
        double cold=inventory.pressure(),kelvin=inventory.kelvin();
        var node=VesselNode.of(be);
        node.transferHeat(HeatContent.capacity(inventory.getFluid())*kelvin,false);
        double hot=inventory.kelvin();
        h.assertTrue(hot>kelvin*1.9 && inventory.getFluidAmount()==amount,"Heat warms the sealed gas without changing how much there is: "+hot);
        near(h,inventory.pressure(),cold*hot/kelvin,.01,"Pressure follows temperature");
        near(h,FluidState.pascal(inventory.getFluid()),inventory.pressure(),2e-3,"The stored stack follows the heated pressure");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void steamFillsATankLikeAnyOtherGas(GameTestHelper h) {
        var be=tank(h);var inventory=(GradeFluidTank)be.getTankInventory();
        var steam=FluidState.with(FluidForm.STEAM.stack(1000),473.15,1e5);
        double volume=inventory.volumeCapacity()*ThermodynamicConstants.CUBIC_METRES_PER_MILLIBUCKET;
        long expected=(long)Math.floor(rating(be)*volume/(ThermodynamicConstants.GAS_CONSTANT*473.15)/net.createkombinat.chemistry.Moles.PER_GAS_MILLIBUCKET);
        h.assertTrue(Math.abs(inventory.capacityFor(steam)-expected)<=1,"Steam capacity "+inventory.capacityFor(steam)+" vs "+expected);
        int taken=inventory.fill(steam.copyWithAmount(100000),EXECUTE);
        h.assertTrue(Math.abs(taken-expected)<=1,"The tank takes only that much steam: "+taken);
        h.assertTrue(Steam.is(inventory.getFluid()),"Steam at the rating stays steam");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void liquidWaterReadsItsSaturationPressureAndStaysLiquid(GameTestHelper h) {
        var be=tank(h);var inventory=(GradeFluidTank)be.getTankInventory();
        inventory.fill(FluidState.with(new FluidStack(Fluids.WATER,1000),423.15,10e5),EXECUTE);
        near(h,inventory.pressure(),4.76e5,.03,"Water at 150 °C");
        h.assertTrue(FluidState.liquidWater(inventory.getFluid()) && !inventory.gasStored(),"Water above 100 °C stays liquid under its own pressure");
        be=tank(h);inventory=(GradeFluidTank)be.getTankInventory();
        inventory.fill(new FluidStack(Fluids.WATER,1000),EXECUTE);
        near(h,inventory.pressure(),FluidState.ATMOSPHERIC_PA,1e-6,"Cold water");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void drainedGasLeavesAtTheTankPressureAndLowersIt(GameTestHelper h) {
        var be=tank(h);var inventory=(GradeFluidTank)be.getTankInventory();
        inventory.fill(new FluidStack(CEFluids.NITROGEN_GAS.get(),inventory.gasCapacity()/2),EXECUTE);
        double before=inventory.pressure();
        var out=inventory.drain(inventory.getFluidAmount()/4,EXECUTE);
        near(h,FluidState.pascal(out),before,.01,"Drained gas pressure");
        h.assertTrue(inventory.pressure()<before*.8,"The tank pressure drops: "+inventory.pressure()+" from "+before);
        h.succeed();
    }
}
